package za.co.neroland.nerocolonies.client;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.network.TradeViewPayload;

/**
 * The client's mirror of the Trade Dock the player has open. Since 1.10.0. Written only by the
 * server's view payload, read only by the dock's screen, kept in memory only.
 */
public final class ClientTradeView {

    /** One view, when it arrived, and the last answer with its own arrival time (nanoseconds). */
    private record Held(TradeViewPayload payload, long at, String message, boolean good, long messageAt) {
    }

    @Nullable
    private static volatile Held held;

    private ClientTradeView() {
    }

    /** Replaces the mirror. Called on the client thread. */
    public static void accept(TradeViewPayload payload) {
        long now = System.nanoTime();
        Held old = held;
        boolean keep = payload.message().isEmpty() && old != null && old.payload.menu() == payload.menu();
        held = new Held(payload, now, keep ? old.message : payload.message(), keep ? old.good : payload.good(),
                keep ? old.messageAt : now);
    }

    public static void clear() {
        held = null;
    }

    /** The view of the open menu, or null until the first one arrives. */
    @Nullable
    public static TradeViewPayload get(int menu) {
        Held now = held;
        return now != null && now.payload.menu() == menu ? now.payload : null;
    }

    /** Ticks since the view arrived, so a countdown runs smoothly between two of them. */
    public static long age() {
        Held now = held;
        return now == null ? 0L : Math.min(100L, (System.nanoTime() - now.at) / 50_000_000L);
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
