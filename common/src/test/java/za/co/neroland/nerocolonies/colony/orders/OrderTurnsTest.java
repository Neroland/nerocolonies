package za.co.neroland.nerocolonies.colony.orders;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

/** When the colony cycle does a step of an order itself ({@link OrderCycle#cycleWorks}). */
class OrderTurnsTest {

    private static final Identifier SMITH = Identifier.fromNamespaceAndPath("nerocolonies", "toolsmith");
    private static final long WINDOW = 600L;

    private final Map<Identifier, Long> worked = new HashMap<>();

    private boolean turn(boolean hands, boolean ready, boolean busy, long now) {
        return OrderCycle.cycleWorks(this.worked, SMITH, hands, ready, busy, now, WINDOW);
    }

    @Test
    void withNobodyOfTheTradeTheCycleWorksAtOnce() {
        assertTrue(turn(false, true, false, 1000L));
    }

    @Test
    void nobodyIsOvertakenInTheFirstTryOrWithABatchInHand() {
        assertFalse(turn(true, true, false, 1000L));
        assertFalse(turn(true, true, false, 1500L));
        assertFalse(turn(true, true, true, 9000L));
    }

    @Test
    void waitingForPartsIsNotIdleness() {
        assertFalse(turn(true, false, false, 1000L));
        assertFalse(turn(true, false, false, 5000L));
        assertFalse(turn(true, true, false, 5100L));
        assertTrue(turn(true, true, false, 5700L));
    }

    /** Batches begun again and again and never done, as when a Neran cannot get to its workplace. */
    @Test
    void begunButNeverFinishedDoesNotHoldTheOrderUp() {
        turn(true, true, false, 1000L);
        boolean helped = false;
        for (long now = 1100L; now <= 2000L; now += 100L) {
            boolean busy = now % 300L == 0L;
            helped |= turn(true, !busy, busy, now);
        }
        assertTrue(helped);
    }
}
