package za.co.neroland.nerocolonies.entity.ai;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;

import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.entity.ai.profession.GoodsWork;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkBreak;
import za.co.neroland.nerocolonies.entity.ai.profession.JobSchedule;
import za.co.neroland.nerocolonies.entity.ai.profession.PenWork;
import za.co.neroland.nerocolonies.entity.ai.profession.ProfessionBehaviours;
import za.co.neroland.nerocolonies.entity.ai.profession.ToolSupply;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkLedger;

/**
 * Doing the job: once a Neran is at its workplace during working hours, its trade's behaviour runs
 * once per {@value #WORK_INTERVAL} ticks — harvest a crop, fell a log, dig a block, carry a load.
 * Nerans of one colony do not all take that stroke on the same tick. A trade named in
 * {@code disabledJobs} stands at its post. A trade that needs a tool and has none works
 * {@code untooledWorkPace} times more slowly, after trying colony storage for a tool.
 * Each action that does something earns one point of trade experience.
 *
 * <p>The work is real: drops go to colony storage, and a Neran whose trade put goods in storage
 * recently is skipped by the colony tick's rolled outputs (see {@code colony/WorkAccounting}). A
 * Neran that is not working (unloaded, idle, nobody near) is still covered by the colony tick, so a
 * quiet colony keeps producing.
 *
 * <p><b>Labourers.</b> An adult with no trade of its own (the founders, before a colony has any
 * workplaces) still works: sent to a building site it lays the building by hand as a Builder does,
 * at a job station it works as the trade that station belongs to (a farm station farms, a refinery
 * station mines), and otherwise it gathers wood as a Forester does, anywhere in the claim.
 *
 * <p><b>The leash.</b> A Neran stays at work within its trade's work radius of the workplace plus
 * {@value #LEASH}. While a behaviour is walking it to a real target (a tree, the quarry face, a Neran
 * that needs a tool), the leash stretches to that target plus {@value #LEASH}, up to
 * {@value #MAX_TARGET_LEASH} blocks, as long as both the target and the Neran are inside the claim.
 */
public class WorkGoal extends Goal {

    private static final int WORK_INTERVAL = 20;

