package za.co.neroland.nerocolonies.entity.ai.profession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The Fisher's catch table, its wait for a bite and the water it needs. */
class FishingRulesTest {

    @Test
    @DisplayName("the catch weights add up and every roll lands on the table's fish in proportion")
    void catchTable() {
        int sum = 0;
        for (FishingRules.Catch line : FishingRules.CATCH) {
            assertTrue(line.weight() > 0, line.item());
            sum += line.weight();
        }
        assertEquals(FishingRules.TOTAL_WEIGHT, sum);
        Map<String, Integer> counts = new HashMap<>();
        for (int roll = 0; roll < FishingRules.TOTAL_WEIGHT; roll++) {
            counts.merge(FishingRules.catchFor(roll), 1, Integer::sum);
        }
        for (FishingRules.Catch line : FishingRules.CATCH) {
            assertEquals(line.weight(), counts.get(line.item()), line.item());
        }
        assertEquals("cod", FishingRules.catchFor(0));
        assertEquals("tropical_fish", FishingRules.catchFor(FishingRules.TOTAL_WEIGHT - 1));
        assertEquals("cod", FishingRules.catchFor(-5), "clamped");
        assertEquals("tropical_fish", FishingRules.catchFor(1000), "clamped");
    }

    @Test
    @DisplayName("a bite comes after 20 to 40 seconds")
    void waits() {
        assertEquals(FishingRules.WAIT_MIN, FishingRules.waitTicks(0));
        assertEquals(FishingRules.WAIT_MAX, FishingRules.waitTicks(FishingRules.WAIT_MAX - FishingRules.WAIT_MIN));
        assertEquals(FishingRules.WAIT_MAX, FishingRules.waitTicks(99999), "clamped");
        assertEquals(400, FishingRules.WAIT_MIN);
        assertEquals(800, FishingRules.WAIT_MAX);
    }

    @Test
    @DisplayName("the fish bites once the wait is over; a clock that went back never bites")
    void bite() {
        assertFalse(FishingRules.biteDue(100L, 499L, 400));
        assertTrue(FishingRules.biteDue(100L, 500L, 400));
        assertFalse(FishingRules.biteDue(500L, 100L, 0), "the clock went back");
    }

    @Test
    @DisplayName("a puddle is not fished: at least three connected source cells")
    void water() {
        assertFalse(FishingRules.enoughWater(2));
        assertTrue(FishingRules.enoughWater(FishingRules.MIN_WATER));
        assertTrue(FishingRules.enoughWater(50));
    }
}
