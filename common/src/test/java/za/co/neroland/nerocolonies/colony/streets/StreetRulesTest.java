package za.co.neroland.nerocolonies.colony.streets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.Paths;

/** When a path becomes a street, and where the kerbs and lamps go. */
class StreetRulesTest {

    @Test
    void busyPathsGrow() {
        assertEquals(0, StreetRules.earned(23, 24));
        assertEquals(StreetRules.WIDE, StreetRules.earned(24, 24));
        assertEquals(StreetRules.STREET, StreetRules.earned(72, 24));
        assertEquals(0, StreetRules.earned(1000, 0));
    }

    @Test
    void theStageLimitsWhatIsBuilt() {
        assertEquals(0, StreetRules.allowed(ColonyStage.SETTLED));
        assertEquals(StreetRules.WIDE, StreetRules.allowed(ColonyStage.GROWING));
        assertEquals(StreetRules.STREET, StreetRules.allowed(ColonyStage.METROPOLIS));
    }

    @Test
    void kerbsLeaveRoomForASidePath() {
        Set<Long> middles = new HashSet<>();
        Set<Long> paths = new HashSet<>();
        for (int x = 0; x <= 10; x++) {
            middles.add(Paths.pack(x, 0));
            for (int z = -1; z <= 1; z++) {
                paths.add(Paths.pack(x, z));
            }
        }
        for (int z = 2; z <= 8; z++) {
            paths.add(Paths.pack(5, z)); // a footpath that joins the street
        }
        assertTrue(StreetRules.kerb(middles, paths, 2, 2));
        assertTrue(StreetRules.kerb(middles, paths, 2, -2));
        assertFalse(StreetRules.kerb(middles, paths, 5, 2));
        assertFalse(StreetRules.kerb(middles, paths, 4, 2));
        assertFalse(StreetRules.kerb(middles, paths, 2, 1));
        assertEquals(8, StreetRules.lanes().length);
        assertEquals(16, StreetRules.kerbs().length);
    }

    @Test
    void lampsKeepTheirDistance() {
        List<int[]> lamps = List.of(new int[] {0, 0});
        assertFalse(StreetRules.lamp(lamps, 8, 0));
        assertTrue(StreetRules.lamp(lamps, 9, 0));
    }
}
