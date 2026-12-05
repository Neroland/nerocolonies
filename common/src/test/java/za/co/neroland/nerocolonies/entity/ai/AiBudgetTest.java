package za.co.neroland.nerocolonies.entity.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

import za.co.neroland.nerocolonies.entity.ColonyLookup;

/**
 * A Neran loaded from an older save starts with no colony lookup. That lookup has to run, and once
 * it has, a Neran with a job and a member nearby must have its work goal running.
 */
class AiBudgetTest {

    @Test
    @DisplayName("the unseen colony cache is due; subtracting from it overflows and would never refresh")
    void unseenCacheIsDue() {
        long now = 1_000L;
        assertTrue(ColonyLookup.due(ColonyLookup.UNSEEN, now, ColonyLookup.CACHE_TICKS));
        // The overflow the sentinel used to hit: now - Long.MIN_VALUE wraps negative, so a bare
        // comparison never looks due.
        long wrapped = now - Long.MIN_VALUE;
        assertTrue(wrapped < 0);
        assertFalse(wrapped >= ColonyLookup.CACHE_TICKS);

        assertFalse(ColonyLookup.due(0L, 19L, ColonyLookup.CACHE_TICKS));
        assertTrue(ColonyLookup.due(0L, 20L, ColonyLookup.CACHE_TICKS));
        assertTrue(ColonyLookup.due(50L, 10L, ColonyLookup.CACHE_TICKS));
    }

    @Test
    @DisplayName("a loaded Neran with a job is active, and the work goal is running after a few ticks")
    void workGoalRuns() {
        for (int entityId = 0; entityId < 4; entityId++) {
            assertTrue(AiBudget.workRunning(8, entityId, ColonyLookup.UNSEEN, true, true),
                    "entity " + entityId);
            assertFalse(AiBudget.workRunning(40, entityId, ColonyLookup.UNSEEN, false, true),
                    "no colony, entity " + entityId);
        }
        AiBudget.State fresh = AiBudget.State.fresh();
        assertTrue(fresh.active());
        AiBudget.State after = fresh.tick(true);
        assertTrue(after.memberNearby());
        assertTrue(after.active());
    }

    @Test
    @DisplayName("a closed budget names the gate, and the target word is written once")
    void readout() {
        assertEquals("no colony", AiBudget.quietReason(false, 64, false, -1));
        assertEquals("no ai", AiBudget.quietReason(true, 64, true, 4));
        assertEquals("ai radius 0", AiBudget.quietReason(false, 0, true, -1));
        assertEquals("no member in 64", AiBudget.quietReason(false, 64, true, -1));
        assertEquals("no member in 64, nearest 90", AiBudget.quietReason(false, 64, true, 90));

        String line = WorkGoal.statusLine("no colony", "path none", null);
        assertEquals("no colony, path none, target none", line);
        assertFalse(line.contains("target target"));
        assertEquals("canUse, path moving, target 12 64 -4",
                WorkGoal.statusLine("canUse", "path moving", new BlockPos(12, 64, -4)));
    }
}
