package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.List;

/**
 * The pure rules of the Lamplighter's lights along the colony's paths (see {@link PathLighting} for the
 * world side): how far apart the lights stand, and which side of a path cell a light goes on.
 *
 * <p>A path cell wants a light when no light of the colony stands within {@value #SPACING} - 1 blocks of it
 * (Chebyshev distance, across the ground), so along a straight path there is a light about every
 * {@value #SPACING}th cell. The light goes <b>beside</b> the path, never on it: across the path's direction
 * first (east or west of a path running north to south), then along it, never on a side that is itself
 * a path.
 *
 * <p>Pure: no level, no server. Unit-tested.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Ground positions in the colony's claim.
 */
public final class PathLights {

    /** The spacing of the lights along a path, in blocks. */
    public static final int SPACING = 8;

    /** North, south, east, west, as {@code {dx, dz}}. */
    private static final int[] NORTH = {0, -1};
    private static final int[] SOUTH = {0, 1};
    private static final int[] EAST = {1, 0};
    private static final int[] WEST = {-1, 0};

    private PathLights() {
    }

    /** Whether the path cell at {@code (x, z)} wants a light: none of {@code lights} lies within the spacing. */
    public static boolean needsLight(int x, int z, List<int[]> lights) {
        for (int[] light : lights) {
            if (Math.max(Math.abs(light[0] - x), Math.abs(light[1] - z)) < SPACING) {
                return false;
            }
        }
        return true;
    }

    /**
     * The sides of a path cell a light may go on, best first, as {@code {dx, dz}} offsets: across the path
     * first, then along it; a side that is a path itself is left out.
     *
     * @param pathNorth whether the cell to the north is a path (and so on)
     */
    public static List<int[]> sides(boolean pathNorth, boolean pathSouth, boolean pathEast, boolean pathWest) {
        boolean northSouth = pathNorth || pathSouth;
        boolean eastWest = pathEast || pathWest;
        List<int[]> order = new ArrayList<>(4);
        if (northSouth && !eastWest) {
            order.add(EAST);
            order.add(WEST);
            order.add(NORTH);
            order.add(SOUTH);
        } else if (eastWest && !northSouth) {
            order.add(SOUTH);
            order.add(NORTH);
            order.add(EAST);
            order.add(WEST);
        } else {
            order.add(EAST);
            order.add(SOUTH);
            order.add(WEST);
            order.add(NORTH);
        }
        List<int[]> out = new ArrayList<>(4);
        for (int[] side : order) {
            boolean path = side == NORTH ? pathNorth : side == SOUTH ? pathSouth : side == EAST ? pathEast : pathWest;
            if (!path) {
                out.add(side);
            }
        }
        return out;
    }
}
