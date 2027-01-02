package za.co.neroland.nerocolonies.colony.school;

import java.util.Map;

import org.jetbrains.annotations.Nullable;

/**
 * The numbers of the School (since 2.0.0), with nothing of the world in them: when a lesson or a visit is due,
 * which talent a child grows up with, how fast somebody learns and when they become a master. Unit-tested.
 */
public final class SchoolRules {

    /** The morning: children and learners sit in class. */
    public static final long LESSON_START = 500L;
    public static final long LESSON_END = 6_000L;
    /** The early afternoon: children visit somebody at work. */
    public static final long VISIT_START = 7_000L;
    public static final long VISIT_END = 10_000L;
    private static final long DAY = 24_000L;
    /** The least time between two lessons, for a world whose clock stands still. */
    static final long LEAST_GAP = 6_000L;

    /** How long a pupil sits in class, and a visitor stands and watches, before it counts. */
    public static final int LESSON_TICKS = 600;
    public static final int VISIT_TICKS = 240;

    /** What a day's lesson and a visit add to a child's leaning towards a trade. */
    public static final int LESSON_LEAN = 2;
    public static final int VISIT_LEAN = 3;

    /** Experience in the chosen trade that one lesson gives a grown-up learner. */
    public static final int LESSON_XP = 40;
    /** Lessons alone carry somebody this far: the rest is learned at work. */
    public static final int LESSON_XP_MOST = 300;

    /** Percent added to experience: in the trade of one's talent, beside an experienced Neran, beside a master. */
    public static final int TALENT_PERCENT = 50;
    public static final int MENTOR_PERCENT = 100;
    public static final int MASTER_PERCENT = 200;

    /** How much further a mentor has to be than who learns from them, and how many learn from one. */
    public static final int MENTOR_LEAD = 2;
    public static final int APPRENTICES = 2;
    public static final int MASTER_APPRENTICES = 3;

    /** The level of the School from which somebody can become a master. */
    public static final int MASTER_SCHOOL = 2;

    private SchoolRules() {
    }

    /** What a school day asks for at an hour of the clock. */
    public enum Hour {
        LESSON, VISIT, FREE
    }

    public static Hour hour(long clock) {
        long t = Math.floorMod(clock, DAY);
        if (t >= LESSON_START && t < LESSON_END) {
            return Hour.LESSON;
        }
        return t >= VISIT_START && t < VISIT_END ? Hour.VISIT : Hour.FREE;
    }

    /** Whether today's is still to come: nothing since this morning's first light. */
    public static boolean due(long clock, long now, long last) {
        return now - last >= Math.max(Math.floorMod(clock, DAY), LEAST_GAP);
    }

    /** Whether the colony cycle counts the day's lesson for somebody who did not get to class. */
    public static boolean lessonMissed(long clock, long now, long last) {
        return Math.floorMod(clock, DAY) >= LESSON_END && due(clock, now, last);
    }

    /** The same for the afternoon's visit. */
    public static boolean visitMissed(long clock, long now, long last) {
        return Math.floorMod(clock, DAY) >= VISIT_END && due(clock, now, last);
    }

    /**
     * The trade a child grew up leaning towards most; the first by id when two are equal, null when nothing ever
     * caught its eye.
     */
    @Nullable
    public static <T extends Comparable<? super T>> T talent(Map<T, Integer> lean) {
        T best = null;
        int most = 0;
        for (Map.Entry<T, Integer> entry : lean.entrySet()) {
            int points = entry.getValue();
            if (points > most || (points == most && best != null && entry.getKey().compareTo(best) < 0)) {
                best = entry.getKey();
                most = points;
            }
        }
        return best;
    }

    /** What somebody learns, in percent of the usual. */
    public static int pace(boolean talent, boolean mentor, boolean master) {
        return 100 + (talent ? TALENT_PERCENT : 0) + (mentor ? (master ? MASTER_PERCENT : MENTOR_PERCENT) : 0);
    }

    /** Whole points out of {@code points} at a pace in percent; {@code roll} (0 to 99) decides about the rest. */
    public static int points(int points, int percent, int roll) {
        long hundredths = (long) points * percent;
        return (int) (hundredths / 100L) + (roll < hundredths % 100L ? 1 : 0);
    }

    /** Whether somebody of {@code mentor} level has something to teach somebody of {@code level}. */
    public static boolean canTeach(int mentor, boolean master, int level) {
        return mentor >= level + MENTOR_LEAD || (master && mentor > level);
    }

    /** The experience at which somebody is a master: the top level's, times the setting. */
    public static int masterXp(int topLevelXp, int percent) {
        return (int) Math.min(Integer.MAX_VALUE, (long) Math.max(1, topLevelXp) * Math.max(100, percent) / 100L);
    }

    /** How far on the way to a goal, from 0 to 100. */
    public static int percent(int from, int have, int goal) {
        return goal <= from ? 100 : (int) Math.max(0L, Math.min(100L, (long) (have - from) * 100L / (goal - from)));
    }

    /** What a lesson adds to what a learner knows of a trade already. */
    public static int studied(int known) {
        return known >= LESSON_XP_MOST ? known : Math.min(LESSON_XP_MOST, known + LESSON_XP);
    }

    /** How long a signed item lasts. */
    public static int signedDurability(int plain, int percent) {
        return (int) Math.min(Integer.MAX_VALUE, plain + (long) plain * Math.max(0, percent) / 100L);
    }
}
