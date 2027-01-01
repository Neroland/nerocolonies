package za.co.neroland.nerocolonies.entity.ai.profession;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.block.TradeDockBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.trade.TradeCycle;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/**
 * The Porter's part in a trade lane (since 1.10.0): fetch what a lane ordered from the nearest Storage Crate or
 * Colony Depot and carry it up to the Trade Dock. The stack leaves storage when it is picked up and joins the
 * lane's cargo when it is put down; a Porter that cannot get through puts it back into storage.
 */
final class DockWork {

    private DockWork() {
    }

    /**
     * Carries on with a dock job, or starts one.
     *
     * @return the work result while there is such a job, or null when there is nothing to do for a dock
     */
    @Nullable
    static Boolean carryOn(ServerLevel level, ColonistEntity neran, Colony colony) {
        WorkMemory memory = neran.workMemory();
        if (memory.carry == WorkMemory.Carry.DOCK) {
            return deliver(level, neran, colony, memory);
        }
        if (WorkSupport.carrying(neran)) {
            return null;
        }
        TradeCycle.Job job = TradeCycle.nextJob(level, colony);
        if (job == null || !level.isLoaded(job.dock())) {
            return null;
        }
        neran.setStatus(NeranStatus.HAULING);
        BlockPos box = GoodsWork.nearestBox(level, colony, neran.blockPosition());
        // A box that cannot be reached is no reason to stop trading: the colony's stock is one store.
        if (box != null && !stuck(neran, memory) && !WorkSupport.reach(neran, box)) {
            return false;
        }
        ItemStack stack = TradeCycle.fetch(level.getServer(), colony, job, neran.getUUID());
        if (stack.isEmpty()) {
            return null;
        }
        if (box != null) {
            WorkSupport.strike(neran, box);
        }
        ItemStack rest = neran.inventory().addItem(stack);
        if (!rest.isEmpty()) {
            WorkSupport.store(level, colony, rest, neran.blockPosition());
        }
        if (PorterWork.cart(level, neran, colony)) {
            // A handcart holds more: what else this lane wants comes along.
            for (int more = 1; more < CarryRules.CART_STACKS; more++) {
                TradeCycle.Job next = TradeCycle.nextJob(level, colony);
                if (next == null || next.lane() != job.lane() || !next.dock().equals(job.dock())) {
                    break;
                }
                ItemStack another = TradeCycle.fetch(level.getServer(), colony, next, neran.getUUID());
                if (another.isEmpty()) {
                    break;
                }
                ItemStack left = neran.inventory().addItem(another);
                if (!left.isEmpty()) {
                    WorkSupport.store(level, colony, left, neran.blockPosition());
                    break;
                }
            }
        }
        memory.carry = WorkMemory.Carry.DOCK;
        memory.dockJob = job;
        memory.dockStall = 0;
        memory.dockLast = null;
        memory.carryStartedAt = level.getGameTime();
        WorkSupport.showCarried(neran);
        return true;
    }

    private static Boolean deliver(ServerLevel level, ColonistEntity neran, Colony colony, WorkMemory memory) {
        TradeCycle.Job job = memory.dockJob;
        neran.setStatus(NeranStatus.HAULING);
        WorkSupport.showCarried(neran);
        long now = level.getGameTime();
        if (job == null || !level.isLoaded(job.dock())
                || CarryRules.giveUp(memory.carryStartedAt, now, stuck(neran, memory) ? Integer.MAX_VALUE : 0)) {
            putBack(level, neran, colony);
            return false;
        }
        BlockState dock = level.getBlockState(job.dock());
        BlockPos front = dock.getBlock() instanceof TradeDockBlock
                ? job.dock().relative(dock.getValue(TradeDockBlock.FACING)) : job.dock();
        if (!WorkSupport.reach(neran, front)) {
            return false;
        }
        WorkSupport.strike(neran, job.dock());
        for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
            ItemStack stack = neran.inventory().getItem(i);
            if (!stack.isEmpty() && !WorkSupport.isOwnTool(neran, stack)) {
                neran.inventory().setItem(i, ItemStack.EMPTY);
                TradeCycle.deliver(level, colony, job.lane(), stack, neran.getUUID());
            }
        }
        done(neran, memory);
        memory.markProductive(now);
        return true;
    }

    /** The goods go back to storage; the lane will ask for them again. */
    static void putBack(ServerLevel level, ColonistEntity neran, Colony colony) {
        WorkSupport.returnCarried(level, colony, neran);
        TradeCycle.dropped(neran.getUUID());
        done(neran, neran.workMemory());
    }

    private static void done(ColonistEntity neran, WorkMemory memory) {
        memory.carry = WorkMemory.Carry.NONE;
        memory.dockJob = null;
        memory.dockStall = 0;
        memory.dockLast = null;
        WorkSupport.showCarried(neran);
        neran.setStatus(NeranStatus.WORKING);
    }

    /** Whether the Porter has stood on one spot too long to be walking. */
    private static boolean stuck(ColonistEntity neran, WorkMemory memory) {
        BlockPos here = neran.blockPosition();
        if (here.equals(memory.dockLast)) {
            memory.dockStall++;
        } else {
            memory.dockStall = 0;
            memory.dockLast = here.immutable();
        }
        return CarryRules.giveUp(0L, 0L, memory.dockStall);
    }
}
