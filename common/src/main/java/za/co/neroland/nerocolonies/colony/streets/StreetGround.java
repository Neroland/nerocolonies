package za.co.neroland.nerocolonies.colony.streets;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyPaths;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.PathWork;
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;

/** The world as the street rules look at it. Reads loaded chunks only; made anew for every plan. */
final class StreetGround implements Crossings.Ground {

    /** Ground a bridge or a stairway may stand over. */
    static final TagKey<Block> BRIDGE_GROUND = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "bridge_ground"));

    private static final int UNDER_WATER = 1;

    final ServerLevel level;
    final Colony colony;
    final List<ColonyConstruction.PlotRect> areas;
    private final PathWork.LevelGround base;
    @Nullable
    private final ColonyStreets.Account account;
    private final Set<Long> paths = new HashSet<>();
    private final Map<Long, int[]> low = new HashMap<>();

    StreetGround(ServerLevel level, Colony colony, @Nullable PathWork.LevelGround base, int startX, int startZ) {
        this.level = level;
        this.colony = colony;
        this.areas = Construction.groundAreas(level.getServer(), colony.colonyId());
        this.account = ColonyStreets.get(level.getServer()).peek(colony.colonyId());
        ColonyPaths.Network network = ColonyPaths.get(level.getServer()).peek(colony.colonyId());
        Set<Long> pending = new HashSet<>();
        if (network != null) {
            for (Long cell : network.pending()) {
                pending.add(Paths.pack(BlockPos.getX(cell), BlockPos.getZ(cell)));
            }
            for (Long cell : network.laid()) {
                this.paths.add(Paths.pack(BlockPos.getX(cell), BlockPos.getZ(cell)));
            }
        }
        this.paths.addAll(pending);
        if (this.account != null) {
            this.paths.addAll(this.account.ways());
        }
        this.base = base != null ? base
                : new PathWork.LevelGround(level, colony, this.areas, pending, startX, startZ);
    }

    boolean missingChunk() {
        return this.base.missingChunk();
    }

    /** Packed columns that are a path, a stair or a bridge, laid or waiting. */
    Set<Long> paths() {
        return this.paths;
    }

    @Override
    public int heightAt(int x, int z) {
        return this.base.heightAt(x, z);
    }

    @Override
    public boolean isPath(int x, int z) {
        return this.base.isPath(x, z);
    }

    @Override
    public int lowest(int x, int z) {
        return low(x, z)[0];
    }

    @Override
    public boolean water(int x, int z) {
        return low(x, z)[1] == UNDER_WATER;
    }

    private int[] low(int x, int z) {
        return this.low.computeIfAbsent(Paths.pack(x, z), key -> look(x, z, key));
    }

    private int[] look(int x, int z, long key) {
        int[] none = {Paths.UNUSABLE, 0};
        BlockPos probe = new BlockPos(x, this.colony.beaconPos().getY(), z);
        if (!this.colony.contains(probe) || !this.level.isLoaded(probe) || PathWork.insideAreas(this.areas, x, z)
                || this.account != null && this.account.taken().contains(key)) {
            return none;
        }
        BlockPos top = new BlockPos(x, this.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        while (top.getY() > this.level.getMinY() && WorkSiteWork.mayTake(this.level, top)) {
            top = top.below();
        }
        BlockState state = this.level.getBlockState(top);
        if (state.getFluidState().is(FluidTags.WATER) && !state.hasBlockEntity()) {
            return new int[] {top.getY() + 1, UNDER_WATER};
        }
        boolean ground = state.is(BRIDGE_GROUND) || state.is(PathWork.PATH_GROUND);
        return ground && !Construction.offLimits(state) ? new int[] {top.getY() + 1, 0} : none;
    }

    /** The same ground as a tram line needs it: without the stairs on it, and with room for the car. */
    TramRules.Ground forTram() {
        return new TramRules.Ground() {
            private final Map<Long, Integer> known = new HashMap<>();

            @Override
            public int heightAt(int x, int z) {
                return this.known.computeIfAbsent(Paths.pack(x, z), key -> {
                    int height = StreetGround.this.heightAt(x, z);
                    if (height == Paths.UNUSABLE) {
                        return Paths.UNUSABLE;
                    }
                    if (StreetGround.this.account != null && StreetGround.this.account.stairs().contains(key)) {
                        height--;
                    }
                    return room(x, height, z) ? height : Paths.UNUSABLE;
                });
            }

            @Override
            public boolean isWay(int x, int z) {
                return StreetGround.this.isPath(x, z);
            }
        };
    }

    /** Whether a car fits: three blocks high over the track, and nothing solid close beside it. */
    private boolean room(int x, int height, int z) {
        for (int dy = 1; dy <= 2; dy++) {
            BlockPos over = new BlockPos(x, height + dy, z);
            if (!za.co.neroland.nerocolonies.colony.walls.Walls.free(this.level, over)) {
                return false;
            }
        }
        for (int turn = 0; turn < 4; turn++) {
            BlockPos side = new BlockPos(x + Turn.dx(turn), height + 1, z + Turn.dz(turn));
            if (!this.level.isLoaded(side)) {
                return false;
            }
            BlockState state = this.level.getBlockState(side);
            boolean solid = state.isCollisionShapeFullBlock(this.level, side);
            if (solid && !WorkSiteWork.mayTake(this.level, side)) {
                return false;
            }
        }
        return true;
    }
}
