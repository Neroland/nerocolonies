package za.co.neroland.nerocolonies.colony.designs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerolandcore.plan.PlanLimits;

/** The next level laid over the one before, however it was marked. */
class DesignLevelsTest {

    /** A box with one odd block, so that there is one place where two of them match. */
    private static Plan.Builder house(int x0, int z0, int size) {
        Plan.Builder out = new Plan.Builder();
        for (int y = 0; y < 3; y++) {
            for (int z = 0; z < size; z++) {
                for (int x = 0; x < size; x++) {
                    String block = y == 1 && x == 1 && z == 1 ? "minecraft:barrel" : y == 0 ? "minecraft:stone"
                            : "minecraft:oak_planks";
                    out.add(x0 + x, y, z0 + z, block);
                }
            }
        }
        return out;
    }

    private static Plan build(Plan.Builder builder) {
        Plan plan = builder.build(0, PlanLimits.LARGEST).plan();
        assertNotNull(plan);
        return plan;
    }

    @Test
    void aHouseThatGrewToOneSideIsWidenedOnBoth() {
        Plan before = build(house(0, 0, 5));
        Plan.Builder grown = house(0, 2, 5); // a wing of three on the right and two rows behind
        for (int z = 0; z < 7; z++) {
            for (int x = 5; x < 8; x++) {
                grown.add(x, 0, z, "minecraft:bricks");
            }
        }
        grown.add(0, 0, 0, "minecraft:bricks");
        DesignLevels.Fitted fitted = DesignLevels.fit(before, build(grown));
        Plan plan = fitted.plan();
        assertNotNull(plan);
        // The colony lays a level centred on the one below, flush at the front.
        assertEquals(5 + 2 * 3, plan.sizeX());
        assertEquals(7, plan.sizeZ());
        Plan.Cell barrel = plan.cells().stream().filter(cell -> plan.blockAt(cell).equals("minecraft:barrel"))
                .findFirst().orElseThrow();
        assertEquals((plan.sizeX() - 5) / 2 + 1, barrel.x());
        assertEquals(plan.sizeZ() - 5 + 1, barrel.z());
    }

    @Test
    void nothingMayGrowOutOfTheFront() {
        Plan.Builder porch = house(0, 0, 5);
        porch.add(2, 0, 5, "minecraft:bricks");
        DesignLevels.Fitted fitted = DesignLevels.fit(build(house(0, 0, 5)), build(porch));
        assertNull(fitted.plan());
        assertEquals(DesignProblem.LEVEL_FRONT, fitted.problem());
    }

    @Test
    void anotherHouseIsNotALevelOfThisOne() {
        Plan.Builder other = new Plan.Builder();
        for (int x = 0; x < 6; x++) {
            other.add(x, 0, 0, "minecraft:mud_bricks");
        }
        assertEquals(DesignProblem.LEVEL_DIFFERENT,
                DesignLevels.fit(build(house(0, 0, 5)), build(other)).problem());
    }

    @Test
    void theSameHouseStaysAsItIs() {
        Plan plan = build(house(0, 0, 5));
        assertEquals(plan.cells(), DesignLevels.fit(plan, plan).plan().cells());
    }
}
