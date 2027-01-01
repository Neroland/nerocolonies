package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStorageBlocks;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/**
 * <b>Goods on foot</b>: what a Miner, Farmer or Forester gathers (and, since 1.0.0, what a Fisher catches, a
 * Rancher gathers in its pen or a Porter picks up) goes into its nine-slot carry inventory
 * first, and the Neran walks the load to the nearest Storage Crate or Colony Depot of its colony in this
 * dimension, when it cannot take the next drop, when the load reaches {@value CarryRules#LOAD} items, or
 * when it has nothing else to do (see {@link CarryRules}).
 *
 * <p>Goods only ever move. A drop that does not fit the inventory goes straight into colony storage (and,
 * if storage is full too, onto the ground, as before). A walk that takes too long or gets nowhere is given
 * up and the load is stored directly where the Neran stands, and so is a load whose colony has no box in
 * this dimension. When the work goal stops (the working day ends, the Neran is pulled off), the load is
 * stored directly too, so goods never wait in a pocket overnight. The Neran's own tool is never deposited.
 * With {@code carryGoodsOnFoot} off, or with no box standing, every drop goes straight to storage exactly
 * as it did before 1.0.0.
 *
 * <p>Storage itself is the colony's one shared store; a box is where the goods are handed in. The colony
 * tick's rolled outputs are untouched: gathering still marks productive work, so a working Neran is never
 * paid twice.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Items and block positions in the colony's claim.
 */
public final class GoodsWork {

    private GoodsWork() {
    }

    /** Whether drops are carried on foot here: the config allows it and the colony has a box in this dimension. */
    static boolean onFoot(ServerLevel level, Colony colony) {
        return NeroColoniesConfig.CARRY_GOODS_ON_FOOT.get() && nearestBox(level, colony, colony.beaconPos()) != null;
    }

