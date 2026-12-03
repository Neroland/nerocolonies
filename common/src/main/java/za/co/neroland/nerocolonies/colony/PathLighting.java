package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ItemTarget;

/**
 * The world side of the Lamplighter's work: finding a laid path cell that wants a light, and setting
 * that light beside it from colony storage. The spacing and the side are {@link PathLights}' (pure).
 *
 * <p>A light is a fence post (the colony style's look of {@code minecraft:spruce_fence}) with a lantern on
 * it when storage holds both, otherwise a torch on the ground. It is placed only:
 * <ul>
 *   <li>inside the claim, in a loaded chunk, beside a path and never on one (the ground below is not a
 *       path, and the cell is not queued for one);</li>
 *   <li>off every building's ground, plot and work-site reserve, and off the active site;</li>
 *   <li>into air, or clearable vegetation that goes to colony storage first, never a protected block or a
 *       block entity, and never into a cell where a living entity stands.</li>
 * </ul>
 * Every block takes one matching item from storage; with nothing in store the light waits.
 *
 * <p>The lights set are recorded in the colony's {@link ColonyPaths.Network#lit()} list (capped), so a
 * light knocked down is set again and the spacing holds across restarts.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped is read or stored.
 */
public final class PathLighting {

    /** Laid cells looked at per call when choosing the next light. */
    private static final int SCAN_PER_CALL = 32;

    private PathLighting() {
    }

    /**
     * A light to set: {@code spot} is the cell the post (or torch) goes in, {@code path} the path cell it
     * lights, and {@code next} where the search continues.
     */
    public record Spot(BlockPos path, BlockPos spot, int next) {
    }

    /** Whether this colony's Lamplighters work now: lighting and paths on, not the gallery sandbox. */
    public static boolean enabled(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        return server != null && NeroColoniesConfig.LAMPLIGHTER_ENABLED.get()
                && NeroColoniesConfig.PATHS_ENABLED.get() && level.dimension().equals(colony.dimension())
                && !ColonyLife.isSandbox(server, colony.colonyId());
    }

    /**
     * The next laid path cell that wants a light, starting at index {@code start} of the laid list, or null
     * when none does (within this call's scan). Stale laid cells (no longer a path) and stale lights (no
     * longer standing) are pruned on the way.
     */
    @Nullable
    public static Spot next(ServerLevel level, Colony colony, int start) {
        MinecraftServer server = level.getServer();
        if (server == null) {
            return null;
        }
        ColonyPaths store = ColonyPaths.get(server);
        ColonyPaths.Network network = store.peek(colony.colonyId());
        if (network == null || network.laid().isEmpty()) {
            return null;
        }
        boolean changed = pruneLights(level, network);
        List<int[]> lights = new ArrayList<>(network.lit().size());
        for (Long light : network.lit()) {
            lights.add(new int[] {BlockPos.getX(light), BlockPos.getZ(light)});
        }
        List<ColonyConstruction.PlotRect> areas = Construction.groundAreas(server, colony.colonyId());
        List<Long> laid = network.laid();
        int index = Math.floorMod(start, laid.size());
        Spot found = null;
        for (int n = 0; n < SCAN_PER_CALL && !laid.isEmpty() && found == null; n++) {
            if (index >= laid.size()) {
                index = 0;
            }
            long packed = laid.get(index);
            BlockPos path = BlockPos.of(packed);
            if (!level.isLoaded(path)) {
                index++;
                continue;
            }
            boolean onPath = level.getBlockState(path).is(PathWork.PATHS);
            if (!onPath && colony.contains(path) && ColonyRepairs.enabled(level, colony)) {
                index++; // dug up: the repair check decides whether it is laid again (ColonyRepairs)
                continue;
            }
            if (!colony.contains(path) || !onPath) {
                laid.remove(index); // paved over by a building, dug up, or the claim moved
                changed = true;
                continue;
            }
            if (PathLights.needsLight(path.getX(), path.getZ(), lights)) {
                BlockPos spot = sideFor(level, colony, network, areas, path);
                if (spot != null) {
                    found = new Spot(path, spot, index + 1);
                }
            }
            index++;
        }
        if (changed) {
            store.touch();
        }
        return found;
    }

    /** The cell beside {@code path} where its light may go, best side first, or null when none will do. */
    @Nullable
    private static BlockPos sideFor(ServerLevel level, Colony colony, ColonyPaths.Network network,
            List<ColonyConstruction.PlotRect> areas, BlockPos path) {
        boolean north = isPath(level, path.north());
        boolean south = isPath(level, path.south());
        boolean east = isPath(level, path.east());
        boolean west = isPath(level, path.west());
        for (int[] side : PathLights.sides(north, south, east, west)) {
            int x = path.getX() + side[0];
            int z = path.getZ() + side[1];
            BlockPos probe = new BlockPos(x, path.getY(), z);
            if (!level.isLoaded(probe) || !colony.contains(probe) || PathWork.insideAreas(areas, x, z)) {
                continue;
            }
            int ground = Construction.groundAt(level, x, z);
            if (Math.abs(ground - (path.getY() + 1)) > 1) {
                continue; // a step up or down a bank: not beside this path
            }
            BlockPos spot = new BlockPos(x, ground, z);
            BlockState below = level.getBlockState(spot.below());
            if (below.is(PathWork.PATHS) || below.canBeReplaced() || !level.getFluidState(spot.below()).isEmpty()
                    || queued(network, x, z) || Construction.insideActiveSite(level.getServer(), colony.colonyId(),
                            spot)) {
                continue;
            }
            if (mayPlace(level, colony, spot)) {
                return spot;
            }
        }
        return null;
    }

