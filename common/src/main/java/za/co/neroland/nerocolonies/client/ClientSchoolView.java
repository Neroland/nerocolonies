package za.co.neroland.nerocolonies.client;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.network.SchoolViewPayload;

/**
 * The client's mirror of the School Board the player has open (since 2.0.0). Written only by the server's view payload,
 * read only by the board's screen, kept in memory only.
 */
public final class ClientSchoolView {

    /** One view and the last answer. */
    private record Held(SchoolViewPayload payload, String message, boolean good, long messageAt) {
    }

    @Nullable
    private static volatile Held held;

    private ClientSchoolView() {
    }

    /** Replaces the mirror. Called on the client thread. */
    public static void accept(SchoolViewPayload payload) {
        Held old = held;
        boolean keep = payload.message().isEmpty() && old != null && old.payload.menu() == payload.menu();
        held = keep ? new Held(payload, old.message, old.good, old.messageAt)
                : new Held(payload, payload.message(), payload.good(), System.nanoTime());
    }

    public static void clear() {
        held = null;
    }

    /** The view of the open menu, or null until the first one arrives. */
    @Nullable
    public static SchoolViewPayload get(int menu) {
        Held now = held;
        return now != null && now.payload.menu() == menu ? now.payload : null;
    }

    /** The language key of the last answer, or empty once it is older than a few seconds. */
    public static String message() {
        Held now = held;
        return now == null || System.nanoTime() - now.messageAt > 7_000_000_000L ? "" : now.message;
    }

    public static boolean messageGood() {
        Held now = held;
        return now != null && now.good;
    }
}
