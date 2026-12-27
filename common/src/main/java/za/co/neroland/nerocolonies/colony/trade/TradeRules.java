package za.co.neroland.nerocolonies.colony.trade;

/**
 * The arithmetic of trade lanes (since 1.10.0), kept free of the world so it can be unit-tested: how much a
 * Trade Dock level can do, how much of an order to send, what a load costs and how long a caravan walks.
 */
public final class TradeRules {

    /** Orders one lane may hold. */
    public static final int MAX_ORDERS = 8;

    /** Most items one order may keep at the other colony. */
    public static final int MAX_KEEP = 9999;

    /** Highest price per item, in credits. */
    public static final long MAX_PRICE = 1_000_000L;

    /** Loads of one lane that may be on their way at the same time. */
    public static final int MAX_UNDER_WAY = 2;

    /** The shortest time a caravan takes, in ticks. */
    public static final long MIN_WALK_TICKS = 400L;

    private TradeRules() {
    }

    /** Lanes a dock of {@code level} may run, at most {@code cap}. */
    public static int lanes(int level, int cap) {
        int own = level <= 0 ? 0 : level == 1 ? 1 : level == 2 ? 2 : 4;
        return Math.min(own, Math.max(0, cap));
    }

    /** Stacks one load may hold when it leaves a dock of {@code level}. */
    public static int stacks(int level) {
        return level <= 0 ? 0 : level == 1 ? 4 : level == 2 ? 8 : 16;
    }

    /** Nerans one expedition may take from a dock of {@code level}. */
    public static int party(int level) {
        return level <= 0 ? 0 : level == 1 ? 2 : level == 2 ? 3 : 5;
    }

    /**
     * How many of one item to load now.
     *
     * @param keep    what the order keeps at the other colony
     * @param there   what the other colony has, its dock included
     * @param coming  what is already loaded or on its way
     * @param here    what the sender has in storage
     * @param reserve what the sender never goes below
     */
    public static int amount(int keep, int there, int coming, int here, int reserve) {
        long missing = (long) keep - Math.max(0, there) - Math.max(0, coming);
        long spare = (long) here - Math.max(0, reserve);
        return (int) Math.max(0L, Math.min(missing, spare));
    }

    /** What a load costs, or -1 when the lane has to wait because the buyer pays less than is asked. */
    public static long price(long ask, long bid, int items, boolean sameOwner, boolean moneyExists) {
        if (sameOwner || !moneyExists || ask <= 0L) {
            return 0L;
        }
        return bid < ask ? -1L : Math.min(ask, MAX_PRICE) * Math.max(0, items);
    }

    /** Ticks a caravan needs for {@code distance} blocks. Bad weather makes the road slower, never dangerous. */
    public static long walkTicks(double distance, double blocksPerSecond, boolean rain, boolean thunder) {
        double ticks = distance / Math.max(0.1D, blocksPerSecond) * 20.0D;
        double weather = thunder ? 1.5D : rain ? 1.2D : 1.0D;
        return Math.max(MIN_WALK_TICKS, Math.round(ticks * weather));
    }

    /** The look of the dock, 0 (empty) to 3 (full), for {@code stacks} on a dock that takes {@code cap}. */
    public static int pile(int stacks, int cap) {
        return stacks <= 0 || cap <= 0 ? 0 : Math.min(3, (stacks * 3 + cap - 1) / cap);
    }
}
