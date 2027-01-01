package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SiteHeightsTest {

    @Test
    void theSettingHoldsExceptUnderACeiling() {
        assertEquals(32, SiteHeights.limit(32, false));
        assertEquals(4, SiteHeights.limit(32, true));
        assertEquals(4, SiteHeights.limit(4, true));
    }

    @Test
    void theSecondSweepSeesEveryCellOnceMore() {
        java.util.List<Integer> seen = new java.util.ArrayList<>();
        for (int step = 1; step < SiteHeights.sweep(9); step++) {
            int cell = SiteHeights.cellAt(step, 9);
            if (cell >= 0) {
                seen.add(cell);
            }
        }
        assertEquals(java.util.List.of(1, 2, 3, 4, 5, 6, 7, 8, 1, 2, 3, 4, 5, 6, 7, 8), seen);
    }

    @Test
    void onlyASiteWellAboveOrBelowNeedsAWay() {
        assertFalse(SiteHeights.needsWay(68, 64));
        assertFalse(SiteHeights.needsWay(60, 64));
        assertTrue(SiteHeights.needsWay(69, 64));
        assertTrue(SiteHeights.needsWay(59, 64));
    }

    @Test
    void aWayOverTheRoofOfABeaconDoesNotReachIt() {
        assertTrue(SiteHeights.endsAtBeacon(64, 64));
        assertTrue(SiteHeights.endsAtBeacon(61, 64));
        assertFalse(SiteHeights.endsAtBeacon(84, 64));
        assertFalse(SiteHeights.endsAtBeacon(Paths.UNUSABLE, 64));
    }
}
