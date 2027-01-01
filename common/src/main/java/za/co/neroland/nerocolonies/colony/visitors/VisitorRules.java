package za.co.neroland.nerocolonies.colony.visitors;

import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/** The numbers of the Inn and its visitors (since 2.0.0). Pure: no world, no store. */
public final class VisitorRules {

    public static final int MAX_FAME = 100;
    public static final int MAX_JOY = 100;
    public static final long DAY = 24_000L;
    /** Visits one guest makes in one day, whoever counts them. */
    public static final int VISITS_A_DAY = 4;
    /** From the start of one visit to the next. */
    public static final long VISIT_EVERY = 3_000L;
    /** How long after its time a visit is left for the visitor to make before the colony cycle counts it. */
    public static final long GRACE_WALKING = 2_400L;
    public static final long GRACE_AWAY = 200L;
    /** The joy a visitor needs before it thinks of staying. */
    public static final int STAY_JOY = 70;
    /** How long a visitor waits for an answer. */
    public static final long WAITS = 2L * DAY;
    /** A bell that rings this long sends visitors home. */
    public static final long BELL_TOO_LONG = 2_400L;
    /** What one parcel of goods is worth. */
    public static final int PARCEL = 24;
    /** The most unpaid coins the Inn remembers. */
    public static final int MAX_TILL = 2_000;
    /** Joy of a walk round a colony that has nothing else to see. */
    public static final int STROLL_JOY = 2;

    private static final int FRIGHT = 8;
    private static final int[] ROOM = {0, 3, 5, 8};

    private VisitorRules() {
    }

    /** How many guests an Inn of a level takes. */
    public static int room(int innLevel) {
        return ROOM[Math.clamp(innLevel, 0, ROOM.length - 1)];
    }

    /** Ticks between two arrivals: {@code base} at no fame, a third of it at full fame. */
    public static long arrivalGap(int base, int fame) {
        return Math.max(600L, base - (long) base * 2L * Math.clamp(fame, 0, MAX_FAME) / (3L * MAX_FAME));
    }

    /** How long a visitor stays: two or three days. */
    public static long stay(int roll) {
        return (2L + Math.floorMod(roll, 2)) * DAY;
    }

    /** The joy a visitor comes with: a cheerful colony starts well. */
    public static int firstJoy(int morale) {
        return Math.clamp(30 + Math.clamp(morale, 0, 100) / 5, 0, MAX_JOY);
    }

    /** The joy of one visit: better buildings please more, a place seen before pleases half as much. */
    public static int joy(int base, int level, boolean liked, boolean seenBefore, boolean host) {
        int joy = base + Math.max(0, level - 1) * 2 + (liked ? 3 : 0);
        return (seenBefore ? Math.max(1, joy / 2) : joy) + (host ? 2 : 0);
    }

    /** The coins of one visit, cut to what is left of the day's budget. */
    public static int coins(int base, int level, int purse, int left) {
        long coins = (long) base * (1 + Math.max(1, level)) / 2L * purse / 100L;
        return (int) Math.clamp(coins, 0L, Math.max(0, left));
    }

    /** What the night costs, per guest. */
    public static int nightly(int innLevel) {
        return 2 + 2 * Math.clamp(innLevel, 1, 3);
    }

    public static int frightened(int joy) {
        return Math.max(0, joy - FRIGHT);
    }

    /** What a guest's stay does to the colony's fame. */
    public static int fameChange(int joy) {
        return Math.clamp((joy - 40) / 15, -2, 4);
    }

    /** Fame wears off a little when it is high, so a famous colony has to keep pleasing its guests. */
    public static int fameAfter(int fame, int joy) {
        int change = fameChange(joy);
        if (change > 1 && fame >= 75) {
            change--;
        }
        return Math.clamp(fame + change, 0, MAX_FAME);
    }

    /** Whether a happy guest asks to stay for good. */
    public static boolean asks(VisitorKind kind, int joy, int roll) {
        return joy >= STAY_JOY && Math.floorMod(roll, 100) < kind.stays() + (joy - STAY_JOY) / 2;
    }

    /** One of the kinds a colony of this fame sees. */
    public static VisitorKind kind(int fame, IntUnaryOperator random) {
        int total = 0;
        for (VisitorKind kind : VisitorKind.values()) {
            total += kind.fame() <= fame ? kind.weight() : 0;
        }
        int roll = random.applyAsInt(total);
        for (VisitorKind kind : VisitorKind.values()) {
            if (kind.fame() <= fame && (roll -= kind.weight()) < 0) {
                return kind;
            }
        }
        return VisitorKind.TRAVELLER;
    }

    /**
     * How many visits a guest has made by now that nobody has counted: one for each {@link #VISIT_EVERY} since the
     * first one due, not before {@code grace} has passed and not after the stay.
     */
    public static int owed(long due, long now, long leaves, long grace) {
        long until = Math.min(now - grace, leaves);
        return until < due ? 0 : (int) Math.min(64L, 1L + (until - due) / VISIT_EVERY);
    }

    /** Whether a visit at {@code when} is within what one guest does in a day. */
    public static boolean mayVisit(long day, int onThatDay, long when) {
        return when / DAY != day || onThatDay < VISITS_A_DAY;
    }

    /** What a guest would pick: how much it is worth to them now. Places not seen yet come first. */
    public static int pull(int joy, boolean liked, boolean seenBefore) {
        return Math.max(1, (joy + (liked ? 4 : 0)) * (seenBefore ? 1 : 4));
    }

    /**
     * The trade a guest brings: one the colony has work for and too few hands, and that fewest Nerans know.
     *
     * @param workers how many Nerans each trade has; a trade missing here has none
     * @param open    trades the colony has a workplace for
     */
    @Nullable
    public static Identifier trade(List<Identifier> all, Map<Identifier, Integer> workers, List<Identifier> open,
            IntUnaryOperator random) {
        List<Identifier> best = List.of();
        int fewest = Integer.MAX_VALUE;
        for (boolean withWork : new boolean[] {true, false}) {
            for (Identifier trade : all) {
                if (withWork && !open.contains(trade)) {
                    continue;
                }
                int count = workers.getOrDefault(trade, 0);
                if (count < fewest) {
                    fewest = count;
                    best = new java.util.ArrayList<>();
                }
                if (count == fewest) {
                    best.add(trade);
                }
            }
            if (!best.isEmpty()) {
                return best.get(random.applyAsInt(best.size()));
            }
        }
        return null;
    }

    /** The level a newcomer has in its trade: two below the top, an artisan one below it. */
    public static int skill(VisitorKind kind, int maxLevel) {
        return Math.clamp(maxLevel - (kind == VisitorKind.ARTISAN ? 1 : 2), 1, Math.max(1, maxLevel));
    }

    /** The experience at which a trade's level starts. */
    public static int xpFor(int level, int xpPerLevel) {
        return xpPerLevel * level * (level - 1) / 2;
    }
}
