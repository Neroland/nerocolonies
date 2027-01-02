package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Self-maintenance rules: what counts as damage, the survey cursor, materials and laid path cells. */
class RepairRulesTest {

    @Test
    @DisplayName("air, fire, plants and fluids in a built cell are damage")
    void damage() {
        for (RepairRules.Found found : new RepairRules.Found[] {RepairRules.Found.AIR, RepairRules.Found.FIRE,
                RepairRules.Found.PLANT, RepairRules.Found.FLUID}) {
            assertEquals(RepairRules.Verdict.REPAIR, RepairRules.decide(true, found), found.name());
        }
    }

    @Test
    @DisplayName("the expected block is sound; any other block is somebody's change and is left for good")
    void soundAndLeft() {
        assertEquals(RepairRules.Verdict.SOUND, RepairRules.decide(true, RepairRules.Found.SAME));
        assertEquals(RepairRules.Verdict.LEAVE, RepairRules.decide(true, RepairRules.Found.OTHER));
    }

    @Test
    @DisplayName("a tended machine changing state, filling up or keeping a block entity is never damage (1.0.0)")
    void runningMachineIsSound() {
        // Same block, whatever else: the block is compared first and alone.
        assertEquals(RepairRules.Found.SAME, RepairRules.classify(true, false, false, true, false, false));
        assertEquals(RepairRules.Verdict.SOUND,
                RepairRules.decide(true, RepairRules.classify(true, false, false, true, false, true)));
        // Somebody else's block entity in the cell is left alone, never repaired over.
        assertEquals(RepairRules.Found.OTHER, RepairRules.classify(false, false, false, true, true, true));
        assertEquals(RepairRules.Found.AIR, RepairRules.classify(false, true, false, false, false, true));
        assertEquals(RepairRules.Found.FIRE, RepairRules.classify(false, false, true, false, false, true));
        assertEquals(RepairRules.Found.FLUID, RepairRules.classify(false, false, false, false, true, true));
        assertEquals(RepairRules.Found.PLANT, RepairRules.classify(false, false, false, false, false, true));
        assertEquals(RepairRules.Found.OTHER, RepairRules.classify(false, false, false, false, false, false));
    }

    @Test
    @DisplayName("a cell the blueprint leaves empty is never the colony's to repair")
    void noBlockExpected() {
        for (RepairRules.Found found : RepairRules.Found.values()) {
            assertEquals(RepairRules.Verdict.LEAVE, RepairRules.decide(false, found), found.name());
        }
        assertEquals(RepairRules.Verdict.LEAVE, RepairRules.decide(true, null));
    }

    @Test
    @DisplayName("the cursor walks each building's cells, then the next building, and wraps")
    void cursor() {
        RepairRules.Cursor c = RepairRules.Cursor.START;
        c = RepairRules.nextCell(c, 3, 2);
        assertEquals(new RepairRules.Cursor(0, 1), c);
        c = RepairRules.nextCell(c, 3, 2);
        assertEquals(new RepairRules.Cursor(0, 2), c);
        c = RepairRules.nextCell(c, 3, 2);
        assertEquals(new RepairRules.Cursor(1, 0), c);
        c = RepairRules.nextStructure(c, 2);
        assertEquals(RepairRules.Cursor.START, c, "wraps to the first building");
    }

    @Test
    @DisplayName("a stale cursor (buildings gone) starts again at the top")
    void normalise() {
        assertEquals(RepairRules.Cursor.START, RepairRules.normalise(new RepairRules.Cursor(5, 3), 2));
        assertEquals(RepairRules.Cursor.START, RepairRules.normalise(new RepairRules.Cursor(-1, 0), 2));
        assertEquals(RepairRules.Cursor.START, RepairRules.normalise(new RepairRules.Cursor(1, -4), 2));
        assertEquals(RepairRules.Cursor.START, RepairRules.normalise(null, 2));
        assertEquals(RepairRules.Cursor.START, RepairRules.normalise(new RepairRules.Cursor(0, 1), 0));
        assertEquals(new RepairRules.Cursor(1, 7), RepairRules.normalise(new RepairRules.Cursor(1, 7), 2));
        assertEquals(RepairRules.Cursor.START, RepairRules.nextStructure(new RepairRules.Cursor(0, 0), 0));
    }

    @Test
    @DisplayName("the survey budget is the configured value, and nothing while the queue is full or it is off")
    void budget() {
        assertEquals(2048, RepairRules.surveyBudget(2048, 10, 512));
        assertEquals(0, RepairRules.surveyBudget(2048, 512, 512));
        assertEquals(0, RepairRules.surveyBudget(0, 0, 512));
        assertEquals(0, RepairRules.surveyBudget(-5, 0, 512));
    }

    @Test
    @DisplayName("a repair takes the blueprint's matching material, else the block's own item, else nothing")
    void material() {
        assertEquals(RepairRules.Material.BLUEPRINT, RepairRules.material(true, true));
        assertEquals(RepairRules.Material.OWN_ITEM, RepairRules.material(false, true));
        assertEquals(RepairRules.Material.NONE, RepairRules.material(true, false));
        assertEquals(RepairRules.Material.NONE, RepairRules.material(false, false));
    }

    @Test
    @DisplayName("a laid path cell: kept while a path, queued again when dug in place, else forgotten")
    void paths() {
        assertEquals(RepairRules.PathVerdict.KEEP, RepairRules.pathVerdict(true, false, 3, false));
        assertEquals(RepairRules.PathVerdict.REQUEUE, RepairRules.pathVerdict(false, true, 0, true));
        assertEquals(RepairRules.PathVerdict.REQUEUE, RepairRules.pathVerdict(false, true, -1, true));
        assertEquals(RepairRules.PathVerdict.DROP, RepairRules.pathVerdict(false, false, 0, true), "outside");
        assertEquals(RepairRules.PathVerdict.DROP, RepairRules.pathVerdict(false, true, 1, true), "built on");
        assertEquals(RepairRules.PathVerdict.DROP, RepairRules.pathVerdict(false, true, -2, true), "a pit");
        assertEquals(RepairRules.PathVerdict.DROP, RepairRules.pathVerdict(false, true, 0, false), "not ground");
    }

    @Test
    void blocksThatOnlyGrewOlderAreLeftAlone() {
        assertTrue(RepairRules.aged("weathered_cut_copper", "cut_copper"));
        assertTrue(RepairRules.aged("exposed_copper", "copper_block"));
        assertTrue(RepairRules.aged("oxidized_copper_door", "weathered_copper_door"));
        assertTrue(RepairRules.aged("dirt", "grass_block"));
        assertTrue(RepairRules.aged("red_concrete", "red_concrete_powder"));
        assertTrue(RepairRules.aged("dead_tube_coral_block", "tube_coral_block"));
        assertFalse(RepairRules.aged("cut_copper", "weathered_cut_copper"));
        assertFalse(RepairRules.aged("weathered_cut_copper", "waxed_cut_copper"));
        assertFalse(RepairRules.aged("weathered_copper_door", "copper_trapdoor"));
        assertFalse(RepairRules.aged("blue_concrete", "red_concrete_powder"));
        assertFalse(RepairRules.aged("stone", "dirt"));
    }
}
