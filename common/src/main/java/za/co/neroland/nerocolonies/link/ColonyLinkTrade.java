package za.co.neroland.nerocolonies.link;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.link.LinkActionResult;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.trade.ColonyTrade;
import za.co.neroland.nerocolonies.colony.trade.ExpeditionKind;
import za.co.neroland.nerocolonies.colony.trade.TradeDesk;
import za.co.neroland.nerocolonies.colony.trade.TradeRules;
import za.co.neroland.nerocolonies.colony.trade.TradeView;
import za.co.neroland.nerocolonies.network.ColonySync;

/**
 * What schema version 4 added: the {@code trade} and {@code expeditions} sections and the three actions
 * {@code lane_pause}, {@code order_set} and {@code expedition_send}.
 *
 * <p>Both sections are {@link TradeView}, the same picture the Trade Dock's own screen shows, written out as
 * JSON. The actions go through {@link TradeDesk}, the one place that changes a colony's trade, after a check of
 * the caller's <em>stored</em> role: an operator gets nothing extra over the link. They ask for the player to be
 * online, because {@link TradeDesk} asks its own question of a live player, exactly as {@code toggle_export}
 * does.
 *
 * <p><b>Privacy (POPIA/GDPR).</b> A lane names the colony at its other end by id and name, which both ends agreed
 * to share when they became sister colonies. No player, no Neran's name and no position appear anywhere: not the
 * dock's, not the other colony's, not a caravan's.
 *
 * <p>Server thread only; the {@code *Fields} methods are pure.
 */
final class ColonyLinkTrade {

    private ColonyLinkTrade() {
    }

    // --- sections -----------------------------------------------------------------

    /** The {@code trade} section: one row per colony. */
    static JsonObject trade(MinecraftServer server, UUID playerId, List<Colony> colonies) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            tradeFields(view(server, colony, playerId), row);
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    /** The {@code expeditions} section: one row per colony. */
    static JsonObject expeditions(MinecraftServer server, UUID playerId, List<Colony> colonies) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            expeditionFields(view(server, colony, playerId), row);
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    private static TradeView view(MinecraftServer server, Colony colony, UUID playerId) {
        return TradeView.of(server, colony, manages(server, colony, playerId),
                other -> !ColonyLife.isSandbox(server, other.colonyId()) && manages(server, other, playerId));
    }

    /** Whether this player's stored role here may change trade: owner or Chief. */
    private static boolean manages(MinecraftServer server, Colony colony, UUID playerId) {
        return ColonyPermissions.allows(ColonyLinkAccess.roleOf(server, colony, playerId),
                ColonyPermissions.Action.PLAN, false);
    }

    /** Writes one colony's trade onto {@code row}. */
    static void tradeFields(TradeView view, JsonObject row) {
        row.addProperty("can_manage", view.manage());
        row.addProperty("dock_level", view.dockLevel());
        row.addProperty("lane_limit", view.laneLimit());
        row.addProperty("load_stacks", view.loadStacks());
        row.addProperty("money", view.money());
        row.addProperty("items_on_dock", view.onDock());
        row.addProperty("credits_owed", view.owed());
        row.addProperty("items_sent", view.sent());
        row.addProperty("items_received", view.received());

        JsonArray sisters = new JsonArray();
        for (TradeView.Sister sister : view.sisters()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("colony", sister.id().toString());
            entry.addProperty("name", sister.name());
            entry.addProperty("tie", key(sister.tie()));
            entry.addProperty("has_dock", sister.dock());
            sisters.add(entry);
        }
        row.add("sisters", sisters);
        row.add("lanes", lanes(view.lanes()));
        row.add("incoming_lanes", lanes(view.incoming()));

        JsonArray loads = new JsonArray();
        for (TradeView.Moving moving : view.moving()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("direction", moving.incoming() ? "in" : "out");
            entry.addProperty("other_name", moving.name());
            entry.addProperty("carrier", moving.carrier());
            entry.addProperty("items", moving.items());
            entry.add("ticks_left", ticks(moving.left()));
            entry.add("ticks_total", ticks(moving.total()));
            loads.add(entry);
        }
        row.add("loads", loads);
    }

