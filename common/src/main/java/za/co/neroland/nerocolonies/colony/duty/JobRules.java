package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;

/** The arithmetic of the jobs (since 1.15.0), free of the world so it can be unit-tested. */
public final class JobRules {

    /** Cycles the colony waits for the Neran before it does the job itself. */
    public static final int GRACE_CYCLES = 2;

    /** Cycles until a job that could not be done is tried again. */
    public static final int RETRY_CYCLES = 6;

    private JobRules() {
    }

    /** When a job is next due. */
    public static long next(long now, int cycles, boolean worked, int cycleTicks) {
        return now + (long) (worked ? cycles : Math.min(cycles, RETRY_CYCLES)) * Math.max(1, cycleTicks);
    }

    /** Whether the colony does a due job without a Neran. */
    public static boolean cycleSteps(long now, long next, int cycleTicks) {
        return now >= next + (long) GRACE_CYCLES * Math.max(1, cycleTicks);
    }

    /** All the jobs' morale together, never more than {@code cap}. */
    public static int mood(Collection<Integer> points, int cap) {
        return Math.max(0, Math.min(cap, points.stream().mapToInt(Integer::intValue).sum()));
    }

    /** Morale for a trophy count: the full points from 20 trophies on, and at least one for the first. */
    public static int trophyMorale(int trophies, int points) {
        return trophies <= 0 ? 0 : Math.max(Math.min(1, points), points * Math.min(20, trophies) / 20);
    }

    /** How many notices a hall of {@code level} puts up each day. */
    public static int notices(int level) {
        return 1 + Math.max(1, Math.min(3, level));
    }

    /** How many deliveries an embassy of {@code level} makes each day. */
    public static int deliveries(int level) {
        return Math.max(1, Math.min(3, level)) * 2;
    }

    /** {@code wanted} different places in a weighted list, the same for the same seed. */
    public static List<Integer> pick(List<Integer> weights, int wanted, long seed) {
        Random random = new Random(seed * 0x9E3779B97F4A7C15L);
        List<Integer> left = new ArrayList<>();
        for (int i = 0; i < weights.size(); i++) {
            left.add(i);
        }
        List<Integer> out = new ArrayList<>();
        while (out.size() < wanted && !left.isEmpty()) {
            int total = left.stream().mapToInt(i -> Math.max(1, weights.get(i))).sum();
            int roll = random.nextInt(total);
            for (int place = 0; place < left.size(); place++) {
                roll -= Math.max(1, weights.get(left.get(place)));
                if (roll < 0) {
                    out.add(left.remove(place));
                    break;
                }
            }
        }
        return out;
    }

    /**
     * Plays a knockout between players with the given practice and returns the winner's place. More practice wins
     * more often, but never for sure.
     */
    public static int champion(List<Integer> practice, java.util.function.DoubleSupplier luck) {
        List<Integer> round = new ArrayList<>();
        for (int i = 0; i < practice.size(); i++) {
            round.add(i);
        }
        while (round.size() > 1) {
            List<Integer> next = new ArrayList<>();
            for (int i = 0; i + 1 < round.size(); i += 2) {
                double a = 50.0D + Math.min(200, Math.max(0, practice.get(round.get(i))));
                double b = 50.0D + Math.min(200, Math.max(0, practice.get(round.get(i + 1))));
                next.add(luck.getAsDouble() < a / (a + b) ? round.get(i) : round.get(i + 1));
            }
            if (round.size() % 2 == 1) {
                next.add(round.get(round.size() - 1));
            }
            round = next;
        }
        return round.isEmpty() ? -1 : round.get(0);
    }
}
