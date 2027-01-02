package za.co.neroland.nerocolonies.entity.ai.profession;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.mine.ColonyMines;
import za.co.neroland.nerocolonies.colony.mine.LiftRules;
import za.co.neroland.nerocolonies.colony.mine.Mine;
import za.co.neroland.nerocolonies.colony.mine.MineCycle;
import za.co.neroland.nerocolonies.colony.mine.MineLayout;
import za.co.neroland.nerocolonies.colony.mine.MineRules;
import za.co.neroland.nerocolonies.colony.mine.MineSites;
import za.co.neroland.nerocolonies.colony.mine.MineTraffic;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.MineLiftEntity;
import za.co.neroland.nerocolonies.entity.ai.WorkGoal;

/**
 * The Miner in the colony's Deep Mine (since 2.0.0): rides the lift down, walks to the face and digs there. The
 * shaft is dug from the cage. Which block comes next, what it costs and where the goods go is decided in
 * {@link MineCycle}, which also digs for the Miners who do not get there.
 */
public final class MineWork {

    private static final double REACH_SQR = 12.25D;
    private static final double YARD_SQR = 36.0D;
    private static final double LANDING_SQR = 1.0D;
    /** A tunnel has to be this long before a cart is worth the trouble. */
    private static final int CART_FROM = 2;

    private MineWork() {
    }

    /** One stroke. Null sends the Miner to the quarry, because there is no mine or nothing to do in it. */
    @Nullable
    static Boolean work(ServerLevel level, ColonistEntity neran, Colony colony) {
        if (!MineCycle.isMiner(neran)) {
            return null;
        }
        Mine mine = MineCycle.workable(level, colony);
        if (mine == null) {
            return null;
        }
        MineRules.Job job = MineCycle.job(level, colony, mine);
        if (job.cell() == null) {
            return null;
        }
        BlockPos face = mine.pos(job.cell());
        MineLiftEntity lift = MineTraffic.lift(level, mine);
        if (job.state() == MineRules.State.SURFACE) {
            if (neran.getVehicle() instanceof MineLiftEntity cage) {
                cage.rideTo(neran, 0, 0, false);
                return false;
            }
            return WorkSupport.reach(neran, mine.shaft().offset(0, 1, 4), YARD_SQR)
                    && blow(level, neran, colony, mine, face, -1);
        }
        Mine.Level there = mine.level(job.depth());
        if (job.state() == MineRules.State.SHAFT || there == null || !there.reachable()) {
            if (neran.getVehicle() == null && (lift == null || !lift.hasRoom())) {
                // No seat left: this one works the winch.
                return travel(neran, mine, null, 0, 0, false) && blow(level, neran, colony, mine, face, -1);
            }
            return travel(neran, mine, lift, job.depth(), 0, true) && lift != null && lift.standsAt(job.depth())
                    && blow(level, neran, colony, mine, face, -1);
        }
        int direction = side(job.cell());
        MineSites.stepOutOfPost(mine, neran);
        if (neran.getVehicle() == null && onLevel(mine, neran, job.depth())
                && side(mine.cell(neran.blockPosition())) == direction) {
            return WorkSupport.reach(neran, face, REACH_SQR) && blow(level, neran, colony, mine, face, direction);
        }
        travel(neran, mine, lift, job.depth(), direction, false);
        return false;
    }

    /** One blow of the pick, or of the hammer where something is fitted. */
    private static boolean blow(ServerLevel level, ColonistEntity neran, Colony colony, Mine mine, BlockPos face,
            int direction) {
        BlockState state = level.getBlockState(face);
        WorkMemory memory = neran.workMemory();
        if (!state.isAir() && state.getFluidState().isEmpty()) {
            if (!WorkBreak.finished(level, neran, face, state)) {
                return false;
            }
        } else {
            WorkSupport.strike(neran, face);
            if (++memory.mineStrokes < WorkBreak.STROKES) {
                return false;
            }
            memory.mineStrokes = 0;
        }
        int done = MineCycle.dig(level, colony, mine, MineCycle.units(level, colony, mine));
        if (done <= 0) {
            return false;
        }
        ToolSupply.wear(level, colony, neran);
        WorkLedger.note(neran, WorkLedger.Task.MINING, WorkLedger.Result.DUG, true);
        memory.markProductive(level.getGameTime());
        Mine.Level here = direction < 0 ? null : mine.level(mine.depth());
        if (here != null && here.laid(direction) >= CART_FROM) {
            MineTraffic.cart(level, mine, mine.depth(), direction);
        }
        return true;
    }

