package za.co.neroland.nerocolonies.colony.streets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.IntBinaryOperator;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.Paths;

/** Bridges and stairways: where they go, and that everyone can walk on them. */
class CrossingsTest {

    private static final int WATER = -1;

    /** A world of ground heights; {@link #WATER} is water whose surface is level with ground of height 10. */
    private record World(IntBinaryOperator land) implements Crossings.Ground {
        @Override
        public int heightAt(int x, int z) {
            int height = this.land.applyAsInt(x, z);
            return height == WATER ? Paths.UNUSABLE : height;
        }

        @Override
        public boolean isPath(int x, int z) {
            return false;
        }

        @Override
        public int lowest(int x, int z) {
            int height = this.land.applyAsInt(x, z);
            return height == WATER ? 10 : height;
        }

        @Override
        public boolean water(int x, int z) {
            return this.land.applyAsInt(x, z) == WATER;
        }
    }

    private static List<Crossings.Cell> cross(IntBinaryOperator land, int toX) {
        return Crossings.route(new World(land), 0, 0, toX, 0, 0, -4, -4, toX + 4, 4, 24, 6000);
    }

    private static void walkable(List<Crossings.Cell> way) {
        for (int i = 1; i < way.size(); i++) {
            Crossings.Cell before = way.get(i - 1);
            Crossings.Cell cell = way.get(i);
            assertEquals(1, Math.abs(cell.x() - before.x()) + Math.abs(cell.z() - before.z()), "gap at " + i);
            int step = cell.walk() - before.walk();
            assertTrue(Math.abs(step) <= 1, "step at " + i);
            if (step == 1 && cell.bridge()) {
                assertEquals(cell.along(), cell.turn(), "no stair up at " + i);
            }
            if (step == -1 && before.bridge()) {
                assertEquals(Turn.opposite(before.along()), before.turn(), "no stair down at " + i);
            }
        }
    }

    @Test
    void flatGroundNeedsNoBridge() {
        List<Crossings.Cell> way = cross((x, z) -> 10, 20);
        assertEquals(21, way.size());
        assertFalse(way.stream().anyMatch(Crossings.Cell::bridge));
    }

    @Test
    void aStreamGetsABridge() {
        for (int wide = 1; wide <= 20; wide++) {
            int width = wide;
            List<Crossings.Cell> way = cross((x, z) -> x >= 5 && x < 5 + width ? WATER : 10, 32);
            assertFalse(way.isEmpty(), "no way over " + wide);
            walkable(way);
            way.stream().filter(Crossings.Cell::bridge)
                    .forEach(cell -> assertTrue(cell.walk() >= 11, "the boards lie in the water"));
        }
    }

    @Test
    void boatsPassUnderALongBridge() {
        List<Crossings.Cell> way = cross((x, z) -> x >= 5 && x < 17 ? WATER : 10, 24);
        assertTrue(way.stream().anyMatch(cell -> cell.bridge() && cell.walk() - 1 >= 10 + Crossings.BOAT_ROOM));
    }

    @Test
    void aLakeTooWideIsLeftAlone() {
        assertTrue(cross((x, z) -> x >= 5 && x < 40 ? WATER : 10, 50).isEmpty());
    }

    @Test
    void aCliffGetsAStairwayUpAndDown() {
        for (int high = 2; high <= 6; high++) {
            int rise = high;
            List<Crossings.Cell> up = cross((x, z) -> x >= 12 ? 10 + rise : 10, 24);
            assertFalse(up.isEmpty(), "no stairs up " + high);
            walkable(up);
            List<Crossings.Cell> down = cross((x, z) -> x >= 12 ? 10 : 10 + rise, 24);
            assertFalse(down.isEmpty(), "no stairs down " + high);
            walkable(down);
        }
    }

    @Test
    void aShortWayRoundIsTaken() {
        List<Crossings.Cell> way = cross((x, z) -> x == 5 && z < 3 ? WATER : 10, 12);
        assertFalse(way.isEmpty());
        assertFalse(way.stream().anyMatch(Crossings.Cell::bridge));
    }

    @Test
    void noSpansWhenBridgesAreOff() {
        assertTrue(Crossings.route(new World((x, z) -> x == 5 ? WATER : 10), 0, 0, 12, 0, 0, -4, -4, 16, 4, 0, 6000)
                .isEmpty());
    }

    @Test
    void aSpanNeverPeaksOverOneBlock() {
        for (int n = 1; n <= 24; n++) {
            int[] lowest = new int[n];
            java.util.Arrays.fill(lowest, 9);
            int[] walk = Crossings.profile(10, 10, lowest, n, true);
            assertNotNull(walk);
            for (int i = 0; i < n; i++) {
                int before = i == 0 ? 10 : walk[i - 1];
                int after = i == n - 1 ? 10 : walk[i + 1];
                assertFalse(walk[i] > before && walk[i] > after, n + " columns peak at " + i);
            }
        }
        assertNull(Crossings.profile(10, 14, new int[] {9, 9}, 2, false));
    }
}
