package za.co.neroland.nerocolonies.entity.ai.profession;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** When a gatherer walks its load to storage, and when it gives the walk up. */
class CarryRulesTest {

    @Test
    @DisplayName("nothing carried, nothing to walk")
    void empty() {
        assertFalse(CarryRules.deposit(0, false, true));
    }

    @Test
    @DisplayName("a load goes when the pocket is full, at 32 items, or when there is nothing else to do")
    void deposit() {
        assertFalse(CarryRules.deposit(5, true, false), "a small load, room left, work to do: keep gathering");
        assertTrue(CarryRules.deposit(5, false, false), "no room for the next drop");
        assertTrue(CarryRules.deposit(CarryRules.LOAD, true, false), "a full load");
        assertFalse(CarryRules.deposit(CarryRules.LOAD - 1, true, false));
        assertTrue(CarryRules.deposit(1, true, true), "the round is over");
        assertFalse(CarryRules.deposit(CarryRules.LOAD, true, false, CarryRules.CART_LOAD), "a handcart holds more");
        assertTrue(CarryRules.deposit(CarryRules.CART_LOAD, true, false, CarryRules.CART_LOAD));
    }

    @Test
    @DisplayName("a walk is given up when it times out, stalls, or the clock ran backwards")
    void giveUp() {
        assertFalse(CarryRules.giveUp(100L, 100L + CarryRules.TRIP_TIMEOUT, 0));
        assertTrue(CarryRules.giveUp(100L, 101L + CarryRules.TRIP_TIMEOUT, 0));
        assertFalse(CarryRules.giveUp(100L, 200L, CarryRules.MAX_TRIP_STALL));
        assertTrue(CarryRules.giveUp(100L, 200L, CarryRules.MAX_TRIP_STALL + 1));
        assertTrue(CarryRules.giveUp(500L, 100L, 0), "a clock that went back (a new world) ends the walk");
    }

    @Test
    @DisplayName("a Porter takes over a load of 16 or more goods that is not already on its way")
    void relieve() {
        assertTrue(CarryRules.relieve(CarryRules.RELIEVE_LOAD, true, false));
        assertFalse(CarryRules.relieve(CarryRules.RELIEVE_LOAD - 1, true, false), "a small load");
        assertFalse(CarryRules.relieve(40, false, false), "food or a tool for somebody, not goods");
        assertFalse(CarryRules.relieve(40, true, true), "already walking it in");
    }

    @Test
    @DisplayName("a Porter picks up only settled items in the claim, outside pens, away from players")
    void pickUp() {
        assertTrue(CarryRules.mayPickUp(CarryRules.PICKUP_AGE, true, false, false, false));
        assertFalse(CarryRules.mayPickUp(CarryRules.PICKUP_AGE - 1, true, false, false, false), "just dropped");
        assertFalse(CarryRules.mayPickUp(500, false, false, false, false), "outside the claim");
        assertFalse(CarryRules.mayPickUp(500, true, true, false, false), "the gallery sandbox");
        assertFalse(CarryRules.mayPickUp(500, true, false, true, false), "in an animal pen");
        assertFalse(CarryRules.mayPickUp(500, true, false, false, true), "a player is near it");
    }
}
