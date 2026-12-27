package za.co.neroland.nerocolonies.colony.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The arithmetic of lanes, loads, prices, caravans and expeditions. */
class TradeRulesTest {

    @Test
    void aBetterDockDoesMore() {
        for (int level = 1; level <= 3; level++) {
            assertTrue(TradeRules.lanes(level, 4) > TradeRules.lanes(level - 1, 4));
            assertTrue(TradeRules.stacks(level) > TradeRules.stacks(level - 1));
            assertTrue(TradeRules.party(level) > TradeRules.party(level - 1));
        }
        assertEquals(2, TradeRules.lanes(3, 2), "the server's limit wins");
        assertEquals(0, TradeRules.lanes(3, 0));
    }

    @Test
    void aLoadFillsTheGapAndKeepsTheReserve() {
        assertEquals(64, TradeRules.amount(64, 0, 0, 500, 64));
        assertEquals(14, TradeRules.amount(64, 30, 20, 500, 64), "what is there and what is coming count");
        assertEquals(6, TradeRules.amount(64, 0, 0, 70, 64), "the sender keeps its reserve");
        assertEquals(0, TradeRules.amount(64, 0, 0, 40, 64));
        assertEquals(0, TradeRules.amount(64, 100, 0, 500, 0), "never a negative load");
        assertEquals(0, TradeRules.amount(64, Integer.MAX_VALUE, Integer.MAX_VALUE, 500, 0));
    }

    @Test
    void moneyOnlyChangesHandsWhenBothAgree() {
        assertEquals(0L, TradeRules.price(5, 5, 64, true, true), "one owner pays nothing");
        assertEquals(0L, TradeRules.price(5, 5, 64, false, false), "no money, no price");
        assertEquals(0L, TradeRules.price(0, 5, 64, false, true));
        assertEquals(-1L, TradeRules.price(5, 4, 64, false, true), "the buyer pays less than is asked");
        assertEquals(320L, TradeRules.price(5, 9, 64, false, true), "the asked price, not the highest offer");
    }

    @Test
    void weatherOnlySlowsACaravan() {
        long dry = TradeRules.walkTicks(1000, 4, false, false);
        assertEquals(5000L, dry);
        assertTrue(TradeRules.walkTicks(1000, 4, true, false) > dry);
        assertTrue(TradeRules.walkTicks(1000, 4, true, true) > TradeRules.walkTicks(1000, 4, true, false));
        assertEquals(TradeRules.MIN_WALK_TICKS, TradeRules.walkTicks(3, 4, false, false));
    }

    @Test
    void theDockLooksFullerAsItFills() {
        for (int level = 1; level <= 3; level++) {
            int cap = TradeRules.stacks(level);
            int last = 0;
            assertEquals(0, TradeRules.pile(0, cap));
            for (int stacks = 1; stacks <= cap; stacks++) {
                int now = TradeRules.pile(stacks, cap);
                assertTrue(now >= last && now >= 1 && now <= 3);
                last = now;
            }
            assertEquals(3, last, "level " + level);
        }
    }

    @Test
    void anExpeditionNeverEmptiesTheColony() {
        assertEquals(5, ExpeditionRules.largestParty(3, 20, 20));
        assertEquals(3, ExpeditionRules.largestParty(3, 5, 5), "two always stay home");
        assertEquals(0, ExpeditionRules.largestParty(3, 3, 3), "one alone never goes");
        assertEquals(0, ExpeditionRules.largestParty(0, 20, 20));
    }

    @Test
    void toolsWearButNeverBreak() {
        assertEquals(25, ExpeditionRules.wear(0, 250));
        assertEquals(249, ExpeditionRules.wear(240, 250));
        assertEquals(0, ExpeditionRules.wear(0, 0), "a compass does not wear");
    }

    @Test
    void biggerPartiesFindMore() {
        for (ExpeditionKind kind : ExpeditionKind.values()) {
            assertTrue(ExpeditionRules.rareChance(kind, 5) > ExpeditionRules.rareChance(kind, 2));
            assertTrue(ExpeditionRules.rareChance(kind, 99) <= 0.75D);
            assertEquals(kind.ticks(), ExpeditionRules.length(kind, 100));
            assertEquals(kind, ExpeditionKind.byId(kind.id()));
        }
    }
}
