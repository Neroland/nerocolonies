package za.co.neroland.nerocolonies.colony.mine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class LiftRulesTest {

    @Test
    void goesOnInItsDirectionFirst() {
        assertEquals(-1, LiftRules.next(Set.of(), 10, 1));
        assertEquals(48, LiftRules.next(Set.of(0, 48), 24, 1));
        assertEquals(0, LiftRules.next(Set.of(0, 48), 24, -1));
        assertEquals(0, LiftRules.next(Set.of(0), 24, 1));
        assertEquals(24, LiftRules.next(Set.of(0, 24), 20, 0));
    }

    @Test
    void ridesEndAtTheLastStop() {
        List<Integer> stops = List.of(0, 16, 48);
        assertEquals(1, LiftRules.way(stops, 0, false));
        assertEquals(-1, LiftRules.way(stops, 48, true));
        assertEquals(1, LiftRules.way(stops, 16, true));
        assertEquals(-1, LiftRules.way(stops, 16, false));
        assertEquals(48, LiftRules.end(stops, 1));
        assertEquals(0, LiftRules.end(stops, -1));
        assertEquals(16, LiftRules.closest(stops, 20));
    }

    @Test
    void everyCallIsAnswered() {
        Set<Integer> wanted = new HashSet<>(Set.of(0, 16, 40, 96));
        double at = 30;
        int heading = 0;
        int ticks = 0;
        while (!wanted.isEmpty()) {
            int next = LiftRules.next(wanted, at, heading);
            heading = next > at ? 1 : -1;
            at = LiftRules.move(at, next);
            if (at == next) {
                wanted.remove(next);
            }
            assertTrue(++ticks < 3000);
        }
    }
}
