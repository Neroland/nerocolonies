package za.co.neroland.nerocolonies.map;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Merges a colony's laid path cells into a few polylines for the map (1.1.0). Pure: it takes block x,z pairs and
 * returns x,z pairs, so a plain JVM test runs it.
 *
 * <p>The rule: cells are joined where they touch (sides first, then corners, since the router steps on sides);
 * each chain starts at a dead end where there is one, joins the cell it branches from, and keeps only its first
 * point, its last point and the points where it turns. A chain longer than {@link #MAX_POINTS_PER_LINE} points is
 * split into pieces that share their joining point. At most {@code maxLines} lines and {@code maxPoints} points
 * in all are returned; whatever does not fit is left out, never squeezed. The same cells always give the same
 * lines, so the map does not flicker between refreshes.
 *
 * <p>The input is cells the colony has already laid; nothing here records anyone's movement.
 */
public final class PathLines {

    /** Most points in one line (Core's {@code MapLine.MAX_POINTS}). */
    public static final int MAX_POINTS_PER_LINE = 64;
    /** Most lines one colony contributes to a query. */
    public static final int MAX_LINES_PER_COLONY = 32;
    /** Most line points one colony contributes to a query. */
    public static final int MAX_POINTS_PER_COLONY = 512;
    /** Most cells read per colony (the path store's own cap on laid cells). */
    public static final int MAX_CELLS = 4096;

    private static final int[][] STEPS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private PathLines() {
    }

    /**
     * The polylines for {@code xz} (x,z pairs of laid cells, duplicates allowed), each as its own x,z pair array of
     * 2..{@link #MAX_POINTS_PER_LINE} points.
     */
    public static List<int[]> polylines(int[] xz, int maxLines, int maxPoints) {
        List<int[]> out = new ArrayList<>();
        if (xz == null || xz.length < 4 || maxLines <= 0 || maxPoints < 2) {
            return out;
        }
        Set<Long> cells = new LinkedHashSet<>();
        for (int i = 0; i + 1 < xz.length && cells.size() < MAX_CELLS; i += 2) {
            cells.add(key(xz[i], xz[i + 1]));
        }
        List<Long> order = new ArrayList<>(cells);
        Comparator<Long> byPos = Comparator.<Long>comparingInt(PathLines::x).thenComparingInt(PathLines::z);
        order.sort(Comparator.<Long>comparingInt(c -> sideNeighbours(cells, c) == 1 ? 0 : 1).thenComparing(byPos));

        Set<Long> visited = new HashSet<>();
        int pointsUsed = 0;
        for (Long start : order) {
            if (visited.contains(start)) {
                continue;
            }
            List<Long> chain = new ArrayList<>();
            Long anchor = neighbour(cells, start, visited, true);
            if (anchor != null) {
                chain.add(anchor);
            }
            long cur = start;
            while (true) {
                visited.add(cur);
                chain.add(cur);
                Long next = neighbour(cells, cur, visited, false);
                if (next == null) {
                    break;
                }
                cur = next;
            }
            Long tail = closing(cells, chain, visited);
            if (tail != null) {
                chain.add(tail);
            }
            if (chain.size() < 2) {
                continue;
            }
            for (int[] piece : split(simplify(chain))) {
                int points = piece.length / 2;
                if (out.size() >= maxLines || pointsUsed + points > maxPoints) {
                    return out;
                }
                out.add(piece);
                pointsUsed += points;
            }
        }
        return out;
    }

    /** The first neighbour of {@code cell} (sides before corners) that is visited ({@code seen}) or not. */
    private static Long neighbour(Set<Long> cells, long cell, Set<Long> visited, boolean seen) {
        for (int[] s : STEPS) {
            long n = key(x(cell) + s[0], z(cell) + s[1]);
            if (cells.contains(n) && visited.contains(n) == seen) {
                return n;
            }
        }
        return null;
    }

    /** A visited cell the chain's last cell touches and could close onto: another chain, or this one's start. */
    private static Long closing(Set<Long> cells, List<Long> chain, Set<Long> visited) {
        long last = chain.get(chain.size() - 1);
        Long previous = chain.size() >= 2 ? chain.get(chain.size() - 2) : null;
        Set<Long> inChain = new HashSet<>(chain);
        for (int[] s : STEPS) {
            long n = key(x(last) + s[0], z(last) + s[1]);
            if (!cells.contains(n) || !visited.contains(n) || n == last || (previous != null && n == previous)) {
                continue;
            }
            if (!inChain.contains(n) || (chain.size() > 3 && n == chain.get(0))) {
                return n;
            }
        }
        return null;
    }

    private static int sideNeighbours(Set<Long> cells, long cell) {
        int n = 0;
        for (int i = 0; i < 4; i++) {
            if (cells.contains(key(x(cell) + STEPS[i][0], z(cell) + STEPS[i][1]))) {
                n++;
            }
        }
        return n;
    }

    /** First, last and every turning point. */
    static List<Long> simplify(List<Long> chain) {
        List<Long> out = new ArrayList<>();
        for (int i = 0; i < chain.size(); i++) {
            if (i == 0 || i == chain.size() - 1) {
                out.add(chain.get(i));
                continue;
            }
            long a = chain.get(i - 1);
            long b = chain.get(i);
            long c = chain.get(i + 1);
            int dx1 = Integer.signum(x(b) - x(a));
            int dz1 = Integer.signum(z(b) - z(a));
            int dx2 = Integer.signum(x(c) - x(b));
            int dz2 = Integer.signum(z(c) - z(b));
            if (dx1 != dx2 || dz1 != dz2) {
                out.add(b);
            }
        }
        return out;
    }

    /** Pieces of at most {@link #MAX_POINTS_PER_LINE} points, each starting where the last one ended. */
    static List<int[]> split(List<Long> points) {
        List<int[]> out = new ArrayList<>();
        int from = 0;
        while (from < points.size() - 1) {
            int to = Math.min(points.size(), from + MAX_POINTS_PER_LINE);
            int[] piece = new int[(to - from) * 2];
            for (int i = from; i < to; i++) {
                piece[(i - from) * 2] = x(points.get(i));
                piece[(i - from) * 2 + 1] = z(points.get(i));
            }
            out.add(piece);
            from = to - 1;
        }
        return out;
    }

    static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    static int x(long key) {
        return (int) (key >> 32);
    }

    static int z(long key) {
        return (int) key;
    }
}
