package za.co.neroland.nerocolonies.client;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.network.MachineViewPayload;

/**
 * The client's mirror of the tagged machine the player has open. Since 1.14.0. Written only by the server's view
 * payload, read only by its screen, kept in memory only.
 */
public final class ClientMachineView {

    /** One view, and the last answer with its own arrival time (nanoseconds). */
    private record Held(MachineViewPayload payload, String message, boolean good, long messageAt) {
    }

    @Nullable
    private static volatile Held held;

    private ClientMachineView() {
    }

    /** Replaces the mirror. Called on the client thread. */
    public static void accept(MachineViewPayload payload) {
        long now = System.nanoTime();
        Held old = held;
        boolean keep = payload.message().isEmpty() && old != null && old.payload.menu() == payload.menu();
        held = new Held(payload, keep ? old.message : payload.message(), keep ? old.good : payload.good(),
                keep ? old.messageAt : now);
    }

    public static void clear() {
        held = null;
    }

    /** The view of the open menu, or null until the first one arrives. */
    @Nullable
    public static MachineViewPayload get(int menu) {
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