    private static boolean isPath(ServerLevel level, BlockPos ground) {
        if (!level.isLoaded(ground)) {
            return false;
        }
        int y = Construction.groundAt(level, ground.getX(), ground.getZ()) - 1;
        return level.getBlockState(new BlockPos(ground.getX(), y, ground.getZ())).is(PathWork.PATHS);
    }

    /** Whether a path cell is queued in this column (a light would block it). */
    private static boolean queued(ColonyPaths.Network network, int x, int z) {
        for (Long cell : network.pending()) {
            if (BlockPos.getX(cell) == x && BlockPos.getZ(cell) == z) {
                return true;
            }
        }
        return false;
    }

    /** In the claim, air or clearable vegetation, nothing protected, no block entity, nobody standing in it. */
    private static boolean mayPlace(ServerLevel level, Colony colony, BlockPos pos) {
        return level.isLoaded(pos) && colony.contains(pos) && WorkSiteWork.mayTake(level, pos)
                && !occupied(level, pos);
    }

    private static boolean occupied(ServerLevel level, BlockPos pos) {
        return !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty();
    }

    /** Lights recorded that no longer stand leave the list (so the spot is lit again). */
    private static boolean pruneLights(ServerLevel level, ColonyPaths.Network network) {
        return network.lit().removeIf(cell -> lightGone(level, cell));
    }

    /** Whether a recorded light (packed position) is loaded and no longer stands: no torch, no lit post. */
    static boolean lightGone(ServerLevel level, long cell) {
        BlockPos pos = BlockPos.of(cell);
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        boolean torch = state.is(Blocks.TORCH);
        boolean lantern = !state.isAir() && WorkSiteWork.isLight(level.getBlockState(pos.above()));
        return !(torch || lantern);
    }

    /** Whether colony storage holds what one light takes: a torch, or a fence and a lantern. */
    public static boolean stocked(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (server == null) {
            return false;
        }
        ItemTarget torch = WorkSiteWork.itemFor(Blocks.TORCH);
        if (torch != null && ColonyStorage.count(server, colony.colonyId(), torch) >= 1) {
            return true;
        }
        ItemTarget fence = WorkSiteWork.itemFor(WorkSiteWork.fenceBlock(server, colony.colonyId()));
        ItemTarget lantern = WorkSiteWork.itemFor(Blocks.LANTERN);
        return fence != null && lantern != null && ColonyStorage.count(server, colony.colonyId(), fence) >= 1
                && ColonyStorage.count(server, colony.colonyId(), lantern) >= 1;
    }

    /** What {@link #place} did. */
    public enum Result {
        /** A light was set. */
        PLACED,
        /** Not now: nothing suitable in store, or the cell is busy. */
        WAIT,
        /** The spot no longer passes the rules: look for another. */
        SKIP
    }

    /**
     * Sets the light at {@code found}, re-checking every rule first. The caller has walked the Neran within
     * reach.
     */
    public static Result place(ServerLevel level, Colony colony, Spot found) {
        MinecraftServer server = level.getServer();
        if (server == null || !enabled(level, colony)) {
            return Result.WAIT;
        }
        BlockPos spot = found.spot();
        if (!mayPlace(level, colony, spot) || PathWork.insideAreas(
                Construction.groundAreas(server, colony.colonyId()), spot.getX(), spot.getZ())
                || level.getBlockState(spot.below()).is(PathWork.PATHS)) {
            return occupied(level, spot) ? Result.WAIT : Result.SKIP;
        }
        ColonyPaths store = ColonyPaths.get(server);
        ColonyPaths.Network network = store.network(colony.colonyId());
        Block fence = WorkSiteWork.fenceBlock(server, colony.colonyId());
        ItemTarget fenceItem = WorkSiteWork.itemFor(fence);
        ItemTarget lanternItem = WorkSiteWork.itemFor(Blocks.LANTERN);
        ItemTarget torchItem = WorkSiteWork.itemFor(Blocks.TORCH);
        BlockPos top = spot.above();
        boolean post = fenceItem != null && lanternItem != null
                && ColonyStorage.count(server, colony.colonyId(), fenceItem) >= 1
                && ColonyStorage.count(server, colony.colonyId(), lanternItem) >= 1
                && mayPlace(level, colony, top) && level.getBlockState(top).isAir();
        if (post) {
            if (!ColonyStorage.consume(server, colony.colonyId(), List.of(fenceItem, lanternItem))) {
                return Result.WAIT;
            }
            clear(level, colony, spot);
            BlockState joined = Block.updateFromNeighbourShapes(fence.defaultBlockState(), level, spot);
            level.setBlock(spot, joined, Block.UPDATE_ALL);
            level.setBlock(top, Blocks.LANTERN.defaultBlockState(), Block.UPDATE_ALL);
        } else {
            BlockState torch = Blocks.TORCH.defaultBlockState();
            if (torchItem == null || ColonyStorage.count(server, colony.colonyId(), torchItem) < 1) {
                return Result.WAIT;
            }
            if (!torch.canSurvive(level, spot)) {
                return Result.SKIP;
            }
            if (!ColonyStorage.consume(server, colony.colonyId(), List.of(torchItem))) {
                return Result.WAIT;
            }
            clear(level, colony, spot);
            level.setBlock(spot, torch, Block.UPDATE_ALL);
        }
        network.addLit(spot.asLong());
        store.touch();
        return Result.PLACED;
    }

    /** Clearable vegetation in the cell goes to colony storage first. */
    private static void clear(ServerLevel level, Colony colony, BlockPos pos) {
        BlockState existing = level.getBlockState(pos);
        if (!existing.isAir()) {
            Construction.breakToStorage(level, colony, pos, existing);
        }
    }
}
