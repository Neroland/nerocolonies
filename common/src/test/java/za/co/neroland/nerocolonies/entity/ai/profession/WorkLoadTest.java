package za.co.neroland.nerocolonies.entity.ai.profession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A Neran and a building saved before work areas existed. The old NBT is a profession id and a
 * station, with no task, no gather count and no quarry. The building is a corner, a footprint and
 * a level.
 */
class WorkLoadTest {

    @Test
    @DisplayName("a pre-change adult with a trade still needs the work goal, and keeps its station")
    void legacyNeran() {
        WorkLoad.Legacy saved = new WorkLoad.Legacy("nerocolonies:miner", false, true, 12, 64, -4);
        assertTrue(WorkLoad.needsWorkGoal(saved));
        assertEquals(new BlockPos(12, 64, -4), WorkLoad.station(saved));

        WorkLoad.Legacy noStation = new WorkLoad.Legacy("nerocolonies:farmer", false, false, 0, 0, 0);
        assertTrue(WorkLoad.needsWorkGoal(noStation));
        assertNull(WorkLoad.station(noStation));

        WorkLoad.Legacy child = new WorkLoad.Legacy("nerocolonies:miner", true, true, 1, 2, 3);
        assertFalse(WorkLoad.needsWorkGoal(child));

        WorkLoad.Legacy unemployed = new WorkLoad.Legacy("", false, false, 0, 0, 0);
        assertFalse(WorkLoad.needsWorkGoal(unemployed));
        assertFalse(WorkLoad.needsWorkGoal(null));
    }

    @Test
    @DisplayName("an existing building gets a mine and a field outside its footprint")
    void legacyBuilding() {
        int x = 100;
        int y = 70;
        int z = 200;
        int width = 9;
        int depth = 7;
        BlockPos mine = WorkArea.mineCorner(x, y, z, width, depth, 1);
        assertEquals(5, WorkArea.mineSide(1));
        assertEquals(y - 1, mine.getY());
        assertTrue(mine.getX() >= x + width, "the mine starts past the building");
        for (int dx = 0; dx < WorkArea.mineSide(1); dx++) {
            for (int dz = 0; dz < WorkArea.mineSide(1); dz++) {
                assertFalse(WorkArea.overlapsFootprint(mine.getX() + dx, mine.getZ() + dz, x, z, width, depth));
            }
        }

        BlockPos field = WorkArea.fieldCentre(x, y, z, width, depth, 2);
        assertEquals(11, WorkArea.fieldSide(2));
        assertEquals(y, field.getY());
        assertTrue(field.getZ() > z + depth, "the field sits past the building");
        assertFalse(WorkArea.overlapsFootprint(field.getX(), field.getZ(), x, z, width, depth));

        // A level 3 mine is wider and still clear of the same saved footprint.
        BlockPos wide = WorkArea.mineCorner(x, y, z, width, depth, 3);
        assertEquals(9, WorkArea.mineSide(3));
        assertTrue(wide.getX() >= x + width);
    }
}
