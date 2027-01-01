package za.co.neroland.nerocolonies.entity.ai;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.WorkerDebug;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;
import za.co.neroland.nerocolonies.entity.ai.profession.GoodsWork;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkSupport;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkBreak;
import za.co.neroland.nerocolonies.entity.ai.profession.JobSchedule;
import za.co.neroland.nerocolonies.entity.ai.profession.MineWork;
import za.co.neroland.nerocolonies.entity.ai.profession.OrderWork;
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
        String why = whyNot(true);
        trace(why == null ? "canUse" : why);
        return why == null;
    }

    @Override
    public boolean canContinueToUse() {
        String why = whyNot(false);
        trace(why == null ? "running" : why);
        return why == null;
    }

    /**
     * Why this Neran is not working, or null when it may. {@code gateAi} includes the quiet-mode
     * check, which only blocks starting.
     */
    @org.jetbrains.annotations.Nullable
    public static String whyNot(ColonistEntity neran, boolean gateAi) {
        if (neran.isNoAi()) {
            return "no ai";
        }
        if (neran.isChildNeran()) {
            return "child";
        }
        if (neran.phase() != DayCycle.Phase.WORK) {
            return "phase " + neran.phase().name().toLowerCase(java.util.Locale.ROOT);
        }
        Colony colony = neran.colony();
        if (colony == null) {
            return "no colony";
        }
        if (za.co.neroland.nerocolonies.colony.walls.Alarm.calls(neran)) {
            return "alarm";
        }
        ProfessionDefinition profession = tradeOf(neran);
        if (profession == null) {
            return "no trade";
        }
        BlockPos anchor = neran.jobStationPos() != null ? neran.jobStationPos() : colony.beaconPos();
        if (anchor == null) {
            return "no workplace";
        }
        if (colony.morale() < NeroColoniesConfig.MORALE_WORK_STOP_THRESHOLD.get()) {
            return "morale " + (int) colony.morale();
        }
        if (LearnGoal.called(neran) != null) {
            return "learning";
        }
        if (za.co.neroland.nerocolonies.colony.tour.Tours.guiding(neran)) {
            return "guiding";
        }
        if (neran.professionId() == null && neran.jobStationPos() == null) {
            if (!colony.contains(neran.blockPosition())) {
                return "outside claim";
            }
        } else if (!withinLeash(neran, colony, profession, anchor)) {
            return "too far";
        }
        // Named after the real checks, so a missing colony or a night phase is not reported as a
        // generic quiet AI. The budget only blocks starting.
        if (gateAi && !neran.aiActive()) {
            return neran.quietReason();
        }
        return null;
    }

    /** Whether the Neran is inside its work radius, or on a leash to a real target still in the claim. */
    private static boolean withinLeash(ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        int reach = profession.workRadius() + LEASH;
        if (neran.blockPosition().distSqr(anchor) <= (double) reach * reach) {
            return true;
        }
        if (neran.workMemory().carriesLoad() && colony.contains(neran.blockPosition())) {
            return true; // on the way with goods: turning back here would put them down again and again
        }
        if (MineWork.below(neran, colony)) {
            return true; // down in the Deep Mine, which may reach further than the leash
        }
        BlockPos target = neran.workMemory().activeTarget(neran.level().getGameTime());
        if (target == null || !colony.contains(target) || !colony.contains(neran.blockPosition())) {
            return false;
        }
        double leash = Math.min(MAX_TARGET_LEASH, Math.sqrt(target.distSqr(anchor)) + LEASH);
        return neran.blockPosition().distSqr(anchor) <= leash * leash;
    }

    /**
     * One debug line: the reason, the path, and the target. The target word is written once
     * ({@code target none}, or {@code target x y z}).
     */
    public static String statusLine(String why, String path, @org.jetbrains.annotations.Nullable BlockPos target) {
        String where = target == null ? "none"
                : target.getX() + " " + target.getY() + " " + target.getZ();
        String reason = why == null || why.isEmpty() ? "canUse" : why;
        return reason + ", " + path + ", target " + where;
    }

    private String whyNot(boolean gateAi) {
        return whyNot(this.colonist, gateAi);
    }

    private void trace(String why) {
        if (!WorkerDebug.enabled()) {
            if (!this.colonist.debugLine().isEmpty()) {
                this.colonist.setDebugLine("");
            }
            return;
        }
        this.colonist.setDebugLine(statusLine(why, pathText(),
                this.colonist.workMemory().activeTarget(this.colonist.level().getGameTime())));
    }

    private String pathText() {
        if (!this.colonist.getNavigation().isInProgress()) {
            return "path none";
        }
        return this.colonist.getNavigation().isDone() ? "path done" : "path moving";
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
        return whyNot(false) == null;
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
                || this.colonist.status() == NeranStatus.REPAIRING
                || this.colonist.status() == NeranStatus.TEACHING) {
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
            // A path into a solid block dies immediately. Retry the standable cell beside the
            // target every tick, or the Neran stays at the station between strokes.
            BlockPos target = this.colonist.workMemory().activeTarget(level.getGameTime());
            if (target != null && this.colonist.getNavigation().isDone()) {
                WorkSupport.reach(this.colonist, target);
            }
            report(level, "between strokes");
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
        Boolean order = MineWork.below(this.colonist, colony) ? null : OrderWork.carryOn(level, this.colonist, colony, profession, anchor);
        if (order != null) {
            WorkLedger.note(this.colonist, WorkLedger.Task.ORDER, WorkLedger.Result.NONE, false);
        }
        boolean worked = order != null ? order : ProfessionBehaviours.get(profession.behaviour())
                .work(level, this.colonist, colony, profession, anchor);
        if (worked && this.colonist.professionId() != null) {
            this.colonist.addProfessionXp(za.co.neroland.nerocolonies.colony.school.SchoolCycle.gain(this.colonist, 1, true));
        }
        if (!worked && this.colonist.isInWater() && this.colonist.getNavigation().isDone()) {
            // Nothing to do here and now: nobody waits for work while treading water.
            Vec3 dry = LandRandomPos.getPos(this.colonist, 15, 7);
            if (dry != null) {
                this.colonist.getNavigation().moveTo(dry.x, dry.y, dry.z, 0.8D);
            }
        }
        if (order == null && !ToolSupply.carries(this.colonist, profession)
                && this.colonist.status() != NeranStatus.HAULING
                && this.colonist.status() != NeranStatus.HERDING
                && this.colonist.status() != NeranStatus.FISHING) {
            this.colonist.setStatus(NeranStatus.NO_TOOL);
        }
        report(level, "stroke");
    }

    /** Nametag line, and a log line when the reason changes, while worker debug is on. */
    private void report(ServerLevel level, String where) {
        if (!WorkerDebug.enabled()) {
            trace("");
            return;
        }
        String line = statusLine(where, pathText(),
                this.colonist.workMemory().activeTarget(level.getGameTime()));
        this.colonist.setDebugLine(line);
        String previous = this.colonist.workMemory().debugLogged;
        if (!line.equals(previous)) {
            this.colonist.workMemory().debugLogged = line;
            za.co.neroland.nerocolonies.NeroColoniesCommon.LOGGER.info(
                    "[NeroColonies] worker {} : {}", this.colonist.getName().getString(), line);
        }
    }
}
