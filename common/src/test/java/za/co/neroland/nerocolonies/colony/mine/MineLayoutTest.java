package za.co.neroland.nerocolonies.colony.mine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.mine.MineLayout.Cell;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Fitting;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Part;
import za.co.neroland.nerocolonies.colony.mine.MineLayout.Section;

class MineLayoutTest {

    @Test
    void depthsAreStepsWithinTheWorld() {
        assertEquals(16, MineLayout.clampDepth(3, 1, 64, -64));
        assertEquals(48, MineLayout.clampDepth(200, 1, 64, -64));
        assertEquals(40, MineLayout.clampDepth(41, 2, 64, -64));
        assertEquals(120, MineLayout.clampDepth(160, 3, 64, -64));
        assertEquals(56, MineLayout.clampDepth(160, 3, 64, 0));
        assertEquals(0, MineLayout.toolsNeeded(48));
        assertEquals(1, MineLayout.toolsNeeded(56));
        assertEquals(2, MineLayout.toolsNeeded(104));
    }

    @Test
    void noCellIsDugTwiceAndEveryPartStandsInAnOpenOne() {
        for (int depth : new int[] {16, 64}) {
            Set<Long> cells = new HashSet<>();
            Set<Long> parts = new HashSet<>();
            for (int i = 0; i < depth / MineLayout.STEP; i++) {
                check(MineLayout.shaft(i), cells, parts);
            }
            for (Section section : MineLayout.level(depth, 9)) {
                check(section, cells, parts);
            }
        }
    }

    private static void check(Section section, Set<Long> cells, Set<Long> parts) {
        for (Cell cell : section.cells()) {
            assertTrue(cells.add(cell.key()), "twice: " + cell);
        }
        for (Fitting fitting : section.fittings()) {
            assertTrue(cells.contains(fitting.cell().key()), "in rock: " + fitting);
            assertTrue(parts.add(fitting.cell().key()), "two parts at " + fitting);
        }
    }

    @Test
    void everyTunnelCanBeWalked() {
        List<Section> level = MineLayout.level(64, 9);
        Set<Long> blocked = new HashSet<>();
        Set<Long> open = new HashSet<>();
        for (Section section : level) {
            section.cells().forEach(cell -> open.add(cell.key()));
            for (Fitting fitting : section.fittings()) {
                if (fitting.part() != Part.TRACK) {
                    blocked.add(fitting.cell().key());
                }
            }
        }
        for (int dir = 0; dir < 4; dir++) {
            for (int along = 2; along < 3 + 36; along++) {
                Cell feet = MineLayout.track(64, dir, along);
                for (int y = 0; y < 2; y++) {
                    long key = feet.plus(0, y, 0).key();
                    assertTrue(open.contains(key) && !blocked.contains(key), "dir " + dir + " along " + along);
                }
            }
        }
        // The branches' mouths stay free as well.
        assertTrue(!blocked.contains(new Cell(1, -63, 9).key()) && !blocked.contains(new Cell(1, -62, 9).key()));
    }
}
