package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.List;

/** Which columns of a claim's edge a player near it is shown. Pure. Since 2.0.0. */
public final class BorderLayout {

    /** Only the stretch of the edge this close to the player is drawn. */
    public static final int VIEW = 40;

    /** Every how many blocks a mark stands; the corners always have one. */
    public static final int STEP = 2;

    /** One column of the edge; {@code corner} ones are drawn higher. */
    public record Column(int x, int z, boolean corner) {
    }

    private BorderLayout() {
    }

    /** The columns of the square claim around the beacon that lie within {@link #VIEW} of the player. */
    public static List<Column> near(int beaconX, int beaconZ, int radius, int playerX, int playerZ) {
        List<Column> out = new ArrayList<>();
        for (int offset = -radius; offset <= radius; offset++) {
            boolean corner = Math.abs(offset) == radius;
            if (!corner && Math.floorMod(offset, STEP) != 0) {
                continue;
            }
            add(out, beaconX + offset, beaconZ - radius, corner, playerX, playerZ);
            add(out, beaconX + offset, beaconZ + radius, corner, playerX, playerZ);
            if (!corner) {
                add(out, beaconX - radius, beaconZ + offset, false, playerX, playerZ);
                add(out, beaconX + radius, beaconZ + offset, false, playerX, playerZ);
            }
        }
        return out;
    }

    private static void add(List<Column> out, int x, int z, boolean corner, int playerX, int playerZ) {
        if (Math.abs(x - playerX) <= VIEW && Math.abs(z - playerZ) <= VIEW) {
            out.add(new Column(x, z, corner));
        }
    }
}
