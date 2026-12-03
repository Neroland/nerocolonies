package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Route planning for the colony's paths: a bounded A* over ground columns from a building's front door
 * to the beacon. Pure (no world access, no Minecraft types), so it runs in a plain unit test on a fake
 * grid; {@code PathWork} supplies the real ground.
 *
 * <h2>The rules</h2>
 *
 * <ul>
 *   <li>Moves go to the four neighbouring columns, and only where the ground height changes by at most
 *       one block.</li>
 *   <li>An ordinary column costs {@value #COST_GROUND}, a column that is already a path (laid or waiting
 *       to be laid) costs {@value #COST_PATH}, so new routes join the streets that are already there.
 *       Each height step adds {@value #COST_STEP}. Costs are whole numbers (quarter blocks), so ties are
 *       exact and broken by a fixed order: no randomness and no hash iteration order.</li>
 *   <li>The goal is any usable column within {@value #GOAL_RADIUS} blocks (Chebyshev) of the beacon's
 *       column, never that column itself.</li>
 *   <li>The search never leaves the given bounds (the claim square) and gives up after
 *       {@code nodeCap} expansions, returning an empty route.</li>
 * </ul>
 */
public final class Paths {

    /** Cost of stepping onto an ordinary column, in quarter blocks. */
    public static final int COST_GROUND = 4;

    /** Cost of stepping onto a column that is already a path. */
    public static final int COST_PATH = 1;

    /** Extra cost of a one-block height step. */
    public static final int COST_STEP = 2;

    /** How close to the beacon (Chebyshev) a route may end. */
    public static final int GOAL_RADIUS = 2;

    /** The default bound on expanded columns. */
    public static final int DEFAULT_NODE_CAP = 20_000;

    /** The tallest step a route may take between neighbouring columns. */
    public static final int MAX_STEP = 1;

    /** A height that marks a column as unusable. */
    public static final int UNUSABLE = Integer.MIN_VALUE;

    private static final int[][] STEPS = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    private Paths() {
    }

    /** The ground a route is planned over. */
    public interface Ground {

        /**
         * The height of the walking surface of column {@code (x, z)}, or {@link #UNUSABLE} when no path
         * may be laid there.
         */
        int heightAt(int x, int z);

        /** Whether the column already carries a path, laid or waiting to be laid. */
        boolean isPath(int x, int z);
    }

    /** One ground column. */
    public record Column(int x, int z) {

        /** The column packed into one long (x high, z low). */
        public long pack() {
            return Paths.pack(this.x, this.z);
        }
    }

    /** Packs a column into a long. */
    public static long pack(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    /** The x of a packed column. */
    public static int unpackX(long packed) {
        return (int) (packed >> 32);
    }

    /** The z of a packed column. */
    public static int unpackZ(long packed) {
        return (int) packed;
    }

    /** Whether {@code (x, z)} is a goal column for a beacon at {@code (bx, bz)}. */
    public static boolean isGoal(int x, int z, int bx, int bz) {
        int dx = Math.abs(x - bx);
        int dz = Math.abs(z - bz);
        return Math.max(dx, dz) <= GOAL_RADIUS && (dx != 0 || dz != 0);
    }

    /**
     * Plans a route from {@code (sx, sz)} to the beacon at {@code (bx, bz)}, inside the inclusive bounds
     * {@code [minX, maxX] × [minZ, maxZ]}.
     *
     * @return the columns from start to goal, both included; empty when there is no route within the
     *         bounds and the node cap, or the start itself is unusable
     */
    public static List<Column> route(Ground ground, int sx, int sz, int bx, int bz, int minX, int minZ,
            int maxX, int maxZ, int nodeCap) {
        if (sx < minX || sx > maxX || sz < minZ || sz > maxZ) {
            return List.of();
        }
        int startHeight = ground.heightAt(sx, sz);
        if (startHeight == UNUSABLE) {
            return List.of();
        }
        if (isGoal(sx, sz, bx, bz)) {
            return List.of(new Column(sx, sz));
        }

        Map<Long, Node> nodes = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>(Paths::compare);
        long sequence = 0L;
        Node start = new Node(sx, sz, startHeight, 0, heuristic(sx, sz, bx, bz), null, sequence++);
        nodes.put(pack(sx, sz), start);
        open.add(start);

        int expanded = 0;
        while (!open.isEmpty()) {
            Node current = open.poll();
            if (current.closed || current.stale) {
                continue;
            }
            current.closed = true;
            if (isGoal(current.x, current.z, bx, bz)) {
                return unwind(current);
            }
            if (++expanded > Math.max(1, nodeCap)) {
                return List.of();
            }
            for (int[] step : STEPS) {
                int nx = current.x + step[0];
                int nz = current.z + step[1];
                if (nx < minX || nx > maxX || nz < minZ || nz > maxZ || (nx == bx && nz == bz)) {
                    continue;
                }
                long key = pack(nx, nz);
                Node known = nodes.get(key);
                if (known != null && known.closed) {
                    continue;
                }
                int height = known != null ? known.height : ground.heightAt(nx, nz);
                if (height == UNUSABLE || Math.abs(height - current.height) > MAX_STEP) {
                    continue;
                }
                int cost = current.cost + (ground.isPath(nx, nz) ? COST_PATH : COST_GROUND)
                        + (height != current.height ? COST_STEP : 0);
                if (known != null && known.cost <= cost) {
                    continue;
                }
                if (known != null) {
                    known.stale = true; // a cheaper way in: the old queue entry is skipped
                }
                Node next = new Node(nx, nz, height, cost, heuristic(nx, nz, bx, bz), current, sequence++);
                nodes.put(key, next);
                open.add(next);
            }
        }
        return List.of();
    }

    /** {@link #route} with {@link #DEFAULT_NODE_CAP}. */
    public static List<Column> route(Ground ground, int sx, int sz, int bx, int bz, int minX, int minZ,
            int maxX, int maxZ) {
        return route(ground, sx, sz, bx, bz, minX, minZ, maxX, maxZ, DEFAULT_NODE_CAP);
    }

    /**
     * A lower bound on the cost left: the Manhattan distance to the goal square, at the cheapest step
     * cost. Admissible, so the first goal taken off the queue is a cheapest route.
     */
    private static int heuristic(int x, int z, int bx, int bz) {
        int dx = Math.max(0, Math.abs(x - bx) - GOAL_RADIUS);
        int dz = Math.max(0, Math.abs(z - bz) - GOAL_RADIUS);
        return (dx + dz) * COST_PATH;
    }

    /** Lowest estimate first; then lowest remaining estimate; then the order the node was found in. */
    private static int compare(Node a, Node b) {
        int byTotal = Integer.compare(a.cost + a.estimate, b.cost + b.estimate);
        if (byTotal != 0) {
            return byTotal;
        }
        int byEstimate = Integer.compare(a.estimate, b.estimate);
        if (byEstimate != 0) {
            return byEstimate;
        }
        return Long.compare(a.sequence, b.sequence);
    }

    private static List<Column> unwind(Node end) {
        List<Column> out = new ArrayList<>();
        for (Node node = end; node != null; node = node.parent) {
            out.add(new Column(node.x, node.z));
        }
        Collections.reverse(out);
        return List.copyOf(out);
    }

    private static final class Node {

        final int x;
        final int z;
        final int height;
        final int cost;
        final int estimate;
        final Node parent;
        final long sequence;
        boolean closed;
        boolean stale;

        Node(int x, int z, int height, int cost, int estimate, Node parent, long sequence) {
            this.x = x;
            this.z = z;
            this.height = height;
            this.cost = cost;
            this.estimate = estimate;
            this.parent = parent;
            this.sequence = sequence;
        }
    }
}
