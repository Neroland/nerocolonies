package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Where the Lamplighter's lights go: how far apart, and on which side of a path. */
class PathLightsTest {

    @Test
    @DisplayName("a path cell wants a light only when none stands within the spacing")
    void spacing() {
        List<int[]> lights = new ArrayList<>();
        assertTrue(PathLights.needsLight(0, 0, lights), "no lights yet");
        lights.add(new int[] {1, 0});
        assertFalse(PathLights.needsLight(0, 0, lights));
        assertFalse(PathLights.needsLight(0, PathLights.SPACING - 1, lights));
        assertTrue(PathLights.needsLight(0, PathLights.SPACING, lights));
        assertTrue(PathLights.needsLight(PathLights.SPACING + 1, 0, lights));
    }

    @Test
    @DisplayName("along a straight path one light every eighth cell")
    void straightPath() {
        List<int[]> lights = new ArrayList<>();
        int placed = 0;
        for (int z = 0; z < 40; z++) {
            if (PathLights.needsLight(0, z, lights)) {
                lights.add(new int[] {1, z});
                placed++;
            }
        }
        assertEquals(5, placed);
        for (int i = 1; i < lights.size(); i++) {
            assertEquals(PathLights.SPACING, lights.get(i)[1] - lights.get(i - 1)[1]);
        }
    }

    @Test
    @DisplayName("a light goes across the path first, never onto a path cell")
    void sides() {
        List<int[]> northSouth = PathLights.sides(true, true, false, false);
        assertEquals(2, northSouth.size(), "the two path neighbours are left out");
        assertArrayEquals(new int[] {1, 0}, northSouth.get(0), "east of a north-south path");
        assertArrayEquals(new int[] {-1, 0}, northSouth.get(1));

        List<int[]> eastWest = PathLights.sides(false, false, true, true);
        assertArrayEquals(new int[] {0, 1}, eastWest.get(0), "south of an east-west path");
        assertEquals(2, eastWest.size());

        List<int[]> corner = PathLights.sides(true, false, true, false);
        assertEquals(2, corner.size());
        for (int[] side : corner) {
            assertFalse(side[0] == 0 && side[1] == -1, "not onto the path to the north");
            assertFalse(side[0] == 1 && side[1] == 0, "not onto the path to the east");
        }
        assertEquals(4, PathLights.sides(false, false, false, false).size(), "a lone cell may be lit on any side");
        assertTrue(PathLights.sides(true, true, true, true).isEmpty(), "inside a paved square: nowhere");
    }
}
