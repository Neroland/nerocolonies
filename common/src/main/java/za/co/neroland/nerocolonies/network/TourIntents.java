package za.co.neroland.nerocolonies.network;

import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.tour.TourDesk;
import za.co.neroland.nerocolonies.colony.tour.TourRules;
import za.co.neroland.nerocolonies.menu.ColonyBeaconMenu;
import za.co.neroland.nerocolonies.menu.TourMenu;

/**
 * What the server does with a {@link TourIntentPayload} (since 2.0.0). A tour is picked in the tour screen, which opens
 * from the beacon's own; going on and ending concern only the sender's own tour. {@link TourDesk} decides.
 */
public final class TourIntents {

    private TourIntents() {
    }

    /** Server thread. A request that does not fit what the player has open is dropped without an answer. */
    public static void handle(TourIntentPayload payload, ServerPlayer player) {
        if (player == null || player.isSpectator()) {
            return;
        }
        switch (payload.op()) {
            case TourIntentPayload.OPEN -> {
                if (player.containerMenu instanceof ColonyBeaconMenu menu && menu.containerId == payload.menu()
                        && menu.stillValid(player) && menu.beaconPos() != null) {
                    TourMenu.open(player, menu.beaconPos());
                }
            }
            case TourIntentPayload.START -> {
                TourRules.Kind kind = TourRules.Kind.byId(payload.kind());
                if (kind != null && player.containerMenu instanceof TourMenu menu
                        && menu.containerId == payload.menu() && menu.stillValid(player) && menu.allowAction()) {
                    menu.start(new TourRules.Choice(kind, kind == TourRules.Kind.FULL ? "" : payload.what()));
                }
            }
            case TourIntentPayload.NEXT -> TourDesk.next(player);
            case TourIntentPayload.STOP -> TourDesk.stop(player);
            default -> {
                // not one of ours
            }
        }
    }
}
