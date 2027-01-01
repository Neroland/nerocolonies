package za.co.neroland.nerocolonies.colony.designs;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

/**
 * Whether Nerans can live or work in a drawing (since 1.16.0). Pure: it sees a grid of cells with flags and knows no
 * Minecraft class. The front faces {@code +z}, and the bottom layer stands on the ground like the floor of any other
 * building of a colony, so a Neran outside has its feet at layer 0.
 */
public final class DesignRules {

    /** Something a Neran cannot walk through. */
    public static final int SOLID = 1;
    /** A Neran can stand on it. */
    public static final int STAND = 1 << 1;
    /** A door a Neran can open. */
    public static final int DOOR = 1 << 2;
    /** Light does not pass. */
    public static final int OPAQUE = 1 << 3;
    /** The foot of a bed. */
    public static final int BED = 1 << 4;
    /** The station the trade needs. */
    public static final int STATION = 1 << 5;
    /** It falls when nothing is under it. */
    public static final int FALLS = 1 << 6;
    /** Something is built here. */
    public static final int BUILT = 1 << 7;

    /** The shortest side a building may have. */
    public static final int SMALLEST = 3;

    /** Most beds of one home. */
    public static final int MAX_BEDS = 24;

    /** How much open sky a roofed spot may have and still need a lamp: two steps in from under the sky. */
    private static final int SKY_IS_NEAR = 12;

    /** A drawing as flags and light levels, both indexed {@code (y * depth + z) * width + x}. */
    public record Grid(int width, int height, int depth, int[] cells, int[] light) {

        int index(int x, int y, int z) {
            return (y * this.depth + z) * this.width + x;
        }

        boolean inside(int x, int y, int z) {
            return x >= 0 && y >= 0 && z >= 0 && x < this.width && y < this.height && z < this.depth;
        }

        int at(int x, int y, int z) {
            return inside(x, y, z) ? this.cells[index(x, y, z)] : 0;
        }

        boolean is(int x, int y, int z, int flag) {
            return (at(x, y, z) & flag) != 0;
        }
    }

    private DesignRules() {
    }

    /**
     * What is wrong with a drawing, each with a number for its sentence; empty when it is fine.
     *
     * @param needsStation whether its trade needs a station
     */
    public static Map<DesignProblem, Integer> check(Grid grid, Design.Purpose purpose, boolean needsStation) {
        Map<DesignProblem, Integer> problems = new EnumMap<>(DesignProblem.class);
        if (grid.width() < SMALLEST || grid.height() < SMALLEST || grid.depth() < SMALLEST) {
            problems.put(DesignProblem.TOO_SMALL, SMALLEST);
            return problems;
        }
        put(problems, DesignProblem.FALLING, falling(grid));
        if (!hasFloor(grid)) {
            problems.put(DesignProblem.NO_FLOOR, 0);
        }
        int doors = count(grid, DOOR);
        if (purpose == Design.Purpose.HOME && doors == 0) {
            problems.put(DesignProblem.NO_DOOR, 0);
        }
        boolean[] reached = reach(grid);
        if (!isWalkable(grid, reached, purpose)) {
            problems.put(DesignProblem.NO_WAY_IN, 0);
            return problems;
        }
        if (purpose == Design.Purpose.HOME) {
            int beds = count(grid, BED);
            if (beds == 0) {
                problems.put(DesignProblem.NO_BED, 0);
            } else if (beds > MAX_BEDS) {
                problems.put(DesignProblem.TOO_MANY_BEDS, MAX_BEDS);
            }
            put(problems, DesignProblem.BED_OUT_OF_REACH, outOfReach(grid, reached, BED));
        }
        if (needsStation) {
            int stations = count(grid, STATION);
            if (stations == 0) {
                problems.put(DesignProblem.NO_STATION, 0);
            } else if (outOfReach(grid, reached, STATION) == stations) {
                problems.put(DesignProblem.STATION_OUT_OF_REACH, 0);
            }
        }
        put(problems, DesignProblem.TOO_DARK, dark(grid, reached));
        return problems;
    }

    private static void put(Map<DesignProblem, Integer> problems, DesignProblem problem, int count) {
        if (count > 0) {
            problems.put(problem, count);
        }
    }

    static int count(Grid grid, int flag) {
        int count = 0;
        for (int cell : grid.cells()) {
            if ((cell & flag) != 0) {
                count++;
            }
        }
        return count;
    }

    private static int falling(Grid grid) {
        int count = 0;
        for (int y = 1; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (grid.is(x, y, z, FALLS) && !grid.is(x, y - 1, z, SOLID)) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /** Whether at least half of the ground a building covers has something solid on it. */
    private static boolean hasFloor(Grid grid) {
        int covered = 0;
        int floor = 0;
        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < grid.width(); x++) {
                boolean built = false;
                for (int y = 0; y < grid.height() && !built; y++) {
                    built = grid.is(x, y, z, BUILT);
                }
                if (built) {
                    covered++;
                    if (grid.is(x, 0, z, SOLID)) {
                        floor++;
                    }
                }
            }
        }
        return covered > 0 && floor * 2 >= covered;
    }

