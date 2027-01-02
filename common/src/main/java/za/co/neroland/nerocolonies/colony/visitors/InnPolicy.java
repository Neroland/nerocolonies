package za.co.neroland.nerocolonies.colony.visitors;

import java.util.Locale;

import org.jetbrains.annotations.Nullable;

/** What happens when a visitor asks to stay for good (since 2.0.0). Saved by {@link #id()}. */
public enum InnPolicy {
    /** The Owner or a Chief says yes or no. */
    ASK,
    /** Whoever asks may stay when there is a free bed. */
    OPEN,
    /** Nobody asks. */
    CLOSED;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String key() {
        return "gui.nerocolonies.inn.policy." + id();
    }

    public InnPolicy next() {
        return values()[(ordinal() + 1) % values().length];
    }

    @Nullable
    public static InnPolicy byId(String id) {
        for (InnPolicy policy : values()) {
            if (policy.id().equals(id)) {
                return policy;
            }
        }
        return null;
    }
}