    private static JsonArray lanes(List<TradeView.Lane> lanes) {
        JsonArray out = new JsonArray();
        for (TradeView.Lane lane : lanes) {
            JsonObject entry = new JsonObject();
            entry.addProperty("lane", lane.id());
            entry.addProperty("other_colony", lane.other().toString());
            entry.addProperty("other_name", lane.name());
            entry.addProperty("status", key(lane.status()));
            entry.addProperty("paused", lane.paused());
            entry.addProperty("reserve", lane.reserve());
            entry.addProperty("ask_per_item", lane.ask());
            entry.addProperty("bid_per_item", lane.bid());
            entry.addProperty("carrier", lane.carrier());
            JsonArray orders = new JsonArray();
            for (TradeView.Order order : lane.orders()) {
                JsonObject line = new JsonObject();
                line.addProperty("item", order.item().toString());
                line.addProperty("keep", order.keep());
                line.addProperty("in_stock_there", order.there());
                line.addProperty("loaded", order.loaded());
                orders.add(line);
            }
            entry.add("orders", orders);
            out.add(entry);
        }
        return out;
    }

    /** Writes one colony's expeditions onto {@code row}. */
    static void expeditionFields(TradeView view, JsonObject row) {
        TradeView.Away away = view.away();
        row.addProperty("can_manage", view.manage());
        row.addProperty("enabled", away.enabled());
        row.addProperty("dock_level", view.dockLevel());
        row.addProperty("trips_finished", away.trips());
        if (away.kind() == null) {
            row.add("under_way", JsonNull.INSTANCE);
        } else {
            JsonObject trip = new JsonObject();
            trip.addProperty("kind", away.kind().id());
            trip.addProperty("party", away.party());
            trip.addProperty("ticks_left", away.left());
            trip.addProperty("ticks_total", away.total());
            row.add("under_way", trip);
        }
        row.addProperty("largest_party_now", away.largest());
        row.addProperty("food_in_storage", away.food());
        JsonArray kinds = new JsonArray();
        for (ExpeditionKind kind : ExpeditionKind.values()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("kind", kind.id());
            entry.addProperty("food_per_neran", kind.foodPerNeran());
            entry.addProperty("tool", (kind.toolIsTag() ? "#" : "") + kind.tool());
            entry.addProperty("has_tool", kind.ordinal() < away.tools().size()
                    && away.tools().get(kind.ordinal()));
            kinds.add(entry);
        }
        row.add("kinds", kinds);
    }

    /** Ticks, or null for a carrier with no timetable. */
    private static JsonElement ticks(long ticks) {
        return ticks < 0L ? JsonNull.INSTANCE : new com.google.gson.JsonPrimitive(ticks);
    }

    private static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    // --- actions ------------------------------------------------------------------

    /** {@code lane_pause}: {@code colony}, {@code lane}, {@code paused}. */
    static LinkActionResult pause(MinecraftServer server, UUID playerId, @Nullable JsonObject params) {
        Request request = Request.of(server, playerId, params, "change a trade lane");
        if (request.refusal() != null) {
            return request.refusal();
        }
        Long lane = ColonyLinkAccess.whole(params, "lane");
        Boolean paused = ColonyLinkAccess.bool(params, "paused");
        if (lane == null || paused == null) {
            return invalid("The 'lane' parameter must be a lane number and 'paused' must be true or false.");
        }
        return answer(server, request.colony(), TradeDesk.pause(request.player(), request.colony(), lane, paused),
                result -> {
                    result.addProperty("lane", lane);
                    result.addProperty("paused", paused);
                });
    }

    /** {@code order_set}: {@code colony}, {@code lane}, {@code item}, {@code keep}; 0 takes the order away. */
    static LinkActionResult order(MinecraftServer server, UUID playerId, @Nullable JsonObject params) {
        Request request = Request.of(server, playerId, params, "change a standing order");
        if (request.refusal() != null) {
            return request.refusal();
        }
        Long lane = ColonyLinkAccess.whole(params, "lane");
        Long keep = ColonyLinkAccess.whole(params, "keep");
        String raw = ColonyLinkAccess.string(params, "item");
        Identifier item = raw == null ? null : Identifier.tryParse(raw);
        if (lane == null || item == null) {
            return invalid("The 'lane' parameter must be a lane number and 'item' an item id, for example "
                    + "'minecraft:oak_log'.");
        }
        if (keep == null || keep < 0L || keep > TradeRules.MAX_KEEP) {
            return invalid("The 'keep' parameter must be a number from 0 to " + TradeRules.MAX_KEEP + ".");
        }
        return answer(server, request.colony(),
                TradeDesk.order(request.player(), request.colony(), lane, item, keep.intValue()), result -> {
                    result.addProperty("lane", lane);
                    result.addProperty("item", item.toString());
                    result.addProperty("keep", keep);
                });
    }

