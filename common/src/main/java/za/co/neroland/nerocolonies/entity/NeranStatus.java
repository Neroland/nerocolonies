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
    /** A Fisher with a line in the water (since 1.0.0). */
    FISHING("≈"),
    /** A Builder or Mason putting back a damaged block of a colony building (since 1.0.0). */
    REPAIRING("✚"),
    /** On the way to learn, or beside somebody at work (since 2.0.0). */
    STUDYING("✎"),
    /** On a chair in the School; drawn sitting (since 2.0.0). */
    SEATED("✎"),
    /** A Teacher at the board (since 2.0.0). */
    TEACHING("✍"),
    /** Going indoors because the alarm bell rings (since 2.0.0). */
    SHELTERING("⌂"),
    /** A Guard going to its place on the wall (since 2.0.0). */
    ON_WALL("♜"),
    /** Shows somebody round the colony (since 2.0.0). */
    GUIDING("⚑");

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
