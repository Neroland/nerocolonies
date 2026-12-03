package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
        }
    }

    @Test
    @DisplayName("the lit path sits east of the paved one, its lights beside it, spaced as a Lamplighter spaces them")
    void litPath() {
        assertEquals(GalleryWorks.pavedX() + GalleryWorks.PATH_WIDTH + GalleryWorks.GAP, GalleryWorks.litX());
        assertEquals(GalleryWorks.litX() + GalleryWorks.PATH_WIDTH, GalleryWorks.lampX(), "beside, never on, the path");
        assertEquals(GalleryWorks.lampX(), GalleryWorks.east());
        assertEquals(java.util.List.of(0, PathLights.SPACING), GalleryWorks.lampRows());
    }
}
