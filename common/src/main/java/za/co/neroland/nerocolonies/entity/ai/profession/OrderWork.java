package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.orders.MakingRecipe;
import za.co.neroland.nerocolonies.colony.orders.OrderCycle;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/**
 * What a Neran does for the colony's orders (since 1.13.0), whatever its trade: fetch the parts from a box, work
 * them at its building, and carry the product to the Pickup Counter or back to a box. Between two batches it does
 * its usual work for a while, so an order never stops the kitchen or the forge.
 */
public final class OrderWork {

    /** Strokes of work a batch takes, one a second. */
    private static final int STROKES = 5;
    /** Ticks of ordinary work between two batches. */
    private static final int REST = 160;
    /** A workplace this near to a building's middle belongs to it. */
    private static final int NEAR = 12;
    /** Stacks a Neran can take along: its nine slots, one of them for its tool. */
    private static final int SLOTS = 8;

    private OrderWork() {
    }

    /**
     * Carries on with an order, or begins a batch.
     *
     * @return the work result while the Neran works on an order, or null when it is free for its usual work
     */
    @Nullable
    public static Boolean carryOn(ServerLevel level, ColonistEntity neran, Colony colony,
            ProfessionDefinition trade, BlockPos anchor) {
        WorkMemory memory = neran.workMemory();
        if (memory.carry == WorkMemory.Carry.ORDER) {
            return work(level, neran, colony, anchor, memory);
        }
        if (memory.carry == WorkMemory.Carry.NONE && WorkSupport.carrying(neran)
                || memory.carry == WorkMemory.Carry.GOODS && memory.goodsTrip) {
            return GoodsWork.carryOn(level, neran, colony, true); // left in the pocket by a restart
        }
        long now = level.getGameTime();
        if (memory.carry != WorkMemory.Carry.NONE || WorkSupport.carrying(neran)
                || now < memory.orderRest && memory.orderRest - now <= REST) {
            return null;
        }
        OrderCycle.dropped(colony.colonyId(), neran.getUUID());
        if (!OrderCycle.hasWork(level, colony, neran.professionId(), trade.toolItem())) {
            return null;
        }
        BlockPos box = GoodsWork.nearestBox(level, colony, neran.blockPosition());
        if (box == null) {
            return null;
        }
        neran.setStatus(NeranStatus.HAULING);
        // A box that cannot be reached is no reason to stop: the colony's stock is one store.
        if (!stuck(neran, memory) && !WorkSupport.reach(neran, box)) {
            return false;
        }
        OrderCycle.Batch batch = OrderCycle.start(level, colony, neran.professionId(), neran, trade.toolItem(), SLOTS);
        memory.orderStall = 0;
        memory.orderLast = null;
        if (batch == null) {
            memory.orderRest = now + REST;
            neran.setStatus(NeranStatus.WORKING);
            return null;
        }
        WorkSupport.strike(neran, box);
        pocket(level, neran, colony, batch.goods());
        memory.carry = WorkMemory.Carry.ORDER;
        memory.orderJob = batch.job();
        memory.orderDone = false;
        memory.orderStrokes = 0;
        memory.orderPlace = place(level, colony, batch.job().recipe(), anchor);
        memory.carryStartedAt = now;
        WorkSupport.showCarried(neran);
        return true;
    }

    private static void pocket(ServerLevel level, ColonistEntity neran, Colony colony, List<ItemStack> goods) {
        for (ItemStack stack : goods) {
            ItemStack rest = neran.inventory().addItem(stack);
            if (!rest.isEmpty()) {
                WorkSupport.store(level, colony, rest, neran.blockPosition());
            }
        }
    }

    /** Where the work is done: the Neran's own workplace when that is in a building that can do it. */
    private static BlockPos place(ServerLevel level, Colony colony, MakingRecipe recipe, BlockPos anchor) {
        ColonyBuildings.Placed best = null;
        for (ColonyBuildings.Placed placed : ColonyBuildings.placed(level, colony)) {
            if (recipe.buildings().contains(placed.structure().blueprint())
                    && (best == null || placed.centre().distSqr(anchor) < best.centre().distSqr(anchor))) {
                best = placed;
            }
        }
        if (best == null || best.centre().distSqr(anchor) <= (double) NEAR * NEAR) {
            return anchor;
        }
        return best.access() == null ? best.centre() : best.access();
    }

