package za.co.neroland.nerocolonies.colony.streets;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.Paths;

/**
 * When a path becomes a street, and where its parts go (since 2.0.0). A path cell has a level: 0 a footpath,
 * {@link #WIDE} three blocks wide, {@link #STREET} with kerbs, lamps and signs as well.
 *
 * <p>Pure: no level, no server. Unit-tested.
 */
public final class StreetRules {

    public static final int WIDE = 1;
    public static final int STREET = 2;

    /** How many times as busy as a wide path a street is. */
    static final int STREET_FACTOR = 3;

    /** Blocks between two street lamps. */
    public static final int LAMP_SPACING = 9;

    /** The eight columns around one, for the lanes of a wide path. */
    private static final int[][] RING_1 = ring(1);
    private static final int[][] RING_2 = ring(2);

    private StreetRules() {
    }

    /** The level a path cell earns with this many steps counted on it. */
    public static int earned(int steps, int busy) {
        if (busy <= 0 || steps < busy) {
            return 0;
        }
        return steps >= busy * STREET_FACTOR ? STREET : WIDE;
    }

    /** The highest level a colony builds by itself at this stage. */
    public static int allowed(ColonyStage stage) {
        if (stage.atLeast(ColonyStage.THRIVING)) {
            return STREET;
        }
        return stage.atLeast(ColonyStage.GROWING) ? WIDE : 0;
    }

    /** The lanes beside a street's middle, as offsets. */
    public static int[][] lanes() {
        return RING_1;
    }

    /** Where kerbs may go around a street's middle, as offsets. */
    public static int[][] kerbs() {
        return RING_2;
    }

    /**
     * Whether a kerb goes on a column: it is no path itself, no street's middle is so near that the column is a
     * lane, and no footpath joins the street through it.
     *
     * @param middles the packed columns of the streets' middles
     * @param paths   the packed columns that are a path, laid or waiting
     */
    public static boolean kerb(Set<Long> middles, Set<Long> paths, int x, int z) {
        if (paths.contains(Paths.pack(x, z)) || lane(middles, x, z)) {
            return false;
        }
        for (int turn = 0; turn < 4; turn++) {
            int nx = x + Turn.dx(turn);
            int nz = z + Turn.dz(turn);
            if (paths.contains(Paths.pack(nx, nz)) && !lane(middles, nx, nz)) {
                return false;
            }
        }
        return true;
    }

    /** Whether a column belongs to a street: its middle or a lane beside it. */
    public static boolean lane(Set<Long> middles, int x, int z) {
        if (middles.contains(Paths.pack(x, z))) {
            return true;
        }
        for (int[] side : RING_1) {
            if (middles.contains(Paths.pack(x + side[0], z + side[1]))) {
                return true;
            }
        }
        return false;
    }

    /** Whether a new lamp at this column is far enough from every other. */
    public static boolean lamp(List<int[]> lamps, int x, int z) {
        for (int[] lamp : lamps) {
            if (Math.max(Math.abs(lamp[0] - x), Math.abs(lamp[1] - z)) < LAMP_SPACING) {
                return false;
            }
        }
        return true;
    }

    private static int[][] ring(int radius) {
        List<int[]> out = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) == radius) {
                    out.add(new int[] {dx, dz});
                }
            }
        }
        // Straight sides first, so that a lamp stands beside the street and not on its corner.
        out.sort(java.util.Comparator.comparingInt(side -> Math.abs(side[0]) + Math.abs(side[1])));
        return out.toArray(int[][]::new);
    }
}
