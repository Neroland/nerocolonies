package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The pure geometry of work sites: sizes, reserves, centring, the fence ring, its corners and its way in. */
class WorkSitesTest {

    @Test
    @DisplayName("quarries are 5, 7, 9 square and fields 9, 11, 13; levels outside 1-3 clamp")
    void sizes() {
        assertEquals(5, WorkSites.side(WorkSites.QUARRY, 1));
        assertEquals(7, WorkSites.side(WorkSites.QUARRY, 2));
        assertEquals(9, WorkSites.side(WorkSites.QUARRY, 3));
        assertEquals(9, WorkSites.side(WorkSites.FIELD, 1));
        assertEquals(11, WorkSites.side(WorkSites.FIELD, 2));
        assertEquals(13, WorkSites.side(WorkSites.FIELD, 3));
        assertEquals(5, WorkSites.side(WorkSites.QUARRY, 0));
        assertEquals(9, WorkSites.side(WorkSites.QUARRY, 7));
        assertEquals(16, WorkSites.QUARRY_DEPTH);
    }

    @Test
    @DisplayName("a full reserve is the level-3 size plus the rim; a small one the level-1 size plus the rim")
    void reserves() {
        assertEquals(11, WorkSites.fullReserveSide(WorkSites.QUARRY));
        assertEquals(15, WorkSites.fullReserveSide(WorkSites.FIELD));
        assertEquals(7, WorkSites.smallReserveSide(WorkSites.QUARRY));
        assertEquals(11, WorkSites.smallReserveSide(WorkSites.FIELD));
        assertEquals(3, WorkSites.maxLevelFor(WorkSites.QUARRY, 11));
        assertEquals(1, WorkSites.maxLevelFor(WorkSites.QUARRY, 7));
        assertEquals(2, WorkSites.maxLevelFor(WorkSites.QUARRY, 9));
        assertEquals(3, WorkSites.maxLevelFor(WorkSites.FIELD, 15));
        assertEquals(1, WorkSites.maxLevelFor(WorkSites.FIELD, 11));
        assertEquals(1, WorkSites.maxLevelFor(WorkSites.FIELD, 3), "never below level 1");
    }

    @Test
    @DisplayName("every level's area is centred in the reserve with room for the rim around it")
    void centring() {
        for (String kind : List.of(WorkSites.QUARRY, WorkSites.FIELD)) {
            int reserve = WorkSites.fullReserveSide(kind);
            for (int level = 1; level <= WorkSites.MAX_LEVEL; level++) {
                int side = WorkSites.side(kind, level);
                int offset = WorkSites.offset(reserve, side);
                assertEquals(reserve - side - offset, offset, kind + " level " + level + " is centred");
                assertTrue(offset >= WorkSites.RIM, "the ring fits inside the reserve");
            }
            assertEquals(3, WorkSites.offset(reserve, WorkSites.side(kind, 1)));
            assertEquals(1, WorkSites.offset(reserve, WorkSites.side(kind, 3)));
            assertEquals(1, WorkSites.offset(WorkSites.smallReserveSide(kind), WorkSites.side(kind, 1)));
        }
    }

    @Test
    @DisplayName("the ring circles the area once, each cell beside the last, just outside the area")
    void ring() {
        for (int side : new int[] {5, 7, 9, 13}) {
            List<int[]> ring = WorkSites.ring(side);
            assertEquals(4 * (side + 1), ring.size());
            Set<Long> seen = new HashSet<>();
            for (int i = 0; i < ring.size(); i++) {
                int[] cell = ring.get(i);
                int[] next = ring.get((i + 1) % ring.size());
                assertEquals(1, Math.abs(cell[0] - next[0]) + Math.abs(cell[1] - next[1]), "ring is continuous");
                assertTrue(seen.add(((long) cell[0] << 32) ^ (cell[1] & 0xffffffffL)), "no cell twice");
                boolean inside = cell[0] >= 0 && cell[0] < side && cell[1] >= 0 && cell[1] < side;
                assertFalse(inside, "the ring is outside the area");
                assertEquals(1, Math.max(Math.max(-cell[0], cell[0] - side + 1), Math.max(-cell[1], cell[1] - side + 1)),
                        "the ring is one block out");
            }
            assertArrayEquals(new int[] {-1, -1}, ring.get(0));
        }
    }

    @Test
    @DisplayName("the corners are the ring's four corners")
    void corners() {
        int side = 9;
        List<int[]> corners = WorkSites.corners(side);
        assertEquals(4, corners.size());
        List<int[]> ring = WorkSites.ring(side);
        for (int[] corner : corners) {
            assertTrue(Math.abs(corner[0] - (side - 1) / 2.0) == (side + 1) / 2.0
                    && Math.abs(corner[1] - (side - 1) / 2.0) == (side + 1) / 2.0, "a corner");
            assertTrue(ring.stream().anyMatch(c -> c[0] == corner[0] && c[1] == corner[1]), "on the ring");
        }
    }