    private static Boolean work(ServerLevel level, ColonistEntity neran, Colony colony, BlockPos anchor,
            WorkMemory memory) {
        OrderCycle.Job job = memory.orderJob;
        long now = level.getGameTime();
        WorkSupport.showCarried(neran);
        if (job == null || !memory.orderDone && !OrderCycle.wanted(level.getServer(), colony, job)
                || now - memory.carryStartedAt > 2L * CarryRules.TRIP_TIMEOUT) {
            putBack(level, neran, colony);
            return false;
        }
        boolean stuck = stuck(neran, memory);
        if (memory.orderDone) {
            return handIn(level, neran, colony, memory, job, stuck);
        }
        BlockPos place = memory.orderPlace == null ? anchor : memory.orderPlace;
        if (!stuck && !WorkSupport.reach(neran, place)) {
            neran.setStatus(NeranStatus.HAULING);
            return false;
        }
        neran.setStatus(NeranStatus.WORKING);
        WorkSupport.strike(neran, place);
        memory.orderStall = 0;
        memory.markProductive(now);
        boolean last = ++memory.orderStrokes >= STROKES;
        effects(level, neran, job.recipe().kind(), last);
        if (!last) {
            return true;
        }
        List<ItemStack> parts = empty(neran);
        List<ItemStack> goods = complete(job, parts) ? OrderCycle.finish(level, colony, neran, job, parts) : null;
        if (goods == null) {
            OrderCycle.giveBack(level.getServer(), colony, neran, parts);
            done(level, neran, memory);
            return false;
        }
        pocket(level, neran, colony, goods);
        memory.orderDone = true;
        memory.carryStartedAt = now;
        WorkSupport.showCarried(neran);
        return true;
    }

    private static Boolean handIn(ServerLevel level, ColonistEntity neran, Colony colony, WorkMemory memory,
            OrderCycle.Job job, boolean stuck) {
        neran.setStatus(NeranStatus.HAULING);
        BlockPos to = job.last() ? OrderCycle.counter(level, colony, neran.blockPosition()) : null;
        if (to == null) {
            to = GoodsWork.nearestBox(level, colony, neran.blockPosition());
        }
        if (to != null && !stuck && !WorkSupport.reach(neran, to)) {
            return false;
        }
        if (to != null) {
            WorkSupport.strike(neran, to);
            level.playSound(null, to, SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.4F, 0.8F);
        }
        OrderCycle.deliver(level, colony, neran, job, empty(neran));
        done(level, neran, memory);
        return true;
    }

    /** Whether the Neran still holds every part it took along. */
    private static boolean complete(OrderCycle.Job job, List<ItemStack> parts) {
        int want = job.recipe().fuelFor(job.runs());
        for (MakingRecipe.Ingredient input : job.recipe().inputs()) {
            want += input.count() * job.runs();
        }
        return parts.stream().mapToInt(ItemStack::getCount).sum() == want;
    }

    /** Takes everything but its own tool out of a Neran's hands. */
    private static List<ItemStack> empty(ColonistEntity neran) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
            ItemStack stack = neran.inventory().getItem(i);
            if (!stack.isEmpty() && !WorkSupport.isOwnTool(neran, stack)) {
                neran.inventory().setItem(i, ItemStack.EMPTY);
                out.add(stack);
            }
        }
        return out;
    }

    private static void effects(ServerLevel level, ColonistEntity neran, MakingRecipe.Kind kind, boolean last) {
        BlockPos pos = neran.blockPosition();
        double x = neran.getX() + neran.getLookAngle().x * 0.6D;
        double y = neran.getY() + 1.1D;
        double z = neran.getZ() + neran.getLookAngle().z * 0.6D;
        SoundEvent sound = switch (kind) {
            case CRAFT -> last ? SoundEvents.VILLAGER_WORK_TOOLSMITH : SoundEvents.VILLAGER_WORK_FLETCHER;
            case SMELT -> SoundEvents.FURNACE_FIRE_CRACKLE;
            case MAKE -> SoundEvents.SMITHING_TABLE_USE;
        };
        level.playSound(null, pos, sound, SoundSource.NEUTRAL, 0.5F, 1.0F);
        if (kind == MakingRecipe.Kind.SMELT) {
            level.sendParticles(ParticleTypes.FLAME, x, y, z, 3, 0.1D, 0.05D, 0.1D, 0.01D);
            level.sendParticles(ParticleTypes.SMOKE, x, y + 0.2D, z, 4, 0.1D, 0.1D, 0.1D, 0.01D);
        } else {
            level.sendParticles(ParticleTypes.CRIT, x, y, z, 4, 0.1D, 0.1D, 0.1D, 0.05D);
        }
    }

    /** What is in the Neran's hands for an order goes back to storage; the order asks for it again. */
    static void putBack(ServerLevel level, ColonistEntity neran, Colony colony) {
        WorkSupport.returnCarried(level, colony, neran);
        OrderCycle.dropped(colony.colonyId(), neran.getUUID());
        done(level, neran, neran.workMemory());
    }

    private static void done(ServerLevel level, ColonistEntity neran, WorkMemory memory) {
        memory.carry = WorkMemory.Carry.NONE;
        memory.orderJob = null;
        memory.orderDone = false;
        memory.orderStrokes = 0;
        memory.orderStall = 0;
        memory.orderLast = null;
        memory.orderPlace = null;
        memory.orderRest = level.getGameTime() + REST;
        WorkSupport.showCarried(neran);
        neran.setStatus(NeranStatus.WORKING);
    }

    /** Whether the Neran has stood on one spot too long to be walking. */
    private static boolean stuck(ColonistEntity neran, WorkMemory memory) {
        BlockPos here = neran.blockPosition();
        if (here.equals(memory.orderLast)) {
            memory.orderStall++;
        } else {
            memory.orderStall = 0;
            memory.orderLast = here.immutable();
        }
        return CarryRules.giveUp(0L, 0L, memory.orderStall);
    }
}
