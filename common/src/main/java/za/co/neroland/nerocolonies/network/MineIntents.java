package za.co.neroland.nerocolonies.network;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.mine.MineDesk;
import za.co.neroland.nerocolonies.menu.MineDeskMenu;

/**
 * What the server does with a {@link MineIntentPayload}. Since 2.0.0. The sender must have a Mine Desk open,
 * still be near it, and not be sending faster than a person clicks. Who may do what is {@link MineDesk}'s decision.
 */
public final class MineIntents {

    private MineIntents() {
    }

    /** Server thread. A request that does not fit the open menu is dropped without an answer. */
    public static void handle(MineIntentPayload payload, ServerPlayer player) {
        if (player == null || !payload.validOp() || !(player.containerMenu instanceof MineDeskMenu menu)
                || menu.containerId != payload.menu() || !menu.stillValid(player) || !menu.allowAction()) {
            return;
        }
        Colony colony = menu.colony();
        if (colony != null) {
            menu.push(run(payload, player, colony));
        }
    }

    private static String run(MineIntentPayload payload, ServerPlayer player, Colony colony) {
        return switch (payload.op()) {
            case MineIntentPayload.OP_OPEN -> MineDesk.open(player, colony);
            case MineIntentPayload.OP_START -> MineDesk.dig(player, colony, true);
            case MineIntentPayload.OP_STOP -> MineDesk.dig(player, colony, false);
            case MineIntentPayload.OP_DEPTH -> MineDesk.depth(player, colony, payload.number());
            case MineIntentPayload.OP_ORE -> {
                Identifier ore = payload.ore().isEmpty() ? null : Identifier.tryParse(payload.ore());
                yield ore == null && !payload.ore().isEmpty() ? MineDesk.NO_ORE : MineDesk.ore(player, colony, ore);
            }
            case MineIntentPayload.OP_FIND -> MineDesk.find(player, colony, payload.number());
            case MineIntentPayload.OP_CLOSE -> MineDesk.close(player, colony);
            default -> MineDesk.NOT_ALLOWED;
        };
    }
}
