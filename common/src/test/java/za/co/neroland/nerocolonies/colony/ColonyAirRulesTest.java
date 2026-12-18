package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerolandcore.oxygen.BreathableAir;

/** The breathable air a Colony Oxygen Generator supplies to players: its id, radius and when it runs. */
class ColonyAirRulesTest {

    @Test
    @DisplayName("the supply id names the machine's position in lower-case hex and nothing else")
    void sourcePath() {
        assertEquals("oxygen_generator/0", ColonyAirRules.sourcePath(0L));
        assertEquals("oxygen_generator/ff", ColonyAirRules.sourcePath(255L));
        String negative = ColonyAirRules.sourcePath(-1L);
        assertEquals("oxygen_generator/ffffffffffffffff", negative);
        assertTrue(negative.matches("[a-z0-9_/]+"), "a valid identifier path");
    }

    @Test
    @DisplayName("the radius is clamped to Core's bounds, 0 turns air off")
    void radius() {
        assertEquals(0, ColonyAirRules.radius(-5));
        assertEquals(0, ColonyAirRules.radius(0));
        assertEquals(16, ColonyAirRules.radius(16));
        assertEquals(64, ColonyAirRules.radius(500));
        assertEquals(BreathableAir.MAX_RADIUS, ColonyAirRules.MAX_RADIUS);
    }

    @Test
    @DisplayName("strength and lifetime sit inside Core's supply bounds and outlast a refresh")
    void bounds() {
        assertEquals(BreathableAir.MAX_PRESSURE, ColonyAirRules.STRENGTH);
        assertTrue(ColonyAirRules.DURATION_TICKS <= BreathableAir.MAX_DURATION_TICKS);
        // Faded linearly over its life, a supply refreshed every 40 ticks stays breathable.
        long left = ColonyAirRules.DURATION_TICKS - 40L;
        assertTrue(ColonyAirRules.STRENGTH * left / ColonyAirRules.DURATION_TICKS
                >= BreathableAir.BREATHABLE_PRESSURE);
    }

    @Test
    @DisplayName("no air where life support is not needed, with radius 0, or from an empty tank")
    void off() {
        assertFalse(ColonyAirRules.supplies(false, 16, 10_000, 40, false));
        assertFalse(ColonyAirRules.supplies(true, 0, 10_000, 40, false));
        assertFalse(ColonyAirRules.supplies(true, 16, 0, 0, false));
    }

    @Test
    @DisplayName("a lone generator spends down to its last refresh")
    void lone() {
        assertTrue(ColonyAirRules.supplies(true, 16, 40, 40, false));
        assertFalse(ColonyAirRules.supplies(true, 16, 39, 40, false));
        assertTrue(ColonyAirRules.supplies(true, 16, 1, 0, false), "free air needs only some oxygen");
    }

    @Test
    @DisplayName("a colony's generator keeps the reserve for life support")
    void colonyFirst() {
        long reserve = ColonyAirRules.COLONY_RESERVE_MB;
        assertTrue(ColonyAirRules.supplies(true, 16, reserve + 40, 40, true));
        assertFalse(ColonyAirRules.supplies(true, 16, reserve + 39, 40, true));
        assertFalse(ColonyAirRules.supplies(true, 16, reserve - 1, 0, true));
    }
}
