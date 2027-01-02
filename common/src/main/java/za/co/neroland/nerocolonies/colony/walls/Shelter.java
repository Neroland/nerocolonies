package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

import za.co.neroland.nerocolonies.colony.ColonyBuildings;

/** Finds the cells of a building where Nerans can wait out an alarm (since 2.0.0). */
public final class Shelter {

    private static final int MOST = 48;
    private static final int ROOF = 16;

    private Shelter() {
    }

    /** The cells under a roof that can be walked to from the building's door, those farthest inside first. */
    public static List<Long> inside(ServerLevel level, ColonyBuildings.Placed placed) {
        BlockPos from = placed.structure().origin();
        int width = placed.blueprint().width(placed.structure().rotation());
        int depth = placed.blueprint().depth(placed.structure().rotation());
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> todo = new ArrayDeque<>();
        List<Long> out = new ArrayList<>();
        if (placed.access() == null) {
            return out;
        }
        seen.add(placed.access());
        todo.add(placed.access());
        while (!todo.isEmpty()) {
            BlockPos at = todo.poll();
            int x = at.getX() - from.getX();
            int z = at.getZ() - from.getZ();
            if (x > 0 && z > 0 && x < width - 1 && z < depth - 1 && !level.getBlockState(at).is(BlockTags.DOORS)
                    && roofed(level, at)) {
                out.add(at.asLong());
            }
            for (Direction way : Direction.Plane.HORIZONTAL) {
                for (int up = 1; up >= -1; up--) {
                    BlockPos next = at.relative(way).above(up);
                    int dx = next.getX() - from.getX();
                    int dz = next.getZ() - from.getZ();
                    if (dx < -1 || dz < -1 || dx > width || dz > depth || Math.abs(next.getY() - from.getY()) > 3
                            || !free(level, next)) {
                        continue;
                    }
                    if (seen.add(next)) {
                        todo.add(next);
                    }
                    break;
                }
            }
        }
        java.util.Collections.reverse(out);
        return List.copyOf(out.size() > MOST ? out.subList(0, MOST) : out);
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.isLoaded(pos) && level.getFluidState(pos).isEmpty() && open(level, pos) && open(level, pos.above())
                && !level.getBlockState(below).getCollisionShape(level, below).isEmpty();
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(BlockTags.DOORS) || state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean roofed(ServerLevel level, BlockPos pos) {
        for (int up = 2; up < ROOF; up++) {
            if (!level.getBlockState(pos.above(up)).getCollisionShape(level, pos.above(up)).isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