    /** {@code expedition_send}: {@code colony}, {@code kind}, {@code party}. */
    static LinkActionResult send(MinecraftServer server, UUID playerId, @Nullable JsonObject params) {
        Request request = Request.of(server, playerId, params, "send an expedition");
        if (request.refusal() != null) {
            return request.refusal();
        }
        String raw = ColonyLinkAccess.string(params, "kind");
        ExpeditionKind kind = raw == null ? null : kind(raw);
        Long party = ColonyLinkAccess.whole(params, "party");
        if (kind == null) {
            return invalid("The 'kind' parameter must be forage, prospect or survey.");
        }
        if (party == null || party < 1L || party > TradeRules.party(3)) {
            return invalid("The 'party' parameter must be a number from 1 to " + TradeRules.party(3) + ".");
        }
        return answer(server, request.colony(),
                TradeDesk.expedition(request.player(), request.colony(), kind, party.intValue()), result -> {
                    result.addProperty("kind", kind.id());
                    // Fewer than asked for may have been free to go.
                    ColonyTrade.Account account = ColonyTrade.get(server).peek(request.colony().colonyId());
                    result.addProperty("party", account == null ? 0 : account.away());
                });
    }

    /** The kind with exactly this id, or null. */
    @Nullable
    static ExpeditionKind kind(String id) {
        for (ExpeditionKind kind : ExpeditionKind.values()) {
            if (kind.id().equals(id)) {
                return kind;
            }
        }
        return null;
    }

    /** Who asked about which colony, or why they may not. */
    private record Request(@Nullable ServerPlayer player, @Nullable Colony colony,
            @Nullable LinkActionResult refusal) {

        static Request of(MinecraftServer server, UUID playerId, @Nullable JsonObject params, String what) {
            ServerPlayer player = ColonyLinkAccess.online(server, playerId);
            if (player == null) {
                return refuse(LinkActionResult.Error.PLAYER_OFFLINE_REQUIRED,
                        "You can only " + what + " while you are online.");
            }
            Colony colony = ColonyLinkAccess.colonyParam(server, playerId, params);
            if (colony == null) {
                return refuse(LinkActionResult.Error.NOT_OWNER, "You do not have access to a colony with that id.");
            }
            if (!manages(server, colony, playerId)) {
                return refuse(LinkActionResult.Error.NOT_OWNER,
                        "Only the colony's owner or a Chief can " + what + ".");
            }
            return new Request(player, colony, null);
        }

        private static Request refuse(LinkActionResult.Error error, String message) {
            return new Request(null, null, LinkActionResult.error(error, message));
        }
    }

    private static LinkActionResult invalid(String message) {
        return LinkActionResult.error(LinkActionResult.Error.VALIDATION, message);
    }

    private static LinkActionResult answer(MinecraftServer server, Colony colony, String outcome,
            java.util.function.Consumer<JsonObject> fields) {
        if (!TradeDesk.good(outcome)) {
            return LinkActionResult.error(TradeDesk.NOT_ALLOWED.equals(outcome) ? LinkActionResult.Error.NOT_OWNER
                    : TradeDesk.OFF.equals(outcome) || TradeDesk.EXPEDITIONS_OFF.equals(outcome)
                            ? LinkActionResult.Error.ACTION_DISABLED : LinkActionResult.Error.VALIDATION,
                    sentence(outcome));
        }
        ColonySync.refresh(server, colony.colonyId());
        JsonObject result = new JsonObject();
        result.addProperty("schema_version", ColonyLinkModule.SCHEMA_VERSION);
        result.addProperty("colony", colony.colonyId().toString());
        fields.accept(result);
        return LinkActionResult.ok(result);
    }

    /** {@link TradeDesk}'s refusals in words: a dedicated server has no language file to look them up in. */
    static String sentence(String outcome) {
        return switch (outcome) {
            case TradeDesk.NOT_ALLOWED -> "Only the colony's owner or a Chief can do that.";
            case TradeDesk.NO_COLONY -> "That colony is not loaded right now.";
            case TradeDesk.NO_LANE -> "That colony has no trade lane with that number.";
            case TradeDesk.NO_DOCK -> "That colony has no Trade Dock.";
            case TradeDesk.NO_ITEM -> "There is no item with that id.";
            case TradeDesk.TOO_MANY_ORDERS ->
                    "A lane holds at most " + TradeRules.MAX_ORDERS + " standing orders.";
            case TradeDesk.OFF -> "Trade lanes are switched off on this server.";
            case TradeDesk.EXPEDITIONS_OFF -> "Expeditions are switched off on this server.";
            case TradeDesk.ONE_AT_A_TIME -> "That colony already has an expedition under way.";
            case TradeDesk.TOO_FEW -> "Not enough Nerans can leave right now.";
            case TradeDesk.NO_FOOD -> "There is not enough food in storage for that trip.";
            case TradeDesk.NO_TOOL -> "The tool for that trip is not in storage.";
            default -> "That is not possible right now.";
        };
    }
}