    /**
     * To another stop of the lift: first to the landing, then into the cage.
     *
     * @return whether the Neran sits in the cage, or without a lift, whether it stands at the landing
     */
    private static boolean travel(ColonistEntity neran, Mine mine, @Nullable MineLiftEntity lift, int depth,
            int direction, boolean stay) {
        if (neran.getVehicle() instanceof MineLiftEntity cage) {
            return cage.rideTo(neran, depth, direction, stay);
        }
        MineSites.stepOutOfPost(mine, neran);
        MineLayout.Cell cell = mine.cell(neran.blockPosition());
        boolean inShaft = MineSites.inside(mine, neran) && Math.abs(cell.x()) <= MineLayout.HALF
                && Math.abs(cell.z()) <= MineLayout.HALF;
        int here = cell.y() > 0 ? 0 : LiftRules.closest(mine.stops(), 1.0D - cell.y());
        int side = here == 0 ? 0 : side(cell);
        BlockPos landing = mine.pos(new MineLayout.Cell(MineLayout.dirX(side) * MineLayout.STATION, 1 - here,
                MineLayout.dirZ(side) * MineLayout.STATION));
        if (!inShaft && !WorkSupport.reach(neran, landing, LANDING_SQR)) {
            return false;
        }
        neran.getNavigation().stop();
        return lift == null || lift.rideTo(neran, depth, direction, stay);
    }

    /** Takes a Neran out of the mine: to the lift, up, and off it. */
    public static void leave(ColonistEntity neran, Mine mine) {
        if (neran.level() instanceof ServerLevel level) {
            MineLiftEntity lift = MineTraffic.lift(level, mine);
            if (lift != null || neran.getVehicle() != null) {
                travel(neran, mine, lift, 0, 0, false);
            }
        }
    }

    /** Whether this Neran is a Miner down in the mine, or on the lift, with work there. */
    public static boolean below(ColonistEntity neran, Colony colony) {
        if (!MineCycle.isMiner(neran) || !(neran.level() instanceof ServerLevel level)) {
            return false;
        }
        Mine mine = ColonyMines.get(level.getServer()).peek(colony.colonyId());
        return mine != null && (neran.getVehicle() instanceof MineLiftEntity || MineSites.inside(mine, neran))
                && MineCycle.workable(level, colony) != null;
    }

    /** Whether this Neran has a reason to be down there now. */
    public static boolean onShift(ColonistEntity neran) {
        Colony colony = neran.colony();
        return colony != null && below(neran, colony)
                && JobSchedule.allows(neran.profession().behaviour().getPath(),
                        NeroColoniesConfig.DISABLED_JOBS.get())
                && WorkGoal.whyNot(neran, false) == null;
    }

    private static boolean onLevel(Mine mine, ColonistEntity neran, int depth) {
        MineLayout.Cell cell = mine.cell(neran.blockPosition());
        return Math.abs(cell.y() - (1 - depth)) <= 1
                && Math.max(Math.abs(cell.x()), Math.abs(cell.z())) > MineLayout.HALF;
    }

    /** The side of the shaft a cell is on. */
    private static int side(MineLayout.Cell cell) {
        return Math.abs(cell.x()) > Math.abs(cell.z()) ? cell.x() > 0 ? 2 : 3 : cell.z() >= 0 ? 0 : 1;
    }
}
