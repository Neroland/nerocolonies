package za.co.neroland.nerocolonies.entity.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Minecraft 26.3 {@code WrappedGoal.canBeReplacedBy}: a running goal keeps its flag unless the
 * challenger's priority number is strictly lower. Equal numbers do not interrupt.
 */
class WorkArbitrationTest {

    @Test
    @DisplayName("work can take move from the walk-to-station goal, and a tie cannot")
    void preempts() {
        assertTrue(WorkArbitration.preempts(WorkArbitration.WORK, WorkArbitration.TRAVEL));
        assertFalse(WorkArbitration.preempts(WorkArbitration.TRAVEL, WorkArbitration.TRAVEL));
        assertFalse(WorkArbitration.preempts(WorkArbitration.TRAVEL, WorkArbitration.WORK));
        assertTrue(WorkArbitration.WORK < WorkArbitration.TRAVEL);
    }
}
