package za.co.neroland.nerocolonies.client;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.network.DesignCodePayload;
import za.co.neroland.nerocolonies.network.DesignViewPayload;

/** The client's copy of the designs the open Design Book shows (since 1.16.0), with the last answer. */
public final class ClientDesignView {

    private record Held(DesignViewPayload payload, String message, boolean good, long messageAt) {
    }

    @Nullable
    private static volatile Held held;
    private static volatile String code = "";

    private ClientDesignView() {
    }

    /** Replaces the mirror. Called on the client thread. */
    public static void accept(DesignViewPayload payload) {
        Held old = held;
        boolean keep = payload.message().isEmpty() && old != null && old.payload.menu() == payload.menu();
        held = new Held(payload, keep ? old.message : payload.message(), keep ? old.good : payload.good(),
                keep ? old.messageAt : System.nanoTime());
    }

    /** A share code this player asked for in the open book. The screen puts it on their clipboard. */
    public static void code(DesignCodePayload payload) {
        if (get(payload.menu()) != null) {
            code = payload.code();
        }
    }

    /** The code that has come since the last call, or empty. */
    public static String takeCode() {
        String now = code;
        code = "";
        return now;
    }

    public static void clear() {
        held = null;
        code = "";
    }

    /** The view of the open menu, or null until the first one arrives. */
    @Nullable
    public static DesignViewPayload get(int menu) {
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
