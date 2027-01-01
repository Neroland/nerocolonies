package za.co.neroland.nerocolonies.colony.visitors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The numbers of the Inn: nothing counts twice, nothing can be farmed, and fame is worth something. */
class VisitorRulesTest {

    private static final Identifier SMITH = Identifier.fromNamespaceAndPath("nerocolonies", "toolsmith");
    private static final Identifier FARMER = Identifier.fromNamespaceAndPath("nerocolonies", "farmer");

    @Test
    @DisplayName("A better Inn has more room, and no Inn has none")
    void room() {
        assertEquals(0, VisitorRules.room(0));
        for (int level = 1; level <= 3; level++) {
            assertTrue(VisitorRules.room(level) > VisitorRules.room(level - 1));
        }
        assertTrue(VisitorRules.room(3) <= InnView.MAX_GUESTS);
    }

    @Test
    @DisplayName("Fame brings visitors faster, to a limit")
    void arrivals() {
        assertEquals(12_000L, VisitorRules.arrivalGap(12_000, 0));
        assertEquals(4_000L, VisitorRules.arrivalGap(12_000, 100));
        assertEquals(600L, VisitorRules.arrivalGap(1, 100));
    }

    @Test
    @DisplayName("Coins stop at the day's budget, and a place seen before pleases less")
    void visits() {
        assertEquals(6, VisitorRules.coins(6, 1, 100, 200));
        assertEquals(2, VisitorRules.coins(6, 1, 100, 2));
        assertEquals(0, VisitorRules.coins(6, 3, 300, 0));
        assertTrue(VisitorRules.joy(6, 1, false, true, false) < VisitorRules.joy(6, 1, false, false, false));
        assertTrue(VisitorRules.joy(6, 1, true, false, true) > VisitorRules.joy(6, 1, false, false, false));
        assertTrue(VisitorRules.joy(1, 1, false, true, false) >= 1);
        assertTrue(VisitorRules.pull(5, false, false) > VisitorRules.pull(12, true, true) / 4);
    }

    @Test
    @DisplayName("Visits owed: none before their time, one each interval, none after the stay")
    void owed() {
        long every = VisitorRules.VISIT_EVERY;
        assertEquals(0, VisitorRules.owed(1_000L, 1_100L, 90_000L, 200L));
        assertEquals(1, VisitorRules.owed(1_000L, 1_200L, 90_000L, 200L));
        assertEquals(3, VisitorRules.owed(1_000L, 1_200L + 2 * every, 90_000L, 200L));
        assertEquals(1, VisitorRules.owed(1_000L, 900_000L, 1_000L, 200L));
        assertEquals(0, VisitorRules.owed(5_000L, 900_000L, 1_000L, 200L));
        assertTrue(VisitorRules.owed(0L, Long.MAX_VALUE / 2, Long.MAX_VALUE / 2, 0L) <= 64);
    }

    @Test
    @DisplayName("A guest makes only so many visits a day")
    void daily() {
        assertTrue(VisitorRules.mayVisit(2, VisitorRules.VISITS_A_DAY - 1, 2 * VisitorRules.DAY));
        assertFalse(VisitorRules.mayVisit(2, VisitorRules.VISITS_A_DAY, 2 * VisitorRules.DAY));
        assertTrue(VisitorRules.mayVisit(2, VisitorRules.VISITS_A_DAY, 3 * VisitorRules.DAY));
    }

    @Test
    @DisplayName("Happy guests raise fame, unhappy ones lower it, and it stays between 0 and 100")
    void fame() {
        assertTrue(VisitorRules.fameAfter(10, 90) > 10);
        assertTrue(VisitorRules.fameAfter(10, 5) < 10);
        assertEquals(0, VisitorRules.fameAfter(0, 0));
        assertEquals(VisitorRules.MAX_FAME, VisitorRules.fameAfter(VisitorRules.MAX_FAME, 100));
        assertTrue(VisitorRules.fameAfter(80, 100) - 80 < VisitorRules.fameAfter(20, 100) - 20);
    }

    @Test
    @DisplayName("New kinds come with fame")
    void kinds() {
        for (int roll = 0; roll < 200; roll++) {
            int at = roll;
            assertTrue(VisitorRules.kind(0, total -> at % total).fame() <= 0);
        }
        for (VisitorKind kind : VisitorKind.values()) {
            boolean seen = false;
            for (int roll = 0; roll < 400 && !seen; roll++) {
                int at = roll;
                seen = VisitorRules.kind(100, total -> at % total) == kind;
            }
            assertTrue(seen, kind.id());
        }
    }

    @Test
    @DisplayName("Only a happy guest asks to stay")
    void asks() {
        for (VisitorKind kind : VisitorKind.values()) {
            assertFalse(VisitorRules.asks(kind, VisitorRules.STAY_JOY - 1, 0));
            assertTrue(VisitorRules.asks(kind, VisitorRules.STAY_JOY, 0));
        }
    }

    @Test
    @DisplayName("A newcomer brings the trade the colony needs, well learned")
    void trades() {
        List<Identifier> all = List.of(SMITH, FARMER);
        assertEquals(FARMER, VisitorRules.trade(all, Map.of(SMITH, 1), all, total -> 0));
        assertEquals(SMITH, VisitorRules.trade(all, Map.of(SMITH, 1), List.of(SMITH), total -> 0));
        assertNull(VisitorRules.trade(List.of(), Map.of(), all, total -> 0));
        assertEquals(4, VisitorRules.skill(VisitorKind.ARTISAN, 5));
        assertEquals(3, VisitorRules.skill(VisitorKind.TRAVELLER, 5));
        assertEquals(1, VisitorRules.skill(VisitorKind.TRAVELLER, 1));
        assertEquals(0, VisitorRules.xpFor(1, 100));
        assertTrue(VisitorRules.xpFor(4, 100) > VisitorRules.xpFor(3, 100));
    }
}
