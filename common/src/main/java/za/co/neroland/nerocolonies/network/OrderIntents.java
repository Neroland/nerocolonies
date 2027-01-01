package za.co.neroland.nerocolonies.network;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.orders.OrderDesk;
import za.co.neroland.nerocolonies.menu.OrderBoardMenu;

/**
 * What the server does with an {@link OrderIntentPayload}. Since 1.13.0. The sender must have an Order Board open,
 * still be near it, and not be sending faster than a person clicks. Who may do what is {@link OrderDesk}'s decision.
 */
public final class OrderIntents {

    private OrderIntents() {
    }

    /** Server thread. A request that does not fit the open menu is dropped without an answer. */
    public static void handle(OrderIntentPayload payload, ServerPlayer player) {
        if (player == null || !payload.validOp() || !(player.containerMenu instanceof OrderBoardMenu menu)
                || menu.containerId != payload.menu() || !menu.stillValid(player) || !menu.allowAction()) {
            return;
        }
        Colony colony = menu.colony();
        if (colony != null) {
            menu.push(run(payload, player, colony));
        }
    }

    private static String run(OrderIntentPayload payload, ServerPlayer player, Colony colony) {
        return switch (payload.op()) {
            case OrderIntentPayload.OP_ONCE, OrderIntentPayload.OP_KEEP -> {
                Identifier item = Identifier.tryParse(payload.item());
                yield item == null ? OrderDesk.CANNOT_MAKE : OrderDesk.place(player, colony, item,
                        payload.count(), payload.op() == OrderIntentPayload.OP_KEEP);
            }
            case OrderIntentPayload.OP_CANCEL -> OrderDesk.cancel(player, colony, payload.order());
            case OrderIntentPayload.OP_UP -> OrderDesk.move(player, colony, payload.order(), true);
            case OrderIntentPayload.OP_DOWN -> OrderDesk.move(player, colony, payload.order(), false);
            case OrderIntentPayload.OP_CHANGE -> OrderDesk.count(player, colony, payload.order(), payload.count());
            default -> OrderDesk.NOT_ALLOWED;
        };
    }
}
