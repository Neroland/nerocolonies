package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The gallery court's trade stalls: one row per six trades, and room for them inside the gallery's limit. */
class GalleryCourtTest {

    @Test
    @DisplayName("the Engineer's stall (0.21.0) is a nineteenth trade, which opens a fourth row of stalls")
    void nineteenTrades() {
        GalleryLayout.Court eighteen = GalleryCourt.extent(18, null, null);
        GalleryLayout.Court nineteen = GalleryCourt.extent(19, null, null);
        assertEquals(eighteen.north() + 11, nineteen.north(), "one more row, one stall pitch deeper");
        assertEquals(eighteen.south(), nineteen.south(), "the south side is unchanged");
        assertEquals(eighteen.halfWidth(), nineteen.halfWidth(), "rows of six: no wider");
    }

    @Test
    @DisplayName("even the most trades a court shows stay well inside the gallery's limit")
    void bounded() {
        GalleryLayout.Court most = GalleryCourt.extent(GalleryCourt.MAX_TRADES, null, null);
        assertEquals(most.north(), GalleryCourt.extent(GalleryCourt.MAX_TRADES + 50, null, null).north());
        assertTrue(most.north() + most.south() < GalleryLayout.MAX_SIDE / 2, "the court is a fraction of the site");
        assertTrue(2 * most.halfWidth() < GalleryLayout.MAX_SIDE);
    }
}
