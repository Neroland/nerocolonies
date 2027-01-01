package za.co.neroland.nerocolonies.network;

import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.visitors.InnDesk;
import za.co.neroland.nerocolonies.menu.ReceptionDeskMenu;

/** What the Reception Desk's screen asks for, checked against the open menu and handed to {@link InnDesk}. */
public final class InnIntents {

    public static final int POLICY = 0;
    public static final int WELCOME = 1;
    public static final int DECLINE = 2;

    private InnIntents() {
    }

    /** Server thread. A request that does not fit the open menu is dropped without an answer. */
    public static void handle(InnIntentPayload payload, ServerPlayer player) {
        if (player == null || !(player.containerMenu instanceof ReceptionDeskMenu menu)
                || menu.containerId != payload.menu() || !menu.stillValid(player) || !menu.allowAction()) {
            return;
        }
        Colony colony = menu.colony();
        if (colony == null) {
            return;
        }
        switch (payload.action()) {
            case POLICY -> menu.push(InnDesk.nextPolicy(player, colony));
            case WELCOME -> menu.push(InnDesk.welcome(player, colony, payload.guest()));
            case DECLINE -> menu.push(InnDesk.decline(player, colony, payload.guest()));
            default -> {
                // a number this version does not know
            }
        }
    }
}
