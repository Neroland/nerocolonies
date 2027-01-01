package za.co.neroland.nerocolonies.colony.streets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Steps are counted per cell, fade by day and never take more room than they may. */
class FootfallTest {

    @Test
    void stepsHalveEveryDay() {
        Footfall steps = new Footfall();
        for (int i = 0; i < 9; i++) {
            steps.step(1L);
        }
        steps.step(2L);
        steps.day(100L, 24_000L);
        steps.day(20_000L, 24_000L);
        assertEquals(9, steps.at(1L), "the day is not over");
        steps.day(24_100L, 24_000L);
        assertEquals(4, steps.at(1L));
        assertEquals(0, steps.at(2L), "a cell nobody uses is forgotten");
        steps.day(10L, 24_000L);
        assertEquals(4, steps.at(1L), "a clock that ran back changes nothing");
    }

    @Test
    void theCountIsCapped() {
        Footfall steps = new Footfall();
        for (long cell = 0; cell < Footfall.MAX_CELLS + 10L; cell++) {
            steps.step(cell);
        }
        assertEquals(Footfall.MAX_CELLS, steps.all().size());
        assertEquals(0, steps.at(Footfall.MAX_CELLS + 1L));
        steps.forget(3L);
        steps.step(Footfall.MAX_CELLS + 1L);
        assertEquals(1, steps.at(Footfall.MAX_CELLS + 1L));
    }
}
