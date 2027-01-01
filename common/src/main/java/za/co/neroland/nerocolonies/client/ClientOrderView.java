package za.co.neroland.nerocolonies.client;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.orders.OrderView;
import za.co.neroland.nerocolonies.network.OrderViewPayload;

/**
 * The client's mirror of the Order Board the player has open. Since 1.13.0. Written only by the server's view
 * payload, read only by the board's screen, kept in memory only.
 */
public final class ClientOrderView {

    /** One view, the list of what can be made that goes with it, and the last answer. */
    private record Held(OrderViewPayload payload, List<OrderView.Make> makes, String message, boolean good,
            long messageAt) {
    }

    @Nullable
    private static volatile Held held;

    private ClientOrderView() {
    }

    /** Replaces the mirror. Called on the client thread. */
    public static void accept(OrderViewPayload payload) {
        Held old = held;
        boolean same = old != null && old.payload.menu() == payload.menu();
        boolean keep = payload.message().isEmpty() && same;
        held = new Held(payload, payload.fresh() || !same ? payload.view().makes() : old.makes,
                keep ? old.message : payload.message(), keep ? old.good : payload.good(),
                keep ? old.messageAt : System.nanoTime());
    }

    public static void clear() {
        held = null;
    }

    /** The view of the open menu, or null until the first one arrives. */
    @Nullable
    public static OrderViewPayload get(int menu) {
        Held now = held;
        return now != null && now.payload.menu() == menu ? now.payload : null;
    }

    /** What the colony of the open menu can make. */
    public static List<OrderView.Make> makes() {
        Held now = held;
        return now == null ? List.of() : now.makes;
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
