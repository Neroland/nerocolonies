package za.co.neroland.nerocolonies.map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** {@link PathLines}: merging laid cells into few, bounded, stable polylines. */
class PathLinesTest {

    private static int[] cells(int[]... xz) {
        int[] out = new int[xz.length * 2];
        for (int i = 0; i < xz.length; i++) {
            out[i * 2] = xz[i][0];
            out[i * 2 + 1] = xz[i][1];
        }
        return out;
    }

    private static int[] straight(int x0, int z, int length) {
        int[] out = new int[length * 2];
        for (int i = 0; i < length; i++) {
            out[i * 2] = x0 + i;
            out[i * 2 + 1] = z;
        }
        return out;
    }

    private static List<int[]> lines(int[] xz) {
        return PathLines.polylines(xz, PathLines.MAX_LINES_PER_COLONY, PathLines.MAX_POINTS_PER_COLONY);
    }

    @Test
    void aStraightRunIsOneTwoPointLine() {
        List<int[]> out = lines(straight(5, 7, 20));
        assertEquals(1, out.size());
        assertArrayEquals(new int[] {5, 7, 24, 7}, out.get(0));
    }

    @Test
    void anLKeepsOnlyItsTurn() {
        int[] xz = cells(new int[] {0, 0}, new int[] {1, 0}, new int[] {2, 0}, new int[] {2, 1}, new int[] {2, 2});
        List<int[]> out = lines(xz);
        assertEquals(1, out.size());
        assertArrayEquals(new int[] {0, 0, 2, 0, 2, 2}, out.get(0));
    }

    @Test
    void orderAndDuplicatesDoNotChangeTheResult() {
        int[] forward = cells(new int[] {0, 0}, new int[] {1, 0}, new int[] {2, 0}, new int[] {2, 1});
        int[] shuffled = cells(new int[] {2, 1}, new int[] {0, 0}, new int[] {2, 0}, new int[] {1, 0},
                new int[] {0, 0});
        List<int[]> a = lines(forward);
        List<int[]> b = lines(shuffled);
        assertEquals(a.size(), b.size());
        for (int i = 0; i < a.size(); i++) {
            assertArrayEquals(a.get(i), b.get(i));
        }
    }

    @Test
    void aBranchJoinsTheCellItLeaves() {
        // A T: a run along z = 0 and a stem going south from x = 3.
        List<int[]> xz = new ArrayList<>();
        for (int x = 0; x <= 6; x++) {
            xz.add(new int[] {x, 0});
        }
        for (int z = 1; z <= 3; z++) {
            xz.add(new int[] {3, z});
        }
        List<int[]> out = lines(cells(xz.toArray(new int[0][])));
        assertEquals(2, out.size());
        int[] branch = out.get(1);
        boolean touchesRun = false;
        for (int i = 0; i < branch.length; i += 2) {
            touchesRun |= branch[i] == 3 && branch[i + 1] == 0;
        }
        assertTrue(touchesRun, "the branch starts or ends on the junction cell");
    }

    @Test
    void aSingleIsolatedCellDrawsNothing() {
        assertTrue(lines(cells(new int[] {4, 4})).isEmpty());
        assertTrue(lines(null).isEmpty());
    }

    @Test
    void longZigzagsAreSplitIntoSharedEndPieces() {
        // A staircase of side steps: every cell is a turn.
        List<int[]> xz = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            xz.add(new int[] {i, i});
            xz.add(new int[] {i + 1, i});
        }
        List<int[]> out = lines(cells(xz.toArray(new int[0][])));
        assertTrue(out.size() > 1);
        for (int i = 0; i < out.size(); i++) {
            int[] piece = out.get(i);
            assertTrue(piece.length / 2 >= 2 && piece.length / 2 <= PathLines.MAX_POINTS_PER_LINE);
            if (i > 0) {
                int[] prev = out.get(i - 1);
                assertEquals(prev[prev.length - 2], piece[0]);
                assertEquals(prev[prev.length - 1], piece[1]);
            }
        }
    }

    @Test
    void capsOnLinesAndPointsHold() {
        List<int[]> xz = new ArrayList<>();
        for (int run = 0; run < 100; run++) {
            for (int x = 0; x < 3; x++) {
                xz.add(new int[] {x, run * 3});
            }
        }
        int[] all = cells(xz.toArray(new int[0][]));
        assertEquals(PathLines.MAX_LINES_PER_COLONY, lines(all).size());
        List<int[]> capped = PathLines.polylines(all, 100, 10);
        int points = 0;
        for (int[] l : capped) {
            points += l.length / 2;
        }
        assertTrue(points <= 10);
        assertEquals(5, capped.size());
    }
}
