package za.co.neroland.nerocolonies.colony.trade;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.block.TradeDockBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;

/**
 * Finds the one dock a colony trades from (since 1.10.0): the dock block in its best finished Trade Dock
 * building, or else a dock a player set down in the claim, which counts as level 1.
 */
public final class TradeDocks {

    /** Layers of a building searched for its dock block. */
    private static final int LAYERS = 4;

    private TradeDocks() {
    }

    /** Checks the remembered dock and looks for a better one. Reads loaded chunks only. */
    @Nullable
    static ColonyTrade.Dock refresh(ServerLevel level, Colony colony, ColonyTrade store,
            ColonyTrade.Account account) {
        ColonyTrade.Dock dock = account.dock;
        if (dock != null && dock.dimension().equals(level.dimension()) && level.isLoaded(dock.pos())) {
            BlockState there = level.getBlockState(dock.pos());
            if (!isDock(there) || !colony.contains(dock.pos())) {
                dock = null;
            } else if (there.getValue(TradeDockBlock.FACING) != dock.facing()) {
                dock = new ColonyTrade.Dock(dock.dimension(), dock.pos(), there.getValue(TradeDockBlock.FACING),
                        dock.level());
            }
        }
        for (ColonyBuildings.Placed building : ColonyBuildings.withRole(level, colony,
                ColonyBuildings.ROLE_TRADE_DOCK)) {
            int rank = Math.max(1, building.blueprint().level());
            if (dock != null && dock.level() >= rank) {
                continue;
            }
            BlockPos found = search(level, building);
            if (found != null) {
                dock = new ColonyTrade.Dock(level.dimension(), found,
                        level.getBlockState(found).getValue(TradeDockBlock.FACING), rank);
            }
        }
        if (dock == null ? account.dock != null : !dock.equals(account.dock)) {
            account.dock = dock;
            store.setDirty();
        }
        return dock;
    }

    /** A player opened the dock at {@code pos}: it becomes the colony's dock when there is no other. */
    static void opened(ServerLevel level, Colony colony, ColonyTrade store, ColonyTrade.Account account,
            BlockPos pos) {
        if (refresh(level, colony, store, account) != null) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (isDock(state) && colony.contains(pos)) {
            account.dock = new ColonyTrade.Dock(level.dimension(), pos.immutable(),
                    state.getValue(TradeDockBlock.FACING), 1);
            store.setDirty();
        }
    }

    /** Shows how full the dock is. */
    static void show(ServerLevel level, ColonyTrade.Dock dock, int pile) {
        if (!dock.dimension().equals(level.dimension()) || !level.isLoaded(dock.pos())) {
            return;
        }
        BlockState state = level.getBlockState(dock.pos());
        if (isDock(state) && state.getValue(TradeDockBlock.LOAD) != pile) {
            level.setBlock(dock.pos(), state.setValue(TradeDockBlock.LOAD, pile), 2);
        }
    }

    static boolean isDock(BlockState state) {
        return state.is(NeroColoniesBlocks.TRADE_DOCK.get());
    }

    @Nullable
    private static BlockPos search(ServerLevel level, ColonyBuildings.Placed building) {
        BlockPos origin = building.structure().origin();
        int width = building.blueprint().width(building.structure().rotation());
        int depth = building.blueprint().depth(building.structure().rotation());
        BlockPos end = origin.offset(width - 1, LAYERS - 1, depth - 1);
        if (!level.isLoaded(origin) || !level.isLoaded(end)) {
            return null;
        }
        for (BlockPos pos : BlockPos.betweenClosed(origin, end)) {
            if (level.isLoaded(pos) && isDock(level.getBlockState(pos))) {
                return pos.immutable();
            }
        }
        return null;
    }
}