    /** Whether a Neran can stand with its feet in this cell. */
    private static boolean standable(Grid grid, int x, int y, int z) {
        return !grid.is(x, y, z, SOLID) && !grid.is(x, y + 1, z, SOLID) && (y == 0 || grid.is(x, y - 1, z, STAND));
    }

    /** Every cell a Neran can walk to from in front of the building, one step up or down at a time. */
    static boolean[] reach(Grid grid) {
        int width = grid.width();
        int depth = grid.depth();
        boolean[] reached = new boolean[width * depth * (grid.height() + 1)];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        for (int x = 0; x < width; x++) {
            step(grid, reached, queue, x, 0, depth, x, depth - 1);
        }
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            step(grid, reached, queue, at[0], at[1], at[2], at[0] + 1, at[2]);
            step(grid, reached, queue, at[0], at[1], at[2], at[0] - 1, at[2]);
            step(grid, reached, queue, at[0], at[1], at[2], at[0], at[2] + 1);
            step(grid, reached, queue, at[0], at[1], at[2], at[0], at[2] - 1);
        }
        return reached;
    }

    private static void step(Grid grid, boolean[] reached, ArrayDeque<int[]> queue, int x, int y, int z, int toX,
            int toZ) {
        if (toX < 0 || toZ < 0 || toX >= grid.width() || toZ >= grid.depth()) {
            return;
        }
        for (int toY = Math.max(0, y - 1); toY <= Math.min(grid.height(), y + 1); toY++) {
            int index = (toY * grid.depth() + toZ) * grid.width() + toX;
            if (reached[index] || !standable(grid, toX, toY, toZ)
                    || toY > y && grid.is(x, y + 2, z, SOLID)
                    || toY < y && grid.is(toX, y + 1, toZ, SOLID)) {
                continue;
            }
            reached[index] = true;
            queue.add(new int[] {toX, toY, toZ});
        }
    }

    private static boolean reached(Grid grid, boolean[] reached, int x, int y, int z) {
        return x >= 0 && z >= 0 && y >= 0 && x < grid.width() && z < grid.depth() && y <= grid.height()
                && reached[(y * grid.depth() + z) * grid.width() + x];
    }

    private static boolean roofed(Grid grid, int x, int y, int z) {
        for (int above = y + 2; above < grid.height(); above++) {
            if (grid.is(x, above, z, SOLID)) {
                return true;
            }
        }
        return false;
    }

    /** Whether there is a room to walk into; a square or a garden only has to be open to somebody. */
    private static boolean isWalkable(Grid grid, boolean[] reached, Design.Purpose purpose) {
        for (int y = 0; y <= grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (reached(grid, reached, x, y, z) && (purpose == Design.Purpose.SOCIAL
                            || roofed(grid, x, y, z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** How many blocks with {@code flag} have no cell beside them that a Neran can walk to. */
    private static int outOfReach(Grid grid, boolean[] reached, int flag) {
        int count = 0;
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (grid.is(x, y, z, flag) && !beside(grid, reached, x, y, z)) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private static boolean beside(Grid grid, boolean[] reached, int x, int y, int z) {
        for (int dy = -1; dy <= 1; dy++) {
            if (reached(grid, reached, x + 1, y + dy, z) || reached(grid, reached, x - 1, y + dy, z)
                    || reached(grid, reached, x, y + dy, z + 1) || reached(grid, reached, x, y + dy, z - 1)) {
                return true;
            }
        }
        return false;
    }

    /** How many cells indoors, away from any open side, no lamp reaches. */
    private static int dark(Grid grid, boolean[] reached) {
        int[] lamps = new int[grid.cells().length];
        int[] sky = new int[grid.cells().length];
        Arrays.fill(sky, 0);
        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < grid.width(); x++) {
                for (int y = grid.height() - 1; y >= 0 && !grid.is(x, y, z, SOLID | DOOR); y--) {
                    sky[grid.index(x, y, z)] = 15;
                }
            }
        }
        for (int i = 0; i < lamps.length; i++) {
            lamps[i] = Math.max(0, Math.min(15, grid.light()[i]));
        }
        spread(grid, lamps, OPAQUE);
        spread(grid, sky, SOLID | DOOR);
        int count = 0;
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    int index = grid.index(x, y, z);
                    if (reached(grid, reached, x, y, z) && roofed(grid, x, y, z) && lamps[index] == 0
                            && sky[index] < SKY_IS_NEAR) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private static void spread(Grid grid, int[] light, int stops) {
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (light[grid.index(x, y, z)] > 1) {
                        queue.add(new int[] {x, y, z});
                    }
                }
            }
        }
        int[][] ways = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            int next = light[grid.index(at[0], at[1], at[2])] - 1;
            for (int[] way : ways) {
                int x = at[0] + way[0];
                int y = at[1] + way[1];
                int z = at[2] + way[2];
                if (next > 0 && grid.inside(x, y, z) && !grid.is(x, y, z, stops)
                        && light[grid.index(x, y, z)] < next) {
                    light[grid.index(x, y, z)] = next;
                    queue.add(new int[] {x, y, z});
                }
            }
        }
    }
}
