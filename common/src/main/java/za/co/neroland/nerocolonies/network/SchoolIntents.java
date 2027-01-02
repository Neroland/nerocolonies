package za.co.neroland.nerocolonies.network;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.school.SchoolDesk;
import za.co.neroland.nerocolonies.menu.SchoolBoardMenu;

/**
 * What the server does with a {@link SchoolIntentPayload}. Since 2.0.0. The sender must have a School Board open,
 * still be near it, and not be sending faster than a person clicks. Who may do what is {@link SchoolDesk}'s decision.
 */
public final class SchoolIntents {

    private SchoolIntents() {
    }

    /** Server thread. A request that does not fit the open menu is dropped without an answer. */
    public static void handle(SchoolIntentPayload payload, ServerPlayer player) {
        if (player == null || !(player.containerMenu instanceof SchoolBoardMenu menu)
                || menu.containerId != payload.menu() || !menu.stillValid(player) || !menu.allowAction()) {
            return;
        }
        Colony colony = menu.colony();
        if (colony == null) {
            return;
        }
        Identifier trade = payload.trade().isEmpty() ? null : Identifier.tryParse(payload.trade());
        menu.push(trade == null && !payload.trade().isEmpty() ? SchoolDesk.NO_TRADE
                : SchoolDesk.learn(player, colony, payload.neran(), trade));
    }
}
