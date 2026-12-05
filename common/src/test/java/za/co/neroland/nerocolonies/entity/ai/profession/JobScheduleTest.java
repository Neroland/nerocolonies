package za.co.neroland.nerocolonies.entity.ai.profession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Staggering, the slow fallback without a tool, and which trades a server has switched off. */
class JobScheduleTest {

    @Test
    @DisplayName("each Neran works once per interval, on its own tick")
    void staggered() {
        int interval = 20;
        for (int key = 0; key < interval; key++) {
            int hits = 0;
            for (long time = 0; time < interval; time++) {
                if (JobSchedule.due(key, time, interval)) {
                    hits++;
                    assertEquals(key, Math.floorMod(time, interval));
                }
            }
            assertEquals(1, hits);
        }
        assertTrue(JobSchedule.due(25, 5, 20));
        assertFalse(JobSchedule.due(25, 6, 20));
        assertTrue(JobSchedule.due(3, -4, 1));
        assertTrue(JobSchedule.due(0, 0, 0));
    }

    @Test
    @DisplayName("a missing tool stretches the stroke, and never shortens it")
    void pace() {
        assertEquals(20, JobSchedule.pace(true, 20, 3));
        assertEquals(60, JobSchedule.pace(false, 20, 3));
        assertEquals(20, JobSchedule.pace(false, 20, 1));
        assertEquals(20, JobSchedule.pace(false, 0, 3));
        assertEquals(1, JobSchedule.pace(true, -5, 8));
    }

    @Test
    @DisplayName("a configured radius replaces the trade's own; zero keeps it")
    void radius() {
        assertEquals(20, JobSchedule.searchRadius(10, 0, 20));
        assertEquals(10, JobSchedule.searchRadius(10, 0, 0));
        assertEquals(8, JobSchedule.searchRadius(10, 8, 20));
        assertEquals(32, JobSchedule.searchRadius(10, 100, 20));
        assertEquals(12, JobSchedule.scanRadius(20));
        assertEquals(0, JobSchedule.scanRadius(-3));
    }

    @Test
    @DisplayName("disabled trades are paths, with the namespace and blanks ignored")
    void disabled() {
        assertTrue(JobSchedule.disabled(null).isEmpty());
        assertTrue(JobSchedule.disabled("  ").isEmpty());
        Set<String> off = JobSchedule.disabled("Miner, nerocolonies:forester, , guard");
        assertEquals(Set.of("miner", "forester", "guard"), off);
        assertFalse(JobSchedule.allows("nerocolonies:miner", "miner, fisher"));
        assertTrue(JobSchedule.allows("nerocolonies:farmer", "miner, fisher"));
        assertTrue(JobSchedule.allows(null, "miner"));
        assertTrue(JobSchedule.disabled("not a path").isEmpty());
    }

    @Test
    @DisplayName("over one interval the strokes land on different ticks")
    void spread() {
        Set<Long> ticks = new HashSet<>();
        for (int key = 0; key < 20; key++) {
            for (long time = 0; time < 20; time++) {
                if (JobSchedule.due(key, time, 20)) {
                    ticks.add(time);
                }
            }
        }
        assertEquals(20, ticks.size());
    }
}
