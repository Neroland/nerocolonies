package za.co.neroland.nerocolonies.entity.ai.profession;

/**
 * When a gatherer carrying goods on foot (a Miner, Farmer or Forester, see {@link GoodsWork}) stops
 * gathering and walks its load to a Storage Crate or Colony Depot. Pure; unit-tested.
 */
final class CarryRules {

    /** A load of this many items (its own tool not counted) is walked to storage. */
    static final int LOAD = 32;

    /** A walk to storage taking longer than this (ticks) is given up and the load stored directly. */
    static final long TRIP_TIMEOUT = 2400L;

    /** Working calls a walk may go without the Neran moving before it is given up. */
    static final int MAX_TRIP_STALL = 20;

    private CarryRules() {
    }

    /**
     * Whether to walk the load to storage now.
     *
     * @param carried    items carried, not counting the Neran's own tool
     * @param fitsNext   whether the carry inventory has room for another drop (a free slot)
     * @param roundOver  whether the Neran has nothing else to do this call
     */
    static boolean deposit(int carried, boolean fitsNext, boolean roundOver) {
        if (carried <= 0) {
            return false;
        }
        return !fitsNext || carried >= LOAD || roundOver;
    }

    /** Whether a walk to storage has gone on too long or got nowhere, so the load is stored directly. */
    static boolean giveUp(long startedAt, long now, int stall) {
        return now < startedAt || now - startedAt > TRIP_TIMEOUT || stall > MAX_TRIP_STALL;
    }
}
