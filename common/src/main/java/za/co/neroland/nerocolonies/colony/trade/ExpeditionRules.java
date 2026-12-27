package za.co.neroland.nerocolonies.colony.trade;

/** The arithmetic of expeditions (since 1.10.0), free of the world so it can be unit-tested. */
public final class ExpeditionRules {

    /** The smallest party. */
    public static final int MIN_PARTY = 2;

    /** Grown-ups who always stay home. */
    public static final int STAY_HOME = 2;

    /** Experience every member earns in its trade. */
    public static final int XP = 20;

    private ExpeditionRules() {
    }

    /** The largest party that can leave now: what the dock can equip and what home can spare, 0 when too few. */
    public static int largestParty(int dockLevel, int adultsHome, int fit) {
        int party = Math.min(TradeRules.party(dockLevel), Math.min(adultsHome - STAY_HOME, fit));
        return party < MIN_PARTY ? 0 : party;
    }

    /** How long the trip takes, in ticks. */
    public static long length(ExpeditionKind kind, int percent) {
        return Math.max(200L, kind.ticks() * Math.max(1, percent) / 100L);
    }

    /** The chance of one rare find: a bigger party looks in more places. */
    public static double rareChance(ExpeditionKind kind, int party) {
        double each = kind == ExpeditionKind.SURVEY ? 0.15D : 0.05D;
        return Math.min(0.75D, each * Math.max(0, party));
    }

    /** The damage a tool comes home with: a tenth of its life per trip, but it never breaks away from home. */
    public static int wear(int damage, int maxDamage) {
        return maxDamage <= 0 ? damage : Math.min(maxDamage - 1, damage + Math.max(1, maxDamage / 10));
    }
}
