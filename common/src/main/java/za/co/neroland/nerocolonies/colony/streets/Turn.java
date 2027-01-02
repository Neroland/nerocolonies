package za.co.neroland.nerocolonies.colony.streets;

/** The four ways on the grid as plain numbers, in vanilla's own order: south, west, north, east. */
public final class Turn {

    public static final int FLAT = -1;
    public static final int SOUTH = 0;
    public static final int WEST = 1;
    public static final int NORTH = 2;
    public static final int EAST = 3;

    private static final int[] DX = {0, -1, 0, 1};
    private static final int[] DZ = {1, 0, -1, 0};

    private Turn() {
    }

    public static int dx(int turn) {
        return DX[turn & 3];
    }

    public static int dz(int turn) {
        return DZ[turn & 3];
    }

    public static int opposite(int turn) {
        return (turn + 2) & 3;
    }

    /** The way from one column to the next one beside it. */
    public static int between(int fromX, int fromZ, int toX, int toZ) {
        int dx = toX - fromX;
        int dz = toZ - fromZ;
        if (Math.abs(dx) > Math.abs(dz)) {
            return dx > 0 ? EAST : WEST;
        }
        return dz > 0 ? SOUTH : NORTH;
    }
}
