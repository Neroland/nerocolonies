package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * What a Forester does with a tree, apart from walking there. Pure: which leaves may be felled,
 * which sapling goes back in the ground, and which leaf blocks belong to the tree. The world side
 * is {@link ForestWork}.
 */
public final class TreeRules {

    /** Most leaves one tree is worth breaking. The rest are left to decay. */
    public static final int LEAF_CAP = 48;

    /** How far from a stump a leaf still counts as that tree's. */
    public static final int LEAF_REACH = 6;

    private TreeRules() {
    }

    /**
     * A leaf block may be felled when it is a leaf and not player-placed. Persistent leaves are
     * someone's build and are left alone.
     */
    public static boolean mayFellLeaf(boolean isLeaf, boolean persistent) {
        return isLeaf && !persistent;
    }

    /**
     * Saplings to try, matching kind first, then the fallbacks, and only kinds {@code available}
     * says the colony can plant. A null preferred kind is skipped.
     */
    public static List<String> replantOrder(String preferred, List<String> fallbacks, Predicate<String> available) {
        List<String> out = new ArrayList<>();
        if (preferred != null && !preferred.isEmpty() && available.test(preferred) && !out.contains(preferred)) {
            out.add(preferred);
        }
        if (fallbacks != null) {
            for (String name : fallbacks) {
                if (name != null && !name.isEmpty() && !out.contains(name) && available.test(name)) {
                    out.add(name);
                }
            }
        }
        return List.copyOf(out);
    }

    /**
     * Leaves connected to {@code seeds} (the stump positions, which need not themselves be leaves),
     * through {@code isLeaf}, at most {@code cap}, and never further than {@code reach} blocks
     * (Chebyshev) from the nearest seed. The walk goes through leaves only, so air does not open
     * the whole claim. Returns what it found, in discovery order, and stops at the cap.
     */
    public static List<BlockPos> collectLeaves(List<BlockPos> seeds, Predicate<BlockPos> isLeaf, int cap, int reach) {
        if (seeds == null || seeds.isEmpty() || cap <= 0 || reach < 0 || isLeaf == null) {
            return List.of();
        }
        Set<Long> origins = new HashSet<>();
        for (BlockPos seed : seeds) {
            if (seed != null) {
                origins.add(seed.asLong());
            }
        }
        if (origins.isEmpty()) {
            return List.of();
        }
        Set<Long> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos seed : seeds) {
            if (seed != null && seen.add(seed.asLong())) {
                queue.add(seed.immutable());
            }
        }
        while (!queue.isEmpty() && out.size() < cap) {
            BlockPos pos = queue.poll();
            boolean origin = origins.contains(pos.asLong());
            boolean leaf = !origin && isLeaf.test(pos);
            if (leaf) {
                out.add(pos.immutable());
                if (out.size() >= cap) {
                    break;
                }
            }
            if (!origin && !leaf) {
                continue;
            }
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (seen.contains(next.asLong()) || !near(seeds, next, reach)) {
                    continue;
                }
                if (seen.add(next.asLong())) {
                    queue.add(next);
                }
            }
        }
        return List.copyOf(out);
    }

    private static boolean near(List<BlockPos> seeds, BlockPos pos, int reach) {
        for (BlockPos seed : seeds) {
            if (seed == null) {
                continue;
            }
            int dx = Math.abs(pos.getX() - seed.getX());
            int dy = Math.abs(pos.getY() - seed.getY());
            int dz = Math.abs(pos.getZ() - seed.getZ());
            if (Math.max(dx, Math.max(dy, dz)) <= reach) {
                return true;
            }
        }
        return false;
    }
}
