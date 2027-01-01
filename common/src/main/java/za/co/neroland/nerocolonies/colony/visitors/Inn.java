package za.co.neroland.nerocolonies.colony.visitors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.block.ReceptionDeskBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;

/** Where things are in a colony's Inn (since 2.0.0): its beds, its desk and its door. Session only. */
public final class Inn {

    /** One Inn: its level, the heads of its beds, and where somebody stands before and behind the desk. */
    record Place(int level, List<BlockPos> beds, @Nullable BlockPos desk, @Nullable BlockPos front,
            @Nullable BlockPos behind, BlockPos door) {
    }

    private record Cached(List<ColonyBuildings.Placed> from, long at, @Nullable Place place) {
    }

    private static final long LOOK_AGAIN = 600L;
    private static final Map<UUID, Cached> CACHE = new HashMap<>();

    private Inn() {
    }

    static void forget(UUID colony) {
        CACHE.remove(colony);
    }

    static void clear() {
        CACHE.clear();
    }

    /** The level of the best Inn, 0 without one. */
    public static int level(ServerLevel level, Colony colony) {
        int best = 0;
        for (ColonyBuildings.Placed placed : ColonyBuildings.withRole(level, colony, ColonyBuildings.ROLE_INN)) {
            best = Math.max(best, placed.blueprint().level());
        }
        return Math.min(3, best);
    }

    /** The best Inn, or null without one or while it is not loaded. */
    @Nullable
    static Place place(ServerLevel level, Colony colony) {
        List<ColonyBuildings.Placed> placed = ColonyBuildings.withRole(level, colony, ColonyBuildings.ROLE_INN);
        Cached cached = CACHE.get(colony.colonyId());
        long now = level.getGameTime();
        if (cached == null || !cached.from.equals(placed) || now - cached.at > LOOK_AGAIN || now < cached.at) {
            cached = new Cached(List.copyOf(placed), now, find(level, placed));
            CACHE.put(colony.colonyId(), cached);
        }
        return cached.place;
    }

    @Nullable
    private static Place find(ServerLevel level, List<ColonyBuildings.Placed> inns) {
        ColonyBuildings.Placed best = null;
        for (ColonyBuildings.Placed placed : inns) {
            if (placed.access() != null && (best == null || placed.blueprint().level() > best.blueprint().level())) {
                best = placed;
            }
        }
        if (best == null) {
            return null;
        }
        List<BlockPos> beds = new ArrayList<>();
        BlockPos desk = null;
        Direction facing = Direction.NORTH;
        for (BlockPos cell : best.blueprint().buildOrder()) {
            BlockPos pos = best.structure().origin().offset(best.blueprint().rotate(cell, best.structure().rotation()));
            if (!level.isLoaded(pos)) {
                return null;
            }
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof BedBlock && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
                beds.add(pos);
            } else if (desk == null && state.getBlock() instanceof ReceptionDeskBlock) {
                desk = pos;
                facing = state.getValue(ReceptionDeskBlock.FACING);
            }
        }
        return new Place(best.blueprint().level(), List.copyOf(beds), desk, desk == null ? null : desk.relative(facing),
                desk == null ? null : desk.relative(facing.getOpposite()), best.access());
    }

    /** Where the Innkeeper stands: behind the desk. */
    @Nullable
    public static BlockPos behindDesk(ServerLevel level, Colony colony) {
        Place place = place(level, colony);
        return place == null ? null : place.behind;
    }

    /** The desk itself. */
    @Nullable
    public static BlockPos desk(ServerLevel level, Colony colony) {
        Place place = place(level, colony);
        return place == null ? null : place.desk;
    }
}
