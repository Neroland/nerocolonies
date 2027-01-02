package za.co.neroland.nerocolonies.colony.school;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The numbers of the School: days, talents, pace, masters. */
class SchoolRulesTest {

    private static final long DAY = 24_000L;

    @Test
    @DisplayName("Lessons are in the morning, visits in the afternoon, nothing at night")
    void hours() {
        assertEquals(SchoolRules.Hour.LESSON, SchoolRules.hour(1_000L));
        assertEquals(SchoolRules.Hour.FREE, SchoolRules.hour(6_500L));
        assertEquals(SchoolRules.Hour.VISIT, SchoolRules.hour(5 * DAY + 8_000L));
        assertEquals(SchoolRules.Hour.FREE, SchoolRules.hour(15_000L));
    }

    @Test
    @DisplayName("A day's lesson counts once, whether it was sat through or counted later")
    void onceADay() {
        for (long taken = SchoolRules.LESSON_START; taken < DAY; taken += 250L) {
            int lessons = 1;
            long last = taken;
            for (long now = taken; now < 10 * DAY; now += 100L) {
                if (SchoolRules.lessonMissed(now, now, last)) {
                    last = now;
                    lessons++;
                }
            }
            assertTrue(lessons >= 9 && lessons <= 10, "from " + taken + ": " + lessons);
        }
    }

    @Test
    @DisplayName("Nobody who was in class this morning is counted again, and a clock that stands still does not hurry")
    void dueAgain() {
        assertTrue(SchoolRules.due(1_000L, 50_000L, 20_000L));
        assertFalse(SchoolRules.lessonMissed(7_000L, 107_000L, 101_500L));
        assertFalse(SchoolRules.due(1_000L, 50_000L, 50_000L - SchoolRules.LEAST_GAP + 1));
        assertTrue(SchoolRules.due(1_000L, 50_000L, 50_000L - SchoolRules.LEAST_GAP));
    }

    @Test
    @DisplayName("The strongest leaning becomes the talent, the same one every time when two are equal")
    void talents() {
        assertNull(SchoolRules.<String>talent(Map.of()));
        assertEquals("farmer", SchoolRules.talent(Map.of("farmer", 5, "miner", 3)));
        Map<String, Integer> tie = new LinkedHashMap<>();
        tie.put("miner", 4);
        tie.put("cook", 4);
        assertEquals("cook", SchoolRules.talent(tie));
    }

    @Test
    @DisplayName("Learning is never slower than the usual")
    void pace() {
        assertEquals(100, SchoolRules.pace(false, false, false));
        assertEquals(150, SchoolRules.pace(true, false, false));
        assertEquals(200, SchoolRules.pace(false, true, false));
        assertEquals(350, SchoolRules.pace(true, true, true));
        assertEquals(1, SchoolRules.points(1, 100, 99));
        assertEquals(2, SchoolRules.points(1, 150, 49));
        assertEquals(1, SchoolRules.points(1, 150, 50));
    }

    @Test
    @DisplayName("An experienced Neran teaches, a master teaches everybody below")
    void mentors() {
        assertTrue(SchoolRules.canTeach(3, false, 1));
        assertFalse(SchoolRules.canTeach(3, false, 2));
        assertTrue(SchoolRules.canTeach(5, true, 4));
        assertFalse(SchoolRules.canTeach(5, true, 5));
    }

    @Test
    @DisplayName("Lessons carry somebody part of the way and never take anything")
    void studies() {
        int known = 0;
        for (int i = 0; i < 20; i++) {
            assertTrue(SchoolRules.studied(known) >= known);
            known = SchoolRules.studied(known);
        }
        assertEquals(SchoolRules.LESSON_XP_MOST, known);
        assertEquals(5_000, SchoolRules.studied(5_000));
    }

    @Test
    @DisplayName("Mastery takes the top level's experience at least")
    void mastery() {
        assertEquals(3_000, SchoolRules.masterXp(1_000, 300));
        assertEquals(1_000, SchoolRules.masterXp(1_000, 10));
        assertEquals(Integer.MAX_VALUE, SchoolRules.masterXp(Integer.MAX_VALUE, 1_000));
        assertEquals(0, SchoolRules.percent(100, 50, 200));
        assertEquals(50, SchoolRules.percent(100, 150, 200));
        assertEquals(100, SchoolRules.percent(100, 900, 200));
        assertEquals(100, SchoolRules.percent(100, 100, 100));
    }

    @Test
    @DisplayName("A signed item lasts longer, never shorter")
    void signed() {
        assertEquals(312, SchoolRules.signedDurability(250, 25));
        assertEquals(250, SchoolRules.signedDurability(250, 0));
        assertEquals(250, SchoolRules.signedDurability(250, -5));
    }
}
