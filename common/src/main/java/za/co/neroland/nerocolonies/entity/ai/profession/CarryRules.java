package za.co.neroland.nerocolonies.entity.ai.profession;

/**
 * When a gatherer carrying goods on foot (a Miner, Farmer or Forester, see {@link GoodsWork}) stops
 * gathering and walks its load to a Storage Crate or Colony Depot, and what a Porter may pick up or take
 * over (see {@link PorterWork}). Pure; unit-tested.
 */
final class CarryRules {

    /** A load of this many items (its own tool not counted) is walked to storage. */
    static final int LOAD = 32;

    /** The same for a Porter with a handcart, and how many stacks it loads for a Trade Dock (since 2.0.0). */
    static final int CART_LOAD = 128;
    static final int CART_STACKS = 4;

    /** A walk to storage taking longer than this (ticks) is given up and the load stored directly. */
    static final long TRIP_TIMEOUT = 2400L;

    /** Working calls a walk may go without the Neran moving before it is given up. */
    static final int MAX_TRIP_STALL = 20;

    /** A gatherer carrying at least this many items (its tool not counted) hands its load to a Porter. */
    static final int RELIEVE_LOAD = 16;

    /** A loose item must have lain this long (ticks, five seconds) before a Porter picks it up. */
    static final int PICKUP_AGE = 100;

    /** A Porter leaves a loose item alone while a player stands within this many blocks of it. */
    static final int PLAYER_CLEARANCE = 4;

    private CarryRules() {
    }

    /**
     * Whether a gatherer's load is taken over by a Porter: it carries goods on foot (not food or a tool for
     * somebody), is not already walking them in, and carries at least {@value #RELIEVE_LOAD} items.
     */
    static boolean relieve(int carried, boolean goodsOnly, boolean walking) {
        return goodsOnly && !walking && carried >= RELIEVE_LOAD;
    }

    /**
     * Whether a Porter may pick up a loose item: it has lain {@value #PICKUP_AGE} ticks, lies inside the
     * claim, the colony is not the gallery sandbox, it is not inside an animal pen (the pen's workers gather
     * there), and no player stands within {@value #PLAYER_CLEARANCE} blocks of it (what a player just dropped
     * stays theirs to pick up).
     *
     * @param age the item's age in ticks
     */
    static boolean mayPickUp(int age, boolean inClaim, boolean sandbox, boolean inPen, boolean playerNear) {
        return age >= PICKUP_AGE && inClaim && !sandbox && !inPen && !playerNear;
    }

    /**
     * Whether to walk the load to storage now.
     *
     * @param carried    items carried, not counting the Neran's own tool
     * @param fitsNext   whether the carry inventory has room for another drop (a free slot)
     * @param roundOver  whether the Neran has nothing else to do this call
     */
    static boolean deposit(int carried, boolean fitsNext, boolean roundOver) {
        return deposit(carried, fitsNext, roundOver, LOAD);
    }

    /** As above, for somebody who carries up to {@code load} items. */
    static boolean deposit(int carried, boolean fitsNext, boolean roundOver, int load) {
        if (carried <= 0) {
            return false;
        }
        return !fitsNext || carried >= load || roundOver;
    }

    /** Whether a walk to storage has gone on too long or got nowhere, so the load is stored directly. */
    static boolean giveUp(long startedAt, long now, int stall) {
        return now < startedAt || now - startedAt > TRIP_TIMEOUT || stall > MAX_TRIP_STALL;
    }
}
