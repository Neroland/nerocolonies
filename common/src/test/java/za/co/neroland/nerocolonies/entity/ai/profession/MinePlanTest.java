package za.co.neroland.nerocolonies.entity.ai.profession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The shaft and its branches stay inside the quarry, and a Miner can stand beside each cell. */
class MinePlanTest {

    @Test
    @DisplayName("depth is clamped, and the centre of an odd footprint is the middle cell")
    void bounds() {
        assertEquals(MinePlan.MIN_DEPTH, MinePlan.clampDepth(1));
        assertEquals(MinePlan.MAX_DEPTH, MinePlan.clampDepth(100));
        assertEquals(MinePlan.DEFAULT_DEPTH, MinePlan.clampDepth(MinePlan.DEFAULT_DEPTH));
        assertEquals(2, MinePlan.centre(5));
        assertEquals(4, MinePlan.centre(9));
        assertTrue(MinePlan.inside(0, 0, 5));
        assertFalse(MinePlan.inside(5, 0, 5));
        assertFalse(MinePlan.inside(-1, 2, 5));
        assertTrue(MinePlan.isShaft(2, 2, 5));
        assertFalse(MinePlan.isShaft(1, 2, 5));
    }

    @Test
    @DisplayName("a shaft lists every layer, then branches, and never leaves the square")
    void order() {
        int side = 5;
        int depth = 8;
        List<int[]> order = MinePlan.shaftOrder(side, depth);
        Set<Long> seen = new HashSet<>();
        int shaft = 0;
        int branches = 0;
        for (int[] cell : order) {
            assertTrue(MinePlan.inside(cell[0], cell[2], side), "cell outside the footprint");
            assertTrue(cell[1] >= 0 && cell[1] < depth);
            assertTrue(seen.add(key(cell)), "cell listed twice");
            if (MinePlan.isShaft(cell[0], cell[2], side)) {
                shaft++;
            } else {
                branches++;
                assertEquals(0, cell[1] % MinePlan.BRANCH_EVERY);
                assertTrue(cell[1] > 0);
            }
        }
        assertEquals(depth, shaft);
        assertEquals(8, branches); // one branch layer, four directions, two steps
        assertEquals(shaft + branches, order.size());
        // The shaft cell of a layer comes before that layer's branches.
        int shaftAt4 = indexOf(order, 2, 4, 2);
        int branchAt4 = indexOf(order, 3, 4, 2);
        assertTrue(shaftAt4 >= 0 && branchAt4 > shaftAt4);
    }

    @Test
    @DisplayName("the stand cell is next to the cell being dug")
    void stand() {
        int[] mouth = MinePlan.stand(2, 0, 2, 5);
        assertEquals(2, mouth[0]);
        assertEquals(-1, mouth[1]);
        assertEquals(2, mouth[2]);
        int[] deeper = MinePlan.stand(2, 5, 2, 5);
        assertEquals(4, deeper[1]);
        int[] branch = MinePlan.stand(4, 4, 2, 5);
        assertEquals(3, branch[0]);
        assertEquals(4, branch[1]);
        assertEquals(2, branch[2]);
        assertEquals(1, Math.abs(branch[0] - 4) + Math.abs(branch[2] - 2) + Math.abs(branch[1] - 4));
    }

    @Test
    @DisplayName("torches go on branch floors, at the end and every few steps, never in the shaft")
    void lights() {
        assertFalse(MinePlan.lightHere(2, 2, 5));
        assertFalse(MinePlan.lightHere(3, 2, 5));
        assertTrue(MinePlan.lightHere(4, 2, 5));
        assertFalse(MinePlan.lightHere(5, 2, 5));
        assertTrue(MinePlan.wantsTorch(0));
        assertTrue(MinePlan.wantsTorch(MinePlan.DARK - 1));
        assertFalse(MinePlan.wantsTorch(MinePlan.DARK));
        assertFalse(MinePlan.wantsTorch(-1));
        // A wider mine lights the end and the step on the light interval.
        assertTrue(MinePlan.lightHere(4 + 3, 4, 9)); // centre 4, dist 3
        assertTrue(MinePlan.lightHere(4 + 4, 4, 9)); // the end
        assertFalse(MinePlan.lightHere(4 + 1, 4, 9));
    }

    @Test
    @DisplayName("a one-block footprint is only a shaft")
    void narrow() {
        List<int[]> order = MinePlan.shaftOrder(1, 4);
        assertEquals(MinePlan.MIN_DEPTH, order.size());
        for (int[] cell : order) {
            assertEquals(0, cell[0]);
            assertEquals(0, cell[2]);
        }
    }

    private static long key(int[] cell) {
        return ((long) cell[0] << 42) ^ ((long) cell[1] << 21) ^ cell[2];
    }

    private static int indexOf(List<int[]> order, int dx, int layer, int dz) {
        for (int i = 0; i < order.size(); i++) {
            int[] cell = order.get(i);
            if (cell[0] == dx && cell[1] == layer && cell[2] == dz) {
                return i;
            }
        }
        return -1;
    }
}
