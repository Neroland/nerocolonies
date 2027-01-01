package za.co.neroland.nerocolonies.colony;

import za.co.neroland.nerocolonies.colony.designs.ExampleHouse;
import za.co.neroland.nerocolonies.colony.mine.MineExhibit;
import za.co.neroland.nerocolonies.colony.walls.WallExhibit;

/**
 * Where the gallery's <b>work-site and path exhibits</b> go: one row along the south of the court, west
 * to east, a level-3 quarry, a level-3 field, a level-3 animal pen, then a strip of trodden path, a
 * strip of paved path and a lit path (a Lamplighter's lights on its east side, every
 * {@value PathLights#SPACING} cells, as {@link PathLights} spaces them), and south of the path strips the
 * repairs exhibit: a whole wall beside the same wall with cells missing (since 1.0.0). Each site exhibit takes its full reserve (the level-3 area plus the fence rim),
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
        return north(courtSouth) + depth() - 1 + 2 * (GAP + DESIGN_SIZE) + GAP + WallExhibit.DEPTH + GAP;
    }

    /** The row's north edge, given how far south the court reaches with the row in ({@link #south}). */
    static int northOfRow(int southWithRow) {
        return southWithRow - 2 * (DESIGN_SIZE + GAP) - GAP - WallExhibit.DEPTH - GAP - depth() + 1;
    }

    /** The exhibit of a player's own design (2.0.0): how wide and deep each of its two houses is. */
    static final int DESIGN_SIZE = ExampleHouse.SIZE;

    /** The north edge of that exhibit's row, south of the work sites, given the north edge of theirs. */
    static int designZ(int northOfRow) {
        return northOfRow + depth() + GAP;
    }

    /** West edge of the design exhibit's house of a level, 1 or 2. */
    static int designX(int level) {
        return WEST + (level - 1) * (DESIGN_SIZE + GAP);
    }

    /** The street, bridge and tram exhibit (2.0.0), east of the two houses and as deep as they are. */
    static final int STREET_LENGTH = 44;

    /** How wide the exhibit's water is, and how far its west bank is from the street's west end. */
    static final int STREET_WATER = 6;
    static final int STREET_BANK = 31;

    /** West end of that street. */
    static int streetX() {
        return WEST + 2 * (DESIGN_SIZE + GAP);
    }

    /** The Deep Mine exhibit (2.0.0): the middle of its headframe, at the west end of the last row; its tunnel goes east. */
    static int mineX() {
        return WEST + MineExhibit.REACH;
    }

    /** West edge of the School exhibit (2.0.0), in the last row east of the mine's tunnel. */
    static int schoolX() {
        return mineX() + MineExhibit.TUNNEL + GAP;
    }

    /** West edge of the Inn exhibit (2.0.0), in the last row east of the School. */
    static int innX() {
        return schoolX() + za.co.neroland.nerocolonies.colony.school.SchoolExhibit.WIDTH + GAP;
    }

    /** North edge of the mine's row, south of the designs and as deep as theirs. */
    static int lastRowZ(int northOfRow) {
        return designZ(northOfRow) + DESIGN_SIZE + GAP;
    }

    /** North edge of the walls' own row (2.0.0), south of the mine's. */
    static int wallZ(int northOfRow) {
        return lastRowZ(northOfRow) + DESIGN_SIZE + GAP;
    }

    /** West end of the wall of a grade, 0 to 2. */
    static int wallX(int grade) {
        return WEST + grade * (WallExhibit.LENGTH + GAP);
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

    /** West edge of the lit path strip. */
    static int litX() {
        return pavedX() + PATH_WIDTH + GAP;
    }

    /** The column the lit path's lights stand in: just east of the strip, never on it. */
    static int lampX() {
        return litX() + PATH_WIDTH;
    }

    /** The rows (offsets from the row's north edge) of the lit path that carry a light. */
    static java.util.List<Integer> lampRows() {
        java.util.List<Integer> rows = new java.util.ArrayList<>();
        java.util.List<int[]> lights = new java.util.ArrayList<>();
        for (int oz = 0; oz < PATH_LENGTH; oz++) {
            if (PathLights.needsLight(lampX() - 1, oz, lights)) {
                rows.add(oz);
                lights.add(new int[] {lampX(), oz});
            }
        }
        return rows;
    }

    /** The repairs exhibit (1.0.0): each wall's width along X, and its height. */
    static final int REPAIR_WALL = 5;
    static final int REPAIR_HEIGHT = 3;

    /** The row (offset from the row's north edge) both repair walls stand in: south of the path strips. */
    static int repairZ() {
        return PATH_LENGTH + 2;
    }

    /** West edge of the whole wall (as built). */
    static int wholeX() {
        return troddenX();
    }

    /** West edge of the damaged wall (the same wall with cells missing, as the survey would queue them). */
    static int damagedX() {
        return wholeX() + REPAIR_WALL + GAP;
    }

    /** The cells (offset along the wall, height) missing from the damaged wall. */
    static java.util.List<int[]> damagedCells() {
        return java.util.List.of(new int[] {1, 1}, new int[] {2, 1}, new int[] {2, 2}, new int[] {3, 2});
    }

    /** The row's east edge. */
    static int east() {
        return lampX();
    }

    /** Offset of a level-3 active area inside its exhibit reserve (the fence rim). */
    static int inset(String kind) {
        return WorkSites.offset(reserve(kind), WorkSites.side(kind, WorkSites.MAX_LEVEL));
    }
}
