package za.co.neroland.nerocolonies.colony.visitors;

import java.util.Locale;

/** How a visitor comes and goes (since 2.0.0). Saved by {@link #id()}; the order is sent, so add at the end. */
public enum VisitorWay {
    FOOT, CART, TRAM, CARRIER;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String key() {
        return "visitor.nerocolonies.way." + id();
    }

    public static VisitorWay byId(String id) {
        for (VisitorWay way : values()) {
            if (way.id().equals(id)) {
                return way;
            }
        }
        return FOOT;
    }
}
