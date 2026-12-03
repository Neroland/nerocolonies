package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.List;

/**
 * The pure rules of the Fisher (see {@link FishWork}): which water is worth fishing, how long a cast takes
 * and what it brings in. Pure; unit-tested.
 *
 * <p>The catch is a small fixed table of the four vanilla fish, weighted like a plain rod's fish rolls
 * (cod most, tropical fish rarely), rather than the fishing loot table: no junk, no treasure, and the same
 * on every Minecraft line this mod supports.
 */
public final class FishingRules {

    /** One line of the catch table: an item path and its weight. */
    public record Catch(String item, int weight) {
    }

    /** What a cast brings in, by weight (the weights add up to {@value #TOTAL_WEIGHT}). */
    public static final List<Catch> CATCH = List.of(
            new Catch("cod", 60),
            new Catch("salmon", 25),
            new Catch("pufferfish", 13),
            new Catch("tropical_fish", 2));

    /** The sum of the catch weights. */
    public static final int TOTAL_WEIGHT = 100;

    /** The shortest and longest wait for a bite, in ticks (20 and 40 seconds). */
    public static final int WAIT_MIN = 400;
    public static final int WAIT_MAX = 800;

    /** Connected source water cells a fishing spot needs (a puddle is not fished). */
    public static final int MIN_WATER = 3;

    private FishingRules() {
    }

    /** The item path caught for a roll in {@code [0, TOTAL_WEIGHT)} (anything outside is clamped). */
    public static String catchFor(int roll) {
        int left = Math.max(0, Math.min(TOTAL_WEIGHT - 1, roll));
        for (Catch line : CATCH) {
            if (left < line.weight()) {
                return line.item();
            }
            left -= line.weight();
        }
        return CATCH.get(0).item();
    }

    /** The wait for the next bite for a roll in {@code [0, WAIT_MAX - WAIT_MIN]} (clamped). */
    public static int waitTicks(int roll) {
        return WAIT_MIN + Math.max(0, Math.min(WAIT_MAX - WAIT_MIN, roll));
    }

    /**
     * Whether a fish bites now: the cast began at {@code castAt}, has waited {@code wait} ticks, and the
     * clock has not run backwards (which simply starts the cast again).
     */
    public static boolean biteDue(long castAt, long now, int wait) {
        return now >= castAt && now - castAt >= wait;
    }

    /** Whether a body of connected source water is big enough to fish. */
    public static boolean enoughWater(int connected) {
        return connected >= MIN_WATER;
    }
}
