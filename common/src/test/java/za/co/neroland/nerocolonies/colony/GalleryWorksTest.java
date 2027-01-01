package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.walls.WallExhibit;

/** The gallery's work-site and path row: full reserves, in order, apart, inside the court. */
class GalleryWorksTest {

    @Test
    @DisplayName("each site exhibit takes its full level-3 reserve, with the rim for its ring")
    void reserves() {
        assertEquals(11, GalleryWorks.reserve(WorkSites.QUARRY));
        assertEquals(15, GalleryWorks.reserve(WorkSites.FIELD));
        assertEquals(13, GalleryWorks.reserve(WorkSites.PEN));
        assertEquals(15, GalleryWorks.depth(), "the field is the deepest");
        for (String kind : new String[] {WorkSites.QUARRY, WorkSites.FIELD, WorkSites.PEN}) {
            assertEquals(WorkSites.RIM, GalleryWorks.inset(kind), kind + ": the ring sits on the reserve's edge");
        }
        assertTrue(GalleryWorks.PIT_LAYERS < GalleryWorks.MOUND, "the pit never reaches the floor");
    }

    @Test
    @DisplayName("the exhibits run west to east without touching, and fit the court's half-width")
    void row() {
        assertEquals(GalleryWorks.WEST, GalleryWorks.quarryX());
        assertEquals(GalleryWorks.quarryX() + 11 + GalleryWorks.GAP, GalleryWorks.fieldX());
        assertEquals(GalleryWorks.fieldX() + 15 + GalleryWorks.GAP, GalleryWorks.penX());
        assertEquals(GalleryWorks.penX() + 13 + GalleryWorks.GAP, GalleryWorks.troddenX());
        assertEquals(GalleryWorks.troddenX() + GalleryWorks.PATH_WIDTH + GalleryWorks.GAP, GalleryWorks.pavedX());
        assertTrue(GalleryWorks.east() <= 34, "inside the court's smallest half-width");
        assertTrue(-GalleryWorks.WEST <= 34);
    }

    @Test
    @DisplayName("the row sits south of everything else and the court's south edge takes it in")
    void south() {
        for (int before : new int[] {24, 31, 40}) {
            int south = GalleryWorks.south(before);
            int north = GalleryWorks.northOfRow(south);
            assertEquals(GalleryWorks.north(before), north);
            assertTrue(north > before, "a gap after the rest of the court");
            assertTrue(north + GalleryWorks.depth() - 1 < south, "a gap before the court's edge");
            int designs = GalleryWorks.designZ(north);
            assertEquals(GalleryWorks.GAP, designs - (north + GalleryWorks.depth()), "the designs south of the sites");
            int last = GalleryWorks.lastRowZ(north);
            assertEquals(GalleryWorks.GAP, last - (designs + GalleryWorks.DESIGN_SIZE), "the mine south of the designs");
            int walls = GalleryWorks.wallZ(north);
            assertEquals(GalleryWorks.GAP, walls - (last + GalleryWorks.DESIGN_SIZE), "the walls south of the mine");
            assertEquals(south, walls + WallExhibit.DEPTH - 1 + GalleryWorks.GAP, "and inside the court");
        }
    }

    @Test
    @DisplayName("the street stands east of the two houses and inside the court, its bridge inside the street")
    void street() {
        assertEquals(GalleryWorks.designX(2) + GalleryWorks.DESIGN_SIZE + GalleryWorks.GAP, GalleryWorks.streetX());
        assertTrue(GalleryWorks.streetX() + GalleryWorks.STREET_LENGTH - 1 <= 34);
        assertTrue(GalleryWorks.STREET_BANK + GalleryWorks.STREET_WATER + 1 < GalleryWorks.STREET_LENGTH);
        assertTrue(GalleryWorks.DESIGN_SIZE >= 6, "the street is five deep, one in from the houses' edge");
    }

    @Test
    @DisplayName("the lit path sits east of the paved one, its lights beside it, spaced as a Lamplighter spaces them")
    void litPath() {
        assertEquals(GalleryWorks.pavedX() + GalleryWorks.PATH_WIDTH + GalleryWorks.GAP, GalleryWorks.litX());
        assertEquals(GalleryWorks.litX() + GalleryWorks.PATH_WIDTH, GalleryWorks.lampX(), "beside, never on, the path");
        assertEquals(GalleryWorks.lampX(), GalleryWorks.east());
        assertEquals(java.util.List.of(0, PathLights.SPACING), GalleryWorks.lampRows());
    }

