package za.co.neroland.nerocolonies.colony.walls;

/** What a block of a wall is (since 2.0.0). Saved by number: append only. */
public enum WallPart {
    /** The wall itself. */
    BODY,
    /** A full block on top of the wall. */
    MERLON,
    /** The low stretch between two merlons, to look over. */
    CRENEL,
    /** What Guards walk on. */
    WALK,
    /** A post that holds the wall walk up. */
    POST,
    /** A stair up to the wall walk. */
    STEP,
    /** What a stair stands on. */
    FILL,
    /** A corner post of a tower, or the pillar beside a gate. */
    LEG,
    ROOF,
    LADDER,
    /** A lantern hanging under a roof or a wall walk. */
    LAMP,
    GATE;

    private static final WallPart[] ALL = values();

    static WallPart byNumber(int number) {
        return ALL[Math.floorMod(number, ALL.length)];
    }

    /** Whether nobody gets through a column where this stands at the height of a Neran. */
    boolean blocks() {
        return switch (this) {
            case BODY, POST, STEP, FILL, LEG -> true;
            default -> false;
        };
    }

    /** Whether it needs another block of the wall to hang on, so that it comes last and goes first. */
    boolean hangs() {
        return this == LAMP || this == LADDER;
    }
}
