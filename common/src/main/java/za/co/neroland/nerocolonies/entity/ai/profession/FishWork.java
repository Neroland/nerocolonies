package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FluidState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.WorkAccounting;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/**
 * The <b>Fisher</b>, from a Fishing Hut: finds a shore cell it can stand on beside open source water (at
 * least {@value FishingRules#MIN_WATER} connected source cells, inside the claim and within the trade's work
 * radius of its hut), walks there and fishes. Every {@value FishingRules#WAIT_MIN} to
 * {@value FishingRules#WAIT_MAX} ticks of standing at the water one fish bites, rolled on
 * {@link FishingRules#CATCH}. The catch is carried on foot ({@link GoodsWork}) or, with that off, put
 * straight into colony storage; each catch counts as productive work.
 *
 * <p>Nothing in the world is changed: no block is broken or placed. With no water in reach the Fisher
 * stands at its post (the search is retried now and then) and the trade's modest rolled output applies.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. The spot and the cast are session memory only.
 */
final class FishWork {

    /** Columns around the hut looked through, nearest first. */
    private static final List<int[]> COLUMNS = WorkGeometry.ringOffsets(0, 16);

    /** Columns looked at per call while searching. */
    private static final int SCAN_PER_CALL = 48;

    /** Ticks before a fruitless search starts again. */
    private static final long RETRY = 600L;

    /** How far (squared) from the shore cell the Fisher may stand to fish. */
    private static final double SHORE_REACH_SQR = 2.25D;

    private FishWork() {
    }

    static boolean work(ServerLevel level, ColonistEntity neran, Colony colony, ProfessionDefinition profession,
            BlockPos anchor) {
        Boolean trip = GoodsWork.carryOn(level, neran, colony, false);
        if (trip != null) {
            return trip;
        }
        WorkMemory memory = neran.workMemory();
        long now = level.getGameTime();
        if (memory.fishSpot != null && !stillGood(level, colony, memory.fishSpot, memory.fishWater)) {
            forgetSpot(memory);
        }
        if (memory.fishSpot == null) {
            if (now < memory.fishRetryAt && now >= memory.fishRetryAt - RETRY) {
                return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
            }
            if (!search(level, colony, memory, anchor, profession.workRadius())) {
                if (memory.fishCursor >= COLUMNS.size()) {
                    memory.fishCursor = 0;
                    memory.fishRetryAt = now + RETRY;
                }
                return GoodsWork.idle(level, neran, colony, anchor, profession.workRadius());
            }
        }
        BlockPos spot = memory.fishSpot;
        BlockPos water = memory.fishWater;
        if (spot == null || water == null) {
            return false;
        }
        if (!WorkSupport.reach(neran, spot, SHORE_REACH_SQR)) {
            memory.castAt = WorkAccounting.NEVER;
            return false;
        }
        neran.getLookControl().setLookAt(water.getX() + 0.5D, water.getY() + 0.5D, water.getZ() + 0.5D);
        neran.setStatus(NeranStatus.FISHING);
        if (memory.castAt == WorkAccounting.NEVER || now < memory.castAt) {
            memory.castAt = now;
            memory.castWait = FishingRules.waitTicks(
                    level.getRandom().nextInt(FishingRules.WAIT_MAX - FishingRules.WAIT_MIN + 1));
            return false;
        }
        if (!FishingRules.biteDue(memory.castAt, now, memory.castWait)) {
            return false;
        }
        memory.castAt = WorkAccounting.NEVER;
        Item fish = WorkSupport.item(FishingRules.catchFor(level.getRandom().nextInt(FishingRules.TOTAL_WEIGHT)));
        if (fish == null) {
            return false;
        }
        WorkSupport.strike(neran, water);
        ItemStack caught = new ItemStack(fish);
        if (GoodsWork.onFoot(level, colony)) {
            GoodsWork.pocket(level, colony, neran, List.of(caught), spot);
        } else {
            WorkSupport.store(level, colony, caught, spot);
        }
        neran.setStatus(NeranStatus.WORKING);
        ToolSupply.wear(level, colony, neran);
        WorkLedger.note(neran, WorkLedger.Task.FISHING, WorkLedger.Result.CAUGHT, true);
        memory.markProductive(now);
        return true;
    }

    /** Looks at the next columns for a fishing spot; true when one was found. */
    private static boolean search(ServerLevel level, Colony colony, WorkMemory memory, BlockPos anchor, int radius) {
        for (int n = 0; n < SCAN_PER_CALL && memory.fishCursor < COLUMNS.size(); n++) {
            int[] offset = COLUMNS.get(memory.fishCursor++);
            if (Math.max(Math.abs(offset[0]), Math.abs(offset[1])) > radius) {
                continue;
            }
            for (int dy = 1; dy >= -3; dy--) {
                BlockPos water = anchor.offset(offset[0], dy, offset[1]);
                if (!surfaceSource(level, colony, water)) {
                    continue;
                }
                if (!FishingRules.enoughWater(connected(level, colony, water))) {
                    continue;
                }
                BlockPos shore = shoreOf(level, colony, water);
                if (shore != null) {
                    memory.fishSpot = shore.immutable();
                    memory.fishWater = water.immutable();
                    memory.fishCursor = 0;
                    memory.castAt = WorkAccounting.NEVER;
                    return true;
                }
            }
        }
        return false;
    }

    /** A source water cell in the claim with open air above it. */
    private static boolean surfaceSource(ServerLevel level, Colony colony, BlockPos pos) {
        if (!WorkSupport.inClaim(level, colony, pos)) {
            return false;
        }
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) && fluid.isSource() && level.getBlockState(pos.above()).isAir();
    }

    /** Connected source water cells at this level, counted up to {@value FishingRules#MIN_WATER}. */
    private static int connected(ServerLevel level, Colony colony, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        open.add(start);
        seen.add(start);
        while (!open.isEmpty() && seen.size() < FishingRules.MIN_WATER) {
            BlockPos at = open.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = at.relative(side);
                if (!seen.contains(next) && surfaceSource(level, colony, next)) {
                    seen.add(next);
                    open.add(next);
                }
            }
        }
        return seen.size();
    }

    /** A cell beside the water a Neran can stand on, or null. */
    @Nullable
    private static BlockPos shoreOf(ServerLevel level, Colony colony, BlockPos water) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos beside = water.relative(side);
            for (BlockPos stand : new BlockPos[] {beside.above(), beside}) {
                if (WorkSupport.inClaim(level, colony, stand) && WorkSupport.standable(level, stand)) {
                    return stand;
                }
            }
        }
        return null;
    }

    /** Whether a remembered spot can still be fished: the water is still a source, the shore still standable. */
    private static boolean stillGood(ServerLevel level, Colony colony, BlockPos spot, @Nullable BlockPos water) {
        if (water == null || !level.isLoaded(spot) || !level.isLoaded(water)) {
            return water != null; // the chunk is away: keep it for now
        }
        return surfaceSource(level, colony, water) && WorkSupport.standable(level, spot);
    }

    private static void forgetSpot(WorkMemory memory) {
        memory.fishSpot = null;
        memory.fishWater = null;
        memory.castAt = WorkAccounting.NEVER;
    }
}