    @Test
    @DisplayName("a field's way in is the middle of the side facing the building")
    void fieldGate() {
        int side = 9;
        assertArrayEquals(new int[] {9, 4}, WorkSites.fieldGate(side, 30, 5), "building to the east");
        assertArrayEquals(new int[] {-1, 4}, WorkSites.fieldGate(side, -30, 2), "building to the west");
        assertArrayEquals(new int[] {4, 9}, WorkSites.fieldGate(side, 6, 40), "building to the south");
        assertArrayEquals(new int[] {4, -1}, WorkSites.fieldGate(side, 3, -40), "building to the north");
        assertArrayEquals(new int[] {13, 6}, WorkSites.fieldGate(13, 50, 6));
        int[] gate = WorkSites.fieldGate(side, 30, 5);
        assertTrue(WorkSites.ring(side).stream().anyMatch(c -> c[0] == gate[0] && c[1] == gate[1]), "on the ring");
    }

    @Test
    @DisplayName("a quarry's way in sits beside the top of the stair, on the side nearer the building")
    void quarryGate() {
        assertArrayEquals(new int[] {-1, 0}, WorkSites.quarryGate(-20, 2), "building to the west");
        assertArrayEquals(new int[] {0, -1}, WorkSites.quarryGate(2, -20), "building to the north");
        assertArrayEquals(new int[] {-1, 0}, WorkSites.quarryGate(-20, -20), "a tie goes west");
        for (int side : new int[] {5, 7, 9}) {
            int[] gate = WorkSites.gate(WorkSites.QUARRY, side, 30, 30);
            assertTrue(WorkSites.ring(side).stream().anyMatch(c -> c[0] == gate[0] && c[1] == gate[1]));
            // Beside the stair's top step (0, 0), the one rim cell only one block deep.
            assertEquals(1, Math.abs(gate[0]) + Math.abs(gate[1]));
        }
    }

    @Test
    @DisplayName("a site follows its building up, never down, and never past its reserve")
    void nextLevel() {
        assertEquals(2, WorkSites.nextLevel(1, 2, 3));
        assertEquals(3, WorkSites.nextLevel(1, 3, 3));
        assertEquals(2, WorkSites.nextLevel(2, 1, 3), "never shrinks");
        assertEquals(1, WorkSites.nextLevel(1, 3, 1), "a small reserve never grows");
        assertEquals(3, WorkSites.nextLevel(1, 9, 3), "clamped");
    }

    @Test
    @DisplayName("pens are 7, 9, 11 square on a 13 reserve (9 small), and hold 6, 10, 14 of a kind")
    void pens() {
        assertTrue(WorkSites.known(WorkSites.PEN));
        assertEquals(7, WorkSites.side(WorkSites.PEN, 1));
        assertEquals(9, WorkSites.side(WorkSites.PEN, 2));
        assertEquals(11, WorkSites.side(WorkSites.PEN, 3));
        assertEquals(13, WorkSites.fullReserveSide(WorkSites.PEN));
        assertEquals(9, WorkSites.smallReserveSide(WorkSites.PEN));
        assertEquals(3, WorkSites.maxLevelFor(WorkSites.PEN, 13));
        assertEquals(1, WorkSites.maxLevelFor(WorkSites.PEN, 9));
        assertEquals(6, WorkSites.penCap(1));
        assertEquals(10, WorkSites.penCap(2));
        assertEquals(14, WorkSites.penCap(3));
        assertEquals(6, WorkSites.penCap(0), "levels clamp");
        assertEquals(14, WorkSites.penCap(9), "levels clamp");
        int reserve = WorkSites.fullReserveSide(WorkSites.PEN);
        for (int level = 1; level <= WorkSites.MAX_LEVEL; level++) {
            int side = WorkSites.side(WorkSites.PEN, level);
            int offset = WorkSites.offset(reserve, side);
            assertEquals(reserve - side - offset, offset, "level " + level + " is centred");
        }
    }

    @Test
    @DisplayName("only a pen is gated; its gate is the middle of the side facing the building, and lies on the ring")
    void penGate() {
        assertTrue(WorkSites.gated(WorkSites.PEN));
        assertFalse(WorkSites.gated(WorkSites.QUARRY));
        assertFalse(WorkSites.gated(WorkSites.FIELD));
        int side = 11;
        int[] south = WorkSites.gate(WorkSites.PEN, side, 5, 40);
        assertArrayEquals(new int[] {5, 11}, south);
        assertTrue(WorkSites.gateFacesNorthSouth(side, south));
        int[] west = WorkSites.gate(WorkSites.PEN, side, -30, 6);
        assertArrayEquals(new int[] {-1, 5}, west);
        assertFalse(WorkSites.gateFacesNorthSouth(side, west));
        Set<String> ring = new HashSet<>();
        for (int[] cell : WorkSites.ring(side)) {
            ring.add(cell[0] + "," + cell[1]);
        }
        assertTrue(ring.contains(south[0] + "," + south[1]));
        assertTrue(ring.contains(west[0] + "," + west[1]));
    }

    @Test
    @DisplayName("inside means within the active area, not on its ring")
    void inside() {
        assertTrue(WorkSites.inside(7, 0, 0));
        assertTrue(WorkSites.inside(7, 6, 6));
        assertFalse(WorkSites.inside(7, -1, 3));
        assertFalse(WorkSites.inside(7, 7, 3));
        assertFalse(WorkSites.inside(7, 3, 7));
    }
}
