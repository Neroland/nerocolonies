package za.co.neroland.nerocolonies.network;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.designs.Design;
import za.co.neroland.nerocolonies.colony.designs.DesignDesk;
import za.co.neroland.nerocolonies.menu.DesignBookMenu;

/**
 * What the server does with a {@link DesignIntentPayload}. Since 1.16.0. The sender must have the Design Book open in
 * the colony, and not be sending faster than a person clicks. Who may do what is {@link DesignDesk}'s decision.
 */
public final class DesignIntents {

    private DesignIntents() {
    }

    /** Server thread. A request that does not fit the open menu is dropped without an answer. */
    public static void handle(DesignIntentPayload payload, ServerPlayer player) {
        if (player == null || !payload.validOp() || !(player.containerMenu instanceof DesignBookMenu menu)
                || menu.containerId != payload.menu() || !menu.stillValid(player)
                || !menu.allowAction(payload.heavy())) {
            return;
        }
        Colony colony = menu.colony();
        if (colony != null) {
            menu.push(run(payload, player, colony, menu));
        }
    }

    private static String run(DesignIntentPayload payload, ServerPlayer player, Colony colony, DesignBookMenu menu) {
        return switch (payload.op()) {
            case DesignIntentPayload.OP_READ -> DesignDesk.read(player, colony);
            case DesignIntentPayload.OP_SETUP -> {
                Design.Purpose[] purposes = Design.Purpose.values();
                yield DesignDesk.setup(player, colony, payload.text(),
                        payload.level() >= 0 && payload.level() < purposes.length ? purposes[payload.level()] : null,
                        Identifier.tryParse(payload.trade()), payload.number());
            }
            case DesignIntentPayload.OP_ADD -> DesignDesk.add(player, colony);
            case DesignIntentPayload.OP_CHOOSE ->
                    DesignDesk.choose(player, colony, payload.number(), payload.level());
            case DesignIntentPayload.OP_DELETE -> DesignDesk.delete(player, colony, payload.number());
            case DesignIntentPayload.OP_REMOVE_LEVEL ->
                    DesignDesk.removeTopLevel(player, colony, payload.number());
            case DesignIntentPayload.OP_COPY -> {
                String code = DesignDesk.code(player, colony, payload.number(), payload.level());
                if (code == null) {
                    yield DesignDesk.CODE_TOO_LONG;
                }
                menu.sendCode(code);
                yield DesignDesk.COPIED;
            }
            case DesignIntentPayload.OP_PASTE -> DesignDesk.paste(player, colony, payload.text());
            case DesignIntentPayload.OP_SAVE -> DesignDesk.save(player, colony, payload.number());
            case DesignIntentPayload.OP_LOAD -> DesignDesk.load(player, colony, payload.text());
            case DesignIntentPayload.OP_CLEAR -> DesignDesk.clearMarks(player);
            default -> DesignDesk.NOT_ALLOWED;
        };
    }
}