    /**
     * Breaks a block the way {@link Construction#breakToStorage} does, but with goods on foot the drops go
     * into the Neran's carry inventory first; whatever does not fit goes straight to storage.
     */
    static void collect(ServerLevel level, Colony colony, ColonistEntity neran, BlockPos pos, BlockState state) {
        if (!onFoot(level, colony)) {
            Construction.breakToStorage(level, colony, pos, state);
            return;
        }
        //? if >=26.4 {
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, null, ItemStack.EMPTY);
        //?} else {
        /*List<ItemStack> drops = Block.getDrops(state, level, pos, null);
        *///?}
        level.removeBlock(pos, false);
        pocket(level, colony, neran, drops, pos);
    }

    /** Puts gathered stacks in the Neran's carry inventory (overflow straight to storage, never voided). */
    static void pocket(ServerLevel level, Colony colony, ColonistEntity neran, List<ItemStack> stacks, BlockPos at) {
        boolean carried = false;
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) {
                continue;
            }
            ItemStack rest = neran.inventory().addItem(stack.copy());
            if (rest.getCount() != stack.getCount()) {
                carried = true;
            }
            if (!rest.isEmpty()) {
                WorkSupport.store(level, colony, rest, at);
            }
        }
        if (carried) {
            neran.workMemory().carry = WorkMemory.Carry.GOODS;
            WorkSupport.showCarried(neran);
        }
    }

    /**
     * Carries on with goods on foot. Call at the start of a gatherer's work (with {@code roundOver} false)
     * and again where it would otherwise stand idle (with {@code roundOver} true).
     *
     * @return the work result while the Neran is walking a load to storage (false while walking, true on
     *         the hand-in), or null when it is free to gather
     */
    @Nullable
    static Boolean carryOn(ServerLevel level, ColonistEntity neran, Colony colony, boolean roundOver) {
        WorkMemory memory = neran.workMemory();
        if (!WorkSupport.carrying(neran)) {
            endTrip(memory);
            return null;
        }
        if (memory.carry == WorkMemory.Carry.NONE) {
            memory.carry = WorkMemory.Carry.GOODS; // goods still in the pocket after a restart
        }
        if (memory.carry != WorkMemory.Carry.GOODS) {
            return null; // somebody else's delivery; not ours to touch
        }
        long now = level.getGameTime();
        if (!memory.goodsTrip) {
            if (!CarryRules.deposit(carried(neran), hasFreeSlot(neran), roundOver,
                    PorterWork.cart(level, neran, colony) ? CarryRules.CART_LOAD : CarryRules.LOAD)) {
                return null;
            }
            memory.goodsTrip = true;
            memory.carryStartedAt = now;
            memory.goodsStall = 0;
            memory.goodsLast = null;
        }
        neran.setStatus(NeranStatus.HAULING);
        WorkSupport.showCarried(neran);
        BlockPos box = NeroColoniesConfig.CARRY_GOODS_ON_FOOT.get()
                ? nearestBox(level, colony, neran.blockPosition()) : null;
        BlockPos here = neran.blockPosition();
        if (here.equals(memory.goodsLast)) {
            memory.goodsStall++;
        } else {
            memory.goodsStall = 0;
            memory.goodsLast = here.immutable();
        }
        if (box == null || !colony.contains(box) || !level.isLoaded(box)
                || CarryRules.giveUp(memory.carryStartedAt, now, memory.goodsStall)) {
            settleHere(level, neran, colony); // no box to walk to, or it cannot be reached: stored directly
            return true;
        }
        if (!WorkSupport.reach(neran, box)) {
            return false;
        }
        WorkSupport.strike(neran, box);
        settleHere(level, neran, colony); // handed in at the box
        return true;
    }

    /** Where a gatherer would stand idle: walk its load to storage if it carries one, else stand its post. */
    static boolean idle(ServerLevel level, ColonistEntity neran, Colony colony, BlockPos anchor, int radius) {
        Boolean trip = carryOn(level, neran, colony, true);
        return trip != null ? trip : WorkSupport.atPost(neran, anchor, radius);
    }

    /**
     * Stores whatever goods the Neran is carrying on foot directly into colony storage. Called when its work
     * goal stops, so a load is never left in a pocket. Does nothing for a delivery that is not goods.
     */
    public static void settle(ServerLevel level, ColonistEntity neran, @Nullable Colony colony) {
        WorkMemory memory = neran.workMemory();
        if (colony != null && memory.carry == WorkMemory.Carry.DOCK) {
            DockWork.putBack(level, neran, colony); // a trade lane's stack goes back the same way
            return;
        }
        if (colony != null && memory.carry == WorkMemory.Carry.ORDER) {
            OrderWork.putBack(level, neran, colony); // and so do the parts of an order
            return;
        }
        if (colony == null || memory.carry != WorkMemory.Carry.GOODS) {
            return;
        }
        settleHere(level, neran, colony);
    }

    private static void settleHere(ServerLevel level, ColonistEntity neran, Colony colony) {
        WorkSupport.returnCarried(level, colony, neran);
        WorkMemory memory = neran.workMemory();
        memory.carry = WorkMemory.Carry.NONE;
        endTrip(memory);
        neran.setStatus(NeranStatus.WORKING);
    }

    private static void endTrip(WorkMemory memory) {
        if (memory.carry == WorkMemory.Carry.GOODS) {
            memory.carry = WorkMemory.Carry.NONE;
        }
        memory.goodsTrip = false;
        memory.goodsStall = 0;
        memory.goodsLast = null;
    }

    /** Items carried, the Neran's own tool not counted. */
    static int carried(ColonistEntity neran) {
        int count = 0;
        var trade = neran.profession();
        Item tool = trade == null ? null : trade.toolItem();
        for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
            ItemStack stack = neran.inventory().getItem(i);
            if (!stack.isEmpty() && (tool == null || !stack.is(tool))) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** Whether the carry inventory has an empty slot for the next drop. */
    private static boolean hasFreeSlot(ColonistEntity neran) {
        for (int i = 0; i < neran.inventory().getContainerSize(); i++) {
            if (neran.inventory().getItem(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** The colony's nearest Storage Crate or Colony Depot in this dimension, or null. */
    @Nullable
    static BlockPos nearestBox(ServerLevel level, Colony colony, BlockPos from) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ColonyStorageBlocks.Box box : ColonyStorageBlocks.get(level.getServer()).boxes(colony.colonyId())) {
            if (!box.dimension().equals(level.dimension())) {
                continue;
            }
            double distance = box.pos().distSqr(from);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = box.pos();
            }
        }
        return best;
    }
}
