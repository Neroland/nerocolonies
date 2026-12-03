package za.co.neroland.nerocolonies.colony;

/**
 * Where the gallery's <b>work-site and path exhibits</b> go: one row along the south of the court, west
 * to east, a level-3 quarry, a level-3 field, a level-3 animal pen, then a strip of trodden path and a
 * strip of paved path. Each site exhibit takes its full reserve (the level-3 area plus the fence rim),
 * north edges lined up on the row's front.
 *
 * <p>Pure geometry: no world, no server. Coordinates are offsets from the gallery centre, X east and Z
 * south, like {@link GalleryLayout}. Unit-tested.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped.
 */
final class GalleryWorks {

    /** Space between two exhibits, and between the row and whatever is north or south of it. */
    static final int GAP = 3;

    /** The row's west edge, lined up with the court's first stall column. */
    static final int WEST = -32;

    /** A path strip's width and length. */
    static final int PATH_WIDTH = 3;
    static final int PATH_LENGTH = 11;

    /** Layers of stone the quarry exhibit is cut into (it stands on the floor; the ground is never dug). */
    static final int MOUND = 4;

    /** How many layers of the quarry exhibit's pit are dug. */
    static final int PIT_LAYERS = 3;

    private GalleryWorks() {
    }

    /** Side of an exhibit's full reserve. */
    static int reserve(String kind) {
        return WorkSites.fullReserveSide(kind);
    }

    /** The row's depth: the deepest reserve in it. */
    static int depth() {
        return Math.max(Math.max(reserve(WorkSites.QUARRY), reserve(WorkSites.FIELD)),
                Math.max(reserve(WorkSites.PEN), PATH_LENGTH));
    }

    /** The row's north edge, given how far south the rest of the court reaches. */
    static int north(int courtSouth) {
        return courtSouth + GAP;
    }

    /** How far south the court reaches once the row is in. */
    static int south(int courtSouth) {
        return north(courtSouth) + depth() - 1 + GAP;
    }

    /** The row's north edge, given how far south the court reaches with the row in ({@link #south}). */
    static int northOfRow(int southWithRow) {
        return southWithRow - GAP - depth() + 1;
    }

    /** West edge of the quarry's reserve. */
    static int quarryX() {
        return WEST;
    }

    /** West edge of the field's reserve. */
    static int fieldX() {
        return quarryX() + reserve(WorkSites.QUARRY) + GAP;
    }

    /** West edge of the pen's reserve. */
    static int penX() {
        return fieldX() + reserve(WorkSites.FIELD) + GAP;
    }

    /** West edge of the trodden path strip. */
    static int troddenX() {
        return penX() + reserve(WorkSites.PEN) + GAP;
    }

    /** West edge of the paved path strip. */
    static int pavedX() {
        return troddenX() + PATH_WIDTH + GAP;
    }

    /** The row's east edge. */
    static int east() {
        return pavedX() + PATH_WIDTH - 1;
    }

    /** Offset of a level-3 active area inside its exhibit reserve (the fence rim). */
    static int inset(String kind) {
        return WorkSites.offset(reserve(kind), WorkSites.side(kind, WorkSites.MAX_LEVEL));
    }
}