    /** The trade a labourer works as when there is no building site. */
    private static final Identifier LABOURER_TRADE =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "forester");

    /** How far past the trade's work radius a Neran may wander before walking back. */
    private static final int LEASH = 3;

    /** The furthest a work target may take a Neran from its workplace. */
    private static final int MAX_TARGET_LEASH = 96;

    private final ColonistEntity colonist;

    public WorkGoal(ColonistEntity colonist) {
        this.colonist = colonist;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.colonist.aiActive() && atWork();
    }

    @Override
    public boolean canContinueToUse() {
        return atWork();
    }

    /** The trade this Neran works as: its own, or a labourer's (builder at a site, else forester). */
    private ProfessionDefinition trade() {
        return tradeOf(this.colonist);
    }

    /** The trade a Neran works as right now (its own, or a labourer's); null for a child. */
    public static ProfessionDefinition tradeOf(ColonistEntity colonist) {
        ProfessionDefinition own = colonist.profession();
        if (own != null || colonist.isChildNeran()) {
            return own;
        }
        if (Construction.BUILDER_JOB.equals(colonist.jobId())) {
            return ColonyDefinitions.profession(Construction.BUILDER_PROFESSION).orElse(null);
        }
        ProfessionDefinition station = stationTrade(colonist);
        if (station != null) {
            return station;
        }
        return ColonyDefinitions.profession(LABOURER_TRADE).orElse(null);
    }

    /** The trade whose stations include the job station this Neran works, if it works one. */
    private static ProfessionDefinition stationTrade(ColonistEntity colonist) {
        BlockPos pos = colonist.jobStationPos();
        if (pos == null || !(colonist.level() instanceof ServerLevel level) || !level.isLoaded(pos)) {
            return null;
        }
        Identifier block = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(level.getBlockState(pos).getBlock());
        ProfessionDefinition best = null;
        for (ProfessionDefinition trade
                : ColonyDefinitions.professionsForServer(level.getServer()).values()) {
            if (trade.stations().contains(block) && (best == null || trade.priority() < best.priority())) {
                best = trade;
            }
        }
        return best;
    }

    /** The workplace: the assigned one, or for a labourer with none, the colony beacon. */
    private BlockPos anchor(Colony colony) {
        BlockPos assigned = this.colonist.jobStationPos();
        return assigned != null ? assigned : colony == null ? null : colony.beaconPos();
    }

    private boolean atWork() {
        if (this.colonist.isChildNeran() || this.colonist.phase() != DayCycle.Phase.WORK) {
            return false;
        }
        Colony colony = this.colonist.colony();
        ProfessionDefinition profession = trade();
        BlockPos anchor = anchor(colony);
        if (profession == null || anchor == null || colony == null) {
            return false;
        }
        if (colony.morale() < NeroColoniesConfig.MORALE_WORK_STOP_THRESHOLD.get()) {
            return false;
        }
        if (this.colonist.professionId() == null && this.colonist.jobStationPos() == null) {
            // A labourer gathering wood works anywhere in the claim.
            return colony.contains(this.colonist.blockPosition());
        }
        int reach = profession.workRadius() + LEASH;
        double distance = this.colonist.blockPosition().distSqr(anchor);
        if (distance <= (double) reach * reach) {
            return true;
        }
        BlockPos target = this.colonist.workMemory().activeTarget(this.colonist.level().getGameTime());
        if (target == null || !colony.contains(target)
                || !colony.contains(this.colonist.blockPosition())) {
            return false;
        }
        double leash = Math.min(MAX_TARGET_LEASH, Math.sqrt(target.distSqr(anchor)) + LEASH);
        return distance <= leash * leash;
    }

    @Override
    public void start() {
        this.colonist.setStatus(this.colonist.hasTool() ? NeranStatus.WORKING : NeranStatus.NO_TOOL);
    }

    @Override
    public void stop() {
        this.colonist.getNavigation().stop();
        if (this.colonist.level() instanceof ServerLevel level) {
            WorkBreak.clear(level, this.colonist); // drop the crack overlay
            GoodsWork.settle(level, this.colonist, this.colonist.colony()); // no load waits in a pocket
            PenWork.release(level, this.colonist, this.colonist.colony()); // no pen gate is left open
        }
        if (this.colonist.status() == NeranStatus.WORKING || this.colonist.status() == NeranStatus.HAULING
                || this.colonist.status() == NeranStatus.HERDING || this.colonist.status() == NeranStatus.FISHING
                || this.colonist.status() == NeranStatus.REPAIRING) {
            this.colonist.setStatus(NeranStatus.NONE);
        }
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        // So the stroke counter below is in real ticks: one piece of work a second.
        return true;
    }

    @Override
    public void tick() {
        Colony colony = this.colonist.colony();
        ProfessionDefinition profession = trade();
        BlockPos anchor = anchor(colony);
        if (profession == null || anchor == null || colony == null
                || !(this.colonist.level() instanceof ServerLevel level)) {
            return;
        }
        int interval = JobSchedule.pace(ToolSupply.carries(this.colonist, profession), WORK_INTERVAL,
                NeroColoniesConfig.UNTOOLED_WORK_PACE.get());
        if (!JobSchedule.due(this.colonist.getId(), level.getGameTime(), interval)) {
            return;
        }
        this.colonist.workMemory().resetFor(profession.id());
        this.colonist.workMemory().markAtWork(level.getGameTime());
        if (!JobSchedule.allows(profession.behaviour().getPath(), NeroColoniesConfig.DISABLED_JOBS.get())) {
            WorkLedger.note(this.colonist, WorkLedger.Task.IDLE, WorkLedger.Result.RESTING, false);
            if (this.colonist.blockPosition().distSqr(anchor) > 9.0D) {
                this.colonist.getNavigation().moveTo(anchor.getX() + 0.5D, anchor.getY(), anchor.getZ() + 0.5D, 0.8D);
            }
            return;
        }
        if (!ToolSupply.carries(this.colonist, profession)
                && !ToolSupply.withdraw(level, colony, this.colonist, profession)) {
            this.colonist.setStatus(NeranStatus.NO_TOOL);
            WorkLedger.note(this.colonist, WorkLedger.taskFor(profession.behaviour().getPath()),
                    WorkLedger.Result.NO_TOOL, false);
            za.co.neroland.nerocolonies.colony.WorkNotices.missingTool(level, colony);
        } else {
            WorkLedger.note(this.colonist, WorkLedger.taskFor(profession.behaviour().getPath()),
                    WorkLedger.Result.NONE, false);
        }
        if (ProfessionBehaviours.get(profession.behaviour()).work(level, this.colonist, colony, profession, anchor)
                && this.colonist.professionId() != null) {
            this.colonist.addProfessionXp(1);
        }
        if (!ToolSupply.carries(this.colonist, profession)
                && this.colonist.status() != NeranStatus.HAULING
                && this.colonist.status() != NeranStatus.HERDING
                && this.colonist.status() != NeranStatus.FISHING) {
            this.colonist.setStatus(NeranStatus.NO_TOOL);
        }
    }
}
