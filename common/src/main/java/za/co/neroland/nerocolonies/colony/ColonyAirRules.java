package za.co.neroland.nerocolonies.colony;

import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Pure rules for the breathable air a Colony Oxygen Generator supplies to players (since 1.6.0), through
 * Neroland Core's {@code BreathableAir} contract. Nothing here touches a level, so a plain-JVM test reaches it.
 *
 * <p>A supply is named by the machine's position and nothing else: no player, no colony id.
 */
public final class ColonyAirRules {

    /** The largest radius Core accepts ({@code BreathableAir.MAX_RADIUS}). */
    public static final int MAX_RADIUS = 64;

    /** Supply strength: full pressure ({@code BreathableAir.MAX_PRESSURE}). */
    public static final int STRENGTH = 15;

    /**
     * How long one supply lasts, in ticks. Five registration cadences of 40 ticks: the provider fades a supply
     * over its life, so a refresh every 40 ticks keeps it at four fifths strength or more, and a generator that
     * stops refreshing (chunk unloaded, broken without notice) leaves no air behind for more than ten seconds.
     */
    public static final long DURATION_TICKS = 200L;

    /**
     * Oxygen a generator that feeds a colony keeps back for that colony's life support (mB). Air for players is
     * made only from what lies above this, so colony life support keeps priority.
     */
    public static final long COLONY_RESERVE_MB = 1_000L;

    /** Path prefix of every supply id. */
    public static final String SOURCE_PREFIX = "oxygen_generator/";

    private ColonyAirRules() {
    }

    /** The configured radius, clamped to 0 (off) .. {@link #MAX_RADIUS}. */
    public static int radius(int configured) {
        return Math.max(0, Math.min(MAX_RADIUS, configured));
    }

    /** The supply id's path for the generator at this packed position: lower-case hex, no player data. */
    public static String sourcePath(long packedPos) {
        return SOURCE_PREFIX + Long.toHexString(packedPos);
    }

    /** The supply id for the generator at this packed position, in NeroColonies' namespace. */
    public static Identifier sourceId(long packedPos) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, sourcePath(packedPos));
    }

    /**
     * Whether a generator supplies air this refresh.
     *
     * @param lifeSupportNeeded whether the dimension needs life support (no point supplying air elsewhere)
     * @param radius            the clamped radius; 0 turns air off
     * @param stored            oxygen in the tank (mB)
     * @param cost              oxygen one refresh burns (mB); 0 makes air free
     * @param feedsColony       whether the generator stands in a colony's claim (then it keeps
     *                          {@link #COLONY_RESERVE_MB} back)
     */
    public static boolean supplies(boolean lifeSupportNeeded, int radius, long stored, long cost,
            boolean feedsColony) {
        if (!lifeSupportNeeded || radius <= 0 || stored <= 0) {
            return false;
        }
        long reserve = feedsColony ? COLONY_RESERVE_MB : 0L;
        return stored - Math.max(0L, cost) >= reserve;
    }
}
