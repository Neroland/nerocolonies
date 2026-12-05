package za.co.neroland.nerocolonies.entity;

/**
 * When a Neran's cached colony record is stale. Pure, so the sentinel a fresh entity starts with
 * can be tested without a world.
 *
 * <p>The cache starts at {@link #UNSEEN}. Subtracting a game time from {@link Long#MIN_VALUE}
 * overflows to a negative elapsed time, which is not "older than the interval", so a check written
 * as {@code now - cachedAt >= interval} never refreshes that sentinel and the colony stays null.
 */
public final class ColonyLookup {

    /** No lookup has run yet. */
    public static final long UNSEEN = Long.MIN_VALUE;

    /** How many game ticks a successful lookup may be reused. */
    public static final int CACHE_TICKS = 20;

    private ColonyLookup() {
    }

    /**
     * Whether the record saved at {@code cachedAt} should be read again at {@code now}.
     * {@link #UNSEEN} is always due. A clock that moved backwards is due as well.
     */
    public static boolean due(long cachedAt, long now, int interval) {
        if (cachedAt == UNSEEN || now < cachedAt) {
            return true;
        }
        int span = Math.max(1, interval);
        return now - cachedAt >= span;
    }
}