    @Test
    @DisplayName("the repairs exhibit stands south of the path strips, inside the row, two walls apart")
    void repairs() {
        assertTrue(GalleryWorks.repairZ() > GalleryWorks.PATH_LENGTH, "clear of the path strips");
        assertTrue(GalleryWorks.repairZ() < GalleryWorks.depth(), "inside the row");
        assertEquals(GalleryWorks.troddenX(), GalleryWorks.wholeX());
        assertEquals(GalleryWorks.wholeX() + GalleryWorks.REPAIR_WALL + GalleryWorks.GAP, GalleryWorks.damagedX());
        assertTrue(GalleryWorks.damagedX() + GalleryWorks.REPAIR_WALL - 1 <= GalleryWorks.east(), "inside the row");
        assertTrue(GalleryWorks.wholeX() > GalleryWorks.penX() + GalleryWorks.reserve(WorkSites.PEN) - 1,
                "east of the pen");
    }

    @Test
    @DisplayName("the damaged wall misses a few cells, all inside the wall, none twice, and not all of it")
    void damagedCells() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int[] cell : GalleryWorks.damagedCells()) {
            assertTrue(cell[0] >= 0 && cell[0] < GalleryWorks.REPAIR_WALL);
            assertTrue(cell[1] >= 0 && cell[1] < GalleryWorks.REPAIR_HEIGHT);
            assertTrue(seen.add(cell[0] + "," + cell[1]), "no cell listed twice");
        }
        assertTrue(!seen.isEmpty() && seen.size() < GalleryWorks.REPAIR_WALL * GalleryWorks.REPAIR_HEIGHT);
    }

    @Test
    @DisplayName("The mine exhibit stands at the west end of the last row, inside the court")
    void mineExhibit() {
        int reach = za.co.neroland.nerocolonies.colony.mine.MineExhibit.REACH;
        assertEquals(GalleryWorks.WEST, GalleryWorks.mineX() - reach);
        assertTrue(GalleryWorks.mineX() + za.co.neroland.nerocolonies.colony.mine.MineExhibit.TUNNEL <= GalleryWorks.east());
        assertTrue(2 * reach + 1 <= GalleryWorks.DESIGN_SIZE);
    }

    @Test
    @DisplayName("The School exhibit stands in the last row east of the mine's tunnel, inside the court")
    void schoolExhibit() {
        int width = za.co.neroland.nerocolonies.colony.school.SchoolExhibit.WIDTH;
        assertTrue(GalleryWorks.schoolX() > GalleryWorks.mineX()
                + za.co.neroland.nerocolonies.colony.mine.MineExhibit.TUNNEL);
        assertTrue(GalleryWorks.schoolX() + width <= GalleryWorks.east());
        assertTrue(za.co.neroland.nerocolonies.colony.school.SchoolExhibit.DEPTH <= GalleryWorks.DESIGN_SIZE);
    }

    @Test
    @DisplayName("The Inn exhibit stands in the last row east of the School, inside the court")
    void innExhibit() {
        assertTrue(GalleryWorks.innX() > GalleryWorks.schoolX()
                + za.co.neroland.nerocolonies.colony.school.SchoolExhibit.WIDTH);
        assertTrue(GalleryWorks.innX() + za.co.neroland.nerocolonies.colony.visitors.InnExhibit.WIDTH
                <= GalleryWorks.east() + 1);
        assertTrue(za.co.neroland.nerocolonies.colony.visitors.InnExhibit.DEPTH <= GalleryWorks.DESIGN_SIZE);
    }

    @Test
    @DisplayName("Three walls stand side by side in a row of their own, inside the court")
    void walls() {
        assertTrue(GalleryWorks.wallX(2) + WallExhibit.LENGTH - 1 <= 34);
        assertEquals(GalleryWorks.GAP, GalleryWorks.wallX(1) - GalleryWorks.wallX(0) - WallExhibit.LENGTH);
    }
}
