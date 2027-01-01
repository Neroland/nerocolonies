package za.co.neroland.nerocolonies.colony.visitors;

import java.util.Locale;

import org.jetbrains.annotations.Nullable;

/**
 * The kinds of visitor (since 2.0.0). A more famous colony sees more of them. Saved by {@link #id()}; the order is
 * sent, so add at the end.
 */
public enum VisitorKind {
    /** Anybody on the road. */
    TRAVELLER(0, 10, 100, 25),
    /** Leaves twice the coins. */
    MERCHANT(15, 5, 200, 15),
    /** Shares what it knows with a Neran. */
    SCHOLAR(30, 4, 100, 30),
    /** Good with its hands, and the one most likely to ask to stay. */
    ARTISAN(50, 3, 120, 60);

    private final int fame;
    private final int weight;
    private final int purse;
    private final int stays;

    VisitorKind(int fame, int weight, int purse, int stays) {
        this.fame = fame;
        this.weight = weight;
        this.purse = purse;
        this.stays = stays;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String key() {
        return "visitor.nerocolonies.kind." + id();
    }

    /** The fame that brings this kind. */
    public int fame() {
        return this.fame;
    }

    /** How often it comes, next to the other kinds. */
    int weight() {
        return this.weight;
    }

    /** What it leaves for a visit, in percent. */
    int purse() {
        return this.purse;
    }

    /** The chance that a happy one asks to stay, in percent. */
    int stays() {
        return this.stays;
    }

    @Nullable
    public static VisitorKind byId(String id) {
        for (VisitorKind kind : values()) {
            if (kind.id().equals(id)) {
                return kind;
            }
        }
        return null;
    }

    public static VisitorKind byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < values().length ? values()[ordinal] : TRAVELLER;
    }
}
