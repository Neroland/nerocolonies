package za.co.neroland.nerocolonies.colony.streets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Paths;

/**
 * Finds a way that may cross water and gaps on a bridge and climb a slope too steep to walk on a stairway
 * (since 2.0.0). It is the search of {@link Paths} with one more kind of step: a straight span.
 *
 * <p>Pure: no level, no server. Unit-tested.
 */
public final class Crossings {

    /** The longest look ahead for the water, the gap or the cliff a span is there for. */
    private static final int LOOK = 8;

    /** What a span costs on top of its length, so a short way round wins over a bridge. */
    private static final int COST_SPAN = 16;
    private static final int COST_DECK = 5;
    private static final int COST_CLIMB = 2;

    /** A bridge over water at least this long is raised so that a boat can pass under it. */
    static final int BOAT_SPAN = 7;

    /** How far the boards of such a bridge lie above the water. */
    static final int BOAT_ROOM = 3;

    private static final int MAX_LANDINGS = 3;

    private Crossings() {
    }

    /** The ground a way is looked for on. */
    public interface Ground extends Paths.Ground {

        /**
         * The lowest height a bridge's boards may have in this column (the first free block above the ground or
         * the water), or {@link Paths#UNUSABLE} where no bridge may pass.
         */
        int lowest(int x, int z);

        /** Whether the column is under water. */
        boolean water(int x, int z);
    }

    /**
     * One column of the way.
     *
     * @param walk   the height the feet are at
     * @param bridge whether it is built on a span, and does not lie on the ground
     * @param turn   for a span, the way its stair climbs, or {@link Turn#FLAT}
     * @param along  the way the span runs, or {@link Turn#FLAT} on the ground
     */
    public record Cell(int x, int z, int walk, boolean bridge, int turn, int along) {
    }

