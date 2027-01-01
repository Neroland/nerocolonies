package za.co.neroland.nerocolonies.colony.designs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** What makes a drawing a building, on a drawing of letters. The front is the last row of every layer. */
class DesignRulesTest {

    private static final String[] FLOOR = {"#####", "#####", "#####", "#####", "#####"};
    private static final String[] WALLS = {"#####", "#B L#", "#   #", "#  S#", "##D##"};
    private static final String[] ABOVE = {"#####", "#   #", "#   #", "#   #", "##D##"};

    private static DesignRules.Grid grid(String[]... layers) {
        int depth = layers[0].length;
        int width = layers[0][0].length();
        int[] cells = new int[layers.length * depth * width];
        int[] light = new int[cells.length];
        for (int y = 0; y < layers.length; y++) {
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    int index = (y * depth + z) * width + x;
                    char what = layers[y][z].charAt(x);
                    int solid = DesignRules.BUILT | DesignRules.SOLID | DesignRules.STAND;
                    cells[index] = switch (what) {
                        case '#' -> solid | DesignRules.OPAQUE;
                        case 'D' -> DesignRules.BUILT | DesignRules.DOOR;
                        case 'B' -> solid | DesignRules.BED;
                        case 'S' -> solid | DesignRules.STATION | DesignRules.OPAQUE;
                        case 'F' -> solid | DesignRules.FALLS | DesignRules.OPAQUE;
                        case 'L' -> DesignRules.BUILT;
                        default -> 0;
                    };
                    light[index] = what == 'L' ? 14 : 0;
                }
            }
        }
        return new DesignRules.Grid(width, layers.length, depth, cells, light);
    }

    private static Map<DesignProblem, Integer> home(String[]... layers) {
        return DesignRules.check(grid(layers), Design.Purpose.HOME, false);
    }

    private static String[] with(String[] layer, int row, String text) {
        String[] out = layer.clone();
        out[row] = text;
        return out;
    }

    @Test
    void aSmallHouseIsFine() {
        assertEquals(Map.of(), home(FLOOR, WALLS, ABOVE, FLOOR));
        assertEquals(Map.of(), DesignRules.check(grid(FLOOR, WALLS, ABOVE, FLOOR), Design.Purpose.WORK, true));
    }

    @Test
    void aHomeNeedsADoorAndABed() {
        String[] noDoor = with(WALLS, 4, "## ##");
        String[] noDoorAbove = with(ABOVE, 4, "## ##");
        assertEquals(Map.of(DesignProblem.NO_DOOR, 0), home(FLOOR, noDoor, noDoorAbove, FLOOR));
        assertEquals(Map.of(DesignProblem.NO_BED, 0), home(FLOOR, with(WALLS, 1, "#  L#"), ABOVE, FLOOR));
    }

    @Test
    void aWorkplaceNeedsItsStation() {
        assertEquals(Map.of(DesignProblem.NO_STATION, 0), DesignRules.check(
                grid(FLOOR, with(WALLS, 3, "#   #"), ABOVE, FLOOR), Design.Purpose.WORK, true));
    }

    @Test
    void wallsWithoutAWayInAreNoBuilding() {
        assertTrue(home(FLOOR, with(WALLS, 4, "#####"), with(ABOVE, 4, "#####"), FLOOR)
                .containsKey(DesignProblem.NO_WAY_IN));
        // A door whose upper half is walled up, or one on the back, is no way in either.
        assertTrue(home(FLOOR, WALLS, with(ABOVE, 4, "#####"), FLOOR).containsKey(DesignProblem.NO_WAY_IN));
        assertTrue(home(FLOOR, with(with(WALLS, 4, "#####"), 0, "##D##"),
                with(with(ABOVE, 4, "#####"), 0, "##D##"), FLOOR).containsKey(DesignProblem.NO_WAY_IN));
    }

    @Test
    void aHoleInsteadOfAFloorIsSeen() {
        String[] none = {"#####", "     ", "     ", "     ", "#####"};
        assertTrue(home(none, WALLS, ABOVE, FLOOR).containsKey(DesignProblem.NO_FLOOR));
    }

    @Test
    void darkRoomsAreSeen() {
        Map<DesignProblem, Integer> dark = home(FLOOR, with(WALLS, 1, "#B  #"), ABOVE, FLOOR);
        assertEquals(java.util.Set.of(DesignProblem.TOO_DARK), dark.keySet());
        assertTrue(dark.get(DesignProblem.TOO_DARK) > 0);
    }

    @Test
    void aBedBehindAWallIsSeen() {
        String[] split = {"#####", "#B#L#", "##  #", "#  S#", "##D##"};
        String[] above = {"#####", "###  ".replace("  ", " #"), "##  #", "#   #", "##D##"};
        assertEquals(1, home(FLOOR, split, above, FLOOR).get(DesignProblem.BED_OUT_OF_REACH));
    }

    @Test
    void sandOverNothingIsSeen() {
        assertEquals(1, home(FLOOR, WALLS, with(ABOVE, 2, "# F #"), FLOOR).get(DesignProblem.FALLING));
        assertFalse(home(with(FLOOR, 0, "FFFFF"), WALLS, ABOVE, FLOOR).containsKey(DesignProblem.FALLING));
    }

    @Test
    void aHutNobodyFitsIntoIsTooSmall() {
        assertEquals(Map.of(DesignProblem.TOO_SMALL, DesignRules.SMALLEST), home(FLOOR, WALLS));
    }

    @Test
    void aSquareNeedsNoRoof() {
        String[] open = {"     ", "  L  ", "     ", "     ", "     "};
        String[] air = {"     ", "     ", "     ", "     ", "     "};
        assertEquals(Map.of(), DesignRules.check(grid(FLOOR, open, air), Design.Purpose.SOCIAL, false));
        assertTrue(DesignRules.check(grid(FLOOR, open, air), Design.Purpose.WORK, false)
                .containsKey(DesignProblem.NO_WAY_IN));
    }
}
