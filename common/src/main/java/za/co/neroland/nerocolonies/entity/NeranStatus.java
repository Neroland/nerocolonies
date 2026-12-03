package za.co.neroland.nerocolonies.entity;

/**
 * What a Neran is doing, shown as a small symbol above its head. Ordinal is synced: append only.
 */
public enum NeranStatus {
    NONE(""),
    WORKING("⚒"),
    HAULING("⇄"),
    NO_PATH("✕"),
    HUNGRY("♨"),
    NO_TOOL("❓"),
    SLEEPING("☾"),
    GUARDING("⚔"),
    SOCIAL("☺"),
    /** A Beastkeeper driving an animal into its pen. */
    HERDING("⇉"),
    /** A Fisher with a line in the water (since 0.16.0). */
    FISHING("≈"),
    /** A Builder or Mason putting back a damaged block of a colony building (since 0.17.0). */
    REPAIRING("✚");

    private final String symbol;

    NeranStatus(String symbol) {
        this.symbol = symbol;
    }

    /** The symbol drawn before the Neran's name, or empty. */
    public String symbol() {
        return this.symbol;
    }

    public static NeranStatus byOrdinal(int ordinal) {
        NeranStatus[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : NONE;
    }
}