    /**
     * Looks for a cheapest way from the start to within {@code reach} columns of the goal.
     *
     * @param reach   how near to the goal is near enough; with 0 the goal itself is meant, otherwise the goal
     *                column is never entered
     * @param maxSpan the most columns one bridge or stairway may cover; 0 for none
     * @return the way with both ends, or an empty list
     */
    public static List<Cell> route(Ground ground, int sx, int sz, int gx, int gz, int reach, int minX, int minZ,
            int maxX, int maxZ, int maxSpan, int nodeCap) {
        if (sx < minX || sx > maxX || sz < minZ || sz > maxZ) {
            return List.of();
        }
        int startHeight = ground.heightAt(sx, sz);
        if (startHeight == Paths.UNUSABLE) {
            return List.of();
        }
        Map<Long, Node> nodes = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>(Crossings::compare);
        long[] sequence = {0L};
        Node start = new Node(sx, sz, startHeight, 0, estimate(sx, sz, gx, gz, reach), null, null, sequence[0]++);
        nodes.put(Paths.pack(sx, sz), start);
        open.add(start);
        int expanded = 0;
        while (!open.isEmpty()) {
            Node current = open.poll();
            if (current.closed || current.stale) {
                continue;
            }
            current.closed = true;
            if (arrived(current.x, current.z, gx, gz, reach)) {
                return unwind(current);
            }
            if (++expanded > Math.max(1, nodeCap)) {
                return List.of();
            }
            for (int turn = 0; turn < 4; turn++) {
                int nx = current.x + Turn.dx(turn);
                int nz = current.z + Turn.dz(turn);
                if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) {
                    continue;
                }
                if (!(reach > 0 && nx == gx && nz == gz)) {
                    int height = ground.heightAt(nx, nz);
                    if (height != Paths.UNUSABLE && Math.abs(height - current.height) <= Paths.MAX_STEP) {
                        int cost = current.cost + (ground.isPath(nx, nz) ? Paths.COST_PATH : Paths.COST_GROUND)
                                + (height != current.height ? Paths.COST_STEP : 0);
                        offer(nodes, open, sequence, nx, nz, height, cost, gx, gz, reach, current, null);
                    }
                }
                if (maxSpan > 0) {
                    spans(ground, nodes, open, sequence, current, turn, gx, gz, reach, minX, minZ, maxX, maxZ,
                            maxSpan);
                }
            }
        }
        return List.of();
    }

    private static void spans(Ground ground, Map<Long, Node> nodes, PriorityQueue<Node> open, long[] sequence,
            Node from, int turn, int gx, int gz, int reach, int minX, int minZ, int maxX, int maxZ, int maxSpan) {
        int[] lowest = new int[maxSpan];
        boolean water = false;
        boolean blocked = false;
        int landings = 0;
        int before = from.height;
        for (int k = 1; k <= maxSpan + 1; k++) {
            int x = from.x + Turn.dx(turn) * k;
            int z = from.z + Turn.dz(turn) * k;
            if (x < minX || x > maxX || z < minZ || z > maxZ || (reach > 0 && x == gx && z == gz)) {
                return;
            }
            int height = ground.heightAt(x, z);
            if (height == Paths.UNUSABLE || Math.abs(height - before) > Paths.MAX_STEP) {
                blocked = true;
            }
            if (!blocked && k >= LOOK) {
                return;
            }
            if (blocked && k > 1 && height != Paths.UNUSABLE) {
                int columns = k - 1;
                int[] walk = profile(from.height, height, lowest, columns, water);
                if (walk != null) {
                    int climbs = Math.abs(walk[columns - 1] - height) + Math.abs(walk[0] - from.height);
                    for (int i = 1; i < columns; i++) {
                        climbs += Math.abs(walk[i] - walk[i - 1]);
                    }
                    int cost = from.cost + COST_SPAN + COST_DECK * columns + COST_CLIMB * climbs + Paths.COST_GROUND;
                    offer(nodes, open, sequence, x, z, height, cost, gx, gz, reach, from, new Span(turn, walk));
                    if (++landings >= MAX_LANDINGS) {
                        return;
                    }
                }
            }
            if (k > maxSpan) {
                return;
            }
            lowest[k - 1] = ground.lowest(x, z);
            if (lowest[k - 1] == Paths.UNUSABLE) {
                return;
            }
            water |= ground.water(x, z);
            if (height != Paths.UNUSABLE) {
                before = height;
            }
        }
    }

    /**
     * The heights the feet have along a span of {@code n} columns between two landings, or null when a stairway
     * cannot join them over what lies in between. No two neighbours differ by more than one, and the way never
     * goes up and straight down again over a single block.
     *
     * @param lowest per column the lowest block its boards may be
     */
    @Nullable
    static int[] profile(int from, int to, int[] lowest, int n, boolean water) {
        if (n < 1 || Math.abs(from - to) > n) {
            return null;
        }
        int[] need = new int[n];
        for (int i = 0; i < n; i++) {
            need[i] = lowest[i] + 1;
            if (need[i] > Math.min(from + i + 1, to + n - i)) {
                return null;
            }
        }
        int[] over = need.clone();
        for (int i = 1; i < n; i++) {
            over[i] = Math.max(over[i], over[i - 1] - 1);
        }
        for (int i = n - 2; i >= 0; i--) {
            over[i] = Math.max(over[i], over[i + 1] - 1);
        }
        int level = Math.max(from, to);
        int top = level;
        if (water && n >= BOAT_SPAN) {
            int surface = Integer.MIN_VALUE;
            for (int i = 0; i < n; i++) {
                surface = Math.max(surface, lowest[i]);
            }
            top = Math.max(top, surface + BOAT_ROOM);
        }
        for (; top >= level; top--) {
            int[] walk = new int[n];
            for (int i = 0; i < n; i++) {
                walk[i] = Math.min(Math.min(from + i + 1, to + n - i), Math.max(over[i], top));
            }
            if (!peaked(walk, from, to)) {
                return walk;
            }
        }
        return null;
    }

    private static boolean peaked(int[] walk, int from, int to) {
        for (int i = 0; i < walk.length; i++) {
            int before = i == 0 ? from : walk[i - 1];
            int after = i == walk.length - 1 ? to : walk[i + 1];
            if (walk[i] > before && walk[i] > after) {
                return true;
            }
        }
        return false;
    }

    /** The way the stair of a span's column climbs, or {@link Turn#FLAT} for boards. */
    static int climb(int before, int walk, int after, int along) {
        if (walk == before + 1) {
            return along;
        }
        return walk == after + 1 ? Turn.opposite(along) : Turn.FLAT;
    }

    private static void offer(Map<Long, Node> nodes, PriorityQueue<Node> open, long[] sequence, int x, int z,
            int height, int cost, int gx, int gz, int reach, Node parent, @Nullable Span span) {
        long key = Paths.pack(x, z);
        Node known = nodes.get(key);
        if (known != null && (known.closed || known.cost <= cost)) {
            return;
        }
        if (known != null) {
            known.stale = true;
        }
        Node next = new Node(x, z, height, cost, estimate(x, z, gx, gz, reach), parent, span, sequence[0]++);
        nodes.put(key, next);
        open.add(next);
    }

    private static boolean arrived(int x, int z, int gx, int gz, int reach) {
        int far = Math.max(Math.abs(x - gx), Math.abs(z - gz));
        return far <= reach && (reach == 0 || far != 0);
    }

    private static int estimate(int x, int z, int gx, int gz, int reach) {
        return (Math.max(0, Math.abs(x - gx) - reach) + Math.max(0, Math.abs(z - gz) - reach)) * Paths.COST_PATH;
    }

    private static int compare(Node a, Node b) {
        int byTotal = Integer.compare(a.cost + a.estimate, b.cost + b.estimate);
        if (byTotal != 0) {
            return byTotal;
        }
        int byEstimate = Integer.compare(a.estimate, b.estimate);
        return byEstimate != 0 ? byEstimate : Long.compare(a.sequence, b.sequence);
    }

    private static List<Cell> unwind(Node end) {
        List<Cell> out = new ArrayList<>();
        for (Node node = end; node != null; node = node.parent) {
            out.add(new Cell(node.x, node.z, node.height, false, Turn.FLAT, Turn.FLAT));
            if (node.span != null && node.parent != null) {
                int[] walk = node.span.walk;
                int along = node.span.turn;
                for (int i = walk.length - 1; i >= 0; i--) {
                    int before = i == 0 ? node.parent.height : walk[i - 1];
                    int after = i == walk.length - 1 ? node.height : walk[i + 1];
                    out.add(new Cell(node.parent.x + Turn.dx(along) * (i + 1),
                            node.parent.z + Turn.dz(along) * (i + 1), walk[i], true,
                            climb(before, walk[i], after, along), along));
                }
            }
        }
        Collections.reverse(out);
        return List.copyOf(out);
    }

    /** What a way costs, counted as the search counts it, to weigh two ways against each other. */
    public static int cost(List<Cell> way, Ground ground) {
        int cost = 0;
        for (int i = 1; i < way.size(); i++) {
            Cell cell = way.get(i);
            Cell before = way.get(i - 1);
            if (cell.bridge()) {
                cost += COST_DECK + (before.bridge() ? 0 : COST_SPAN);
            } else {
                cost += ground.isPath(cell.x(), cell.z()) ? Paths.COST_PATH : Paths.COST_GROUND;
            }
            cost += Math.abs(cell.walk() - before.walk()) * COST_CLIMB;
        }
        return cost;
    }

    private record Span(int turn, int[] walk) {
    }

    private static final class Node {
        final int x;
        final int z;
        final int height;
        final int cost;
        final int estimate;
        final Node parent;
        final Span span;
        final long sequence;
        boolean closed;
        boolean stale;

        Node(int x, int z, int height, int cost, int estimate, @Nullable Node parent, @Nullable Span span,
                long sequence) {
            this.x = x;
            this.z = z;
            this.height = height;
            this.cost = cost;
            this.estimate = estimate;
            this.parent = parent;
            this.span = span;
            this.sequence = sequence;
        }
    }
}
