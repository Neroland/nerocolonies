package za.co.neroland.nerocolonies.network;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.trade.ExpeditionKind;
import za.co.neroland.nerocolonies.colony.trade.TradeDesk;
import za.co.neroland.nerocolonies.colony.trade.TradeRules;
import za.co.neroland.nerocolonies.menu.TradeDockMenu;

/**
 * What the server does with a {@link TradeIntentPayload}. Since 1.10.0.
 *
 * <p>Everything is worked out again here: the sender must have a Trade Dock open, still be near it,
 * and not be sending faster than a person clicks. The acting colony comes from that menu. Who may do
 * what is {@link TradeDesk}'s decision, the same one the commands get.
 */
public final class TradeIntents {

    private TradeIntents() {
    }

    /** Server thread. A request that does not fit the open menu is dropped without an answer. */
    public static void handle(TradeIntentPayload payload, ServerPlayer player) {
        if (player == null || !payload.validOp() || !(player.containerMenu instanceof TradeDockMenu menu)
                || menu.containerId != payload.menu() || !menu.stillValid(player) || !menu.allowAction()) {
            return;
        }
        Colony colony = menu.colony();
        if (colony != null) {
            menu.push(run(payload, player, colony));
        }
    }

    private static String run(TradeIntentPayload payload, ServerPlayer player, Colony colony) {
        MinecraftServer server = za.co.neroland.nerocolonies.platform.VersionCompat.level(player).getServer();
        if (ColonyLife.isSandbox(server, colony.colonyId())) {
            return TradeDesk.NOT_ALLOWED; // an exhibit stores nothing, not even an empty account
        }
        long lane = payload.lane();
        return switch (payload.op()) {
            case TradeIntentPayload.OP_LINK_NAME ->
                    TradeDesk.link(player, colony, TradeDesk.named(server, player, payload.text()));
            case TradeIntentPayload.OP_LINK ->
                    TradeDesk.link(player, colony, ColonyState.get(server).colony(payload.other()));
            case TradeIntentPayload.OP_UNLINK -> TradeDesk.unlink(player, colony, payload.other());
            case TradeIntentPayload.OP_LANE_OPEN -> TradeDesk.openLane(player, colony, payload.other());
            case TradeIntentPayload.OP_LANE_CLOSE -> TradeDesk.closeLane(player, colony, lane);
            case TradeIntentPayload.OP_ORDER -> {
                Identifier item = Identifier.tryParse(payload.text());
                yield item == null ? TradeDesk.NO_ITEM
                        : TradeDesk.order(player, colony, lane, item, items(payload.number()));
            }
            case TradeIntentPayload.OP_RESERVE -> TradeDesk.reserve(player, colony, lane, items(payload.number()));
            case TradeIntentPayload.OP_PRICE -> TradeDesk.ask(player, colony, lane, credits(payload.number()));
            case TradeIntentPayload.OP_PAY -> TradeDesk.bid(player, colony, lane, credits(payload.number()));
            case TradeIntentPayload.OP_PAUSE -> TradeDesk.pause(player, colony, lane, payload.number() != 0L);
            case TradeIntentPayload.OP_EXPEDITION -> {
                ExpeditionKind kind = ExpeditionKind.byId(payload.text());
                yield kind == null ? TradeDesk.EXPEDITIONS_OFF
                        : TradeDesk.expedition(player, colony, kind,
                                (int) Math.max(0L, Math.min(64L, payload.number())));
            }
            default -> TradeDesk.NOT_ALLOWED;
        };
    }

    private static int items(long number) {
        return (int) Math.max(0L, Math.min(TradeRules.MAX_KEEP, number));
    }

    private static long credits(long number) {
        return Math.max(0L, Math.min(TradeRules.MAX_PRICE, number));
    }
}
