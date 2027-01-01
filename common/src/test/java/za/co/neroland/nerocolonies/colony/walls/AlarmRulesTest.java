package za.co.neroland.nerocolonies.colony.walls;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class AlarmRulesTest {

    private static final int LONGEST = 6000;

    @Test
    void aFewMobsAreNoAlarm() {
        assertFalse(AlarmRules.rings(2, 3, false, false));
        assertTrue(AlarmRules.rings(3, 3, false, false));
        assertTrue(AlarmRules.rings(0, 3, true, false));
        assertTrue(AlarmRules.rings(0, 3, false, true));
        assertFalse(AlarmRules.rings(0, 0, false, false), "no mob is never an alarm");
    }

    @Test
    void theAllClearComesOnceTheDangerIsGone() {
        assertFalse(AlarmRules.over(1000 + AlarmRules.LEAST - 1, 1000, 1000, false, LONGEST));
        assertFalse(AlarmRules.over(3000, 1000, 2900, false, LONGEST), "it was just seen");
        assertTrue(AlarmRules.over(3000, 1000, 3000 - AlarmRules.QUIET, false, LONGEST));
    }

    @Test
    void anAlarmByHandLastsLongerWhenNothingIsSeen() {
        assertFalse(AlarmRules.over(1000 + AlarmRules.LEAST, 1000, 0, true, LONGEST));
        assertTrue(AlarmRules.over(1000 + AlarmRules.QUIET_BY_HAND, 1000, 0, true, LONGEST));
    }

    @Test
    void noAlarmLastsForEver() {
        assertTrue(AlarmRules.over(1000 + LONGEST, 1000, 1000 + LONGEST, false, LONGEST));
        assertTrue(AlarmRules.over(500, 1000, 1000, false, LONGEST), "the clock was set back");
        assertTrue(AlarmRules.resting(100, 200));
        assertFalse(AlarmRules.resting(200, 200));
        assertFalse(AlarmRules.resting(0, AlarmRules.REST + 1L), "the clock was set back");
    }

    @Test
    void mobsFarFromTheBuildingsDoNotCount() {
        List<WallRules.Box> built = List.of(new WallRules.Box(0, 0, 10, 10));
        assertTrue(AlarmRules.near(built, -12, 5, AlarmRules.NEAR));
        assertFalse(AlarmRules.near(built, -13, 5, AlarmRules.NEAR));
    }
}
