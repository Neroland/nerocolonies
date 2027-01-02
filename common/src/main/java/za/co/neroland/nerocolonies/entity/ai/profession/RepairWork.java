package za.co.neroland.nerocolonies.entity.ai.profession;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyRepairs;
import za.co.neroland.nerocolonies.colony.MakeRoom;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/**
 * Repairs on foot (since 1.0.0), shared by the Builder (nothing under construction, before paths) and the
 * Mason (no workshop batch): walk to the nearest queued cell of a colony building whose material is in store,
 * and put the block back, one cell per stroke ({@link ColonyRepairs#repair}). A cell the Neran cannot reach
 * within {@value #MAX_STALL} calls goes to the back of the queue.
 *
 * <p>A repair is productive work, so the colony cycle does not also pay this Neran its rolled outputs.
 */
final class RepairWork {

    /** How close a Neran must stand to a cell to repair it (squared). */
    private static final double REPAIR_REACH_SQR = 16.0D;

    /** Calls spent walking towards one cell before it is put to the back of the queue. */
    static final int MAX_STALL = 30;

    private RepairWork() {
    }

    /**
     * One repair call: false when the colony has nothing this Neran can repair now (the caller does its
     * other work), true while it walks to or repairs a cell.
     */
    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony) {
        WorkMemory memory = neran.workMemory();
        BlockPos cell = memory.repairCell;
        if (cell == null) {
            cell = ColonyRepairs.nextCell(level, colony, neran.blockPosition());
            if (cell == null) {
                stopRepairing(neran);
                return false;
            }
            memory.repairCell = cell;
            memory.repairStall = 0;
        }
        neran.setStatus(NeranStatus.REPAIRING);
        // Never from inside the cell: a Neran that stood in a gap it had to close would wait for itself.
        boolean inTheWay = neran.getBoundingBox().intersects(new AABB(cell));
        if (inTheWay || neran.blockPosition().distSqr(cell) > REPAIR_REACH_SQR) {
            if (inTheWay) {
                MakeRoom.stepAside(level, neran, cell, null);
                memory.setTarget(cell, level.getGameTime()); // and stay at it until the next stroke
            } else {
                WorkSupport.reach(neran, WorkSupport.beside(neran, cell), 1.0D);
            }
            if (++memory.repairStall > MAX_STALL) {
                ColonyRepairs.defer(colony, cell); // somebody else may get there, or it waits its turn
                forget(memory);
            }
            return true;
        }
        WorkSupport.strike(neran, cell);
        ColonyRepairs.Result result = ColonyRepairs.repair(level, colony, cell);
        if (result == ColonyRepairs.Result.REPAIRED) {
            ToolSupply.wear(level, colony, neran);
            WorkLedger.note(neran, WorkLedger.Task.REPAIRING, WorkLedger.Result.PLACED, true);
            memory.markProductive(level.getGameTime());
        } else if (result == ColonyRepairs.Result.WAIT) {
            ColonyRepairs.defer(colony, cell);
        }
        forget(memory);
        return true;
    }

    private static void forget(WorkMemory memory) {
        memory.repairCell = null;
        memory.repairStall = 0;
    }

    /** Back to the trade's own status once there is nothing to repair. */
    private static void stopRepairing(ColonistEntity neran) {
        if (neran.status() == NeranStatus.REPAIRING) {
            neran.setStatus(neran.hasTool() ? NeranStatus.WORKING : NeranStatus.NO_TOOL);
        }
    }
}
