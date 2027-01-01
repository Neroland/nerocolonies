package za.co.neroland.nerocolonies.link;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.link.LinkActionResult;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.orders.OrderDesk;
import za.co.neroland.nerocolonies.colony.orders.OrderView;
import za.co.neroland.nerocolonies.network.ColonySync;

/**
 * What schema version 5 added: the {@code orders} section and the actions {@code order_place} and
 * {@code order_cancel}.
 *
 * <p>The section is {@link OrderView}, the same picture the Order Board's own screen shows, written out as JSON.
 * The actions go through {@link OrderDesk} after a check of the caller's <em>stored</em> role, and ask for the
 * player to be online, exactly as the trade actions do. What a colony can make is a long list, so it is told only
 * when one colony is asked for.
 *
 * <p><b>Privacy (POPIA/GDPR).</b> An order does not know who placed it. No player, no Neran's name and no position
 * appear anywhere.
 *
 * <p>Server thread only; {@link #orderFields} is pure.
 */
final class ColonyLinkOrders {

    private ColonyLinkOrders() {
    }

    /** The {@code orders} section: one row per colony. */
    static JsonObject orders(MinecraftServer server, UUID playerId, List<Colony> colonies, boolean makes) {
        JsonArray rows = new JsonArray();
        for (Colony colony : colonies) {
            JsonObject row = ColonyLinkSections.row(server, colony, playerId);
            orderFields(OrderView.of(server, colony, ColonyLinkTrade.manages(server, colony, playerId)), makes, row);
            rows.add(row);
        }
        return ColonyLinkSections.wrap(server, playerId, rows);
    }

    /** Writes one colony's orders onto {@code row}. */
    static void orderFields(OrderView view, boolean makes, JsonObject row) {
        row.addProperty("can_manage", view.manage());
        row.addProperty("enabled", view.enabled());
        row.addProperty("order_limit", view.limit());
        row.addProperty("largest_count", view.largest());
        row.addProperty("has_counter", view.counter());
        row.addProperty("items_waiting", view.waiting());
        row.addProperty("orders_finished", view.filled());
        JsonArray orders = new JsonArray();
        for (OrderView.Row order : view.orders()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("order", order.id());
            entry.addProperty("item", order.item().toString());
            entry.addProperty("count", order.count());
            entry.addProperty("keep", order.keep());
            entry.addProperty(order.keep() ? "in_stock" : "made", order.have());
            entry.addProperty("state", order.state().name().toLowerCase(Locale.ROOT));
            JsonArray missing = new JsonArray();
            for (OrderView.Lack lack : order.lacks()) {
                JsonObject part = new JsonObject();
                part.addProperty("item", lack.item().toString());
                part.addProperty("or_similar", lack.like());
                part.addProperty("count", lack.count());
                missing.add(part);
            }
            entry.add("missing", missing);
            orders.add(entry);
        }
        row.add("orders", orders);
        row.addProperty("can_make_count", view.makes().size());
        if (makes) {
            JsonArray list = new JsonArray();
            for (OrderView.Make make : view.makes()) {
                JsonObject entry = new JsonObject();
                entry.addProperty("item", make.item().toString());
                entry.addProperty("in_stock", make.stock());
                entry.addProperty("trade", make.trade().toString());
                list.add(entry);
            }
            row.add("can_make", list);
        }
    }

    /** {@code order_place}: {@code colony}, {@code item}, {@code count}, {@code keep} (false when left out). */
    static LinkActionResult place(MinecraftServer server, UUID playerId, @Nullable JsonObject params) {
        ColonyLinkTrade.Request request = ColonyLinkTrade.Request.of(server, playerId, params, "place an order");
        if (request.refusal() != null) {
            return request.refusal();
        }
        String raw = ColonyLinkAccess.string(params, "item");
        Identifier item = raw == null ? null : Identifier.tryParse(raw);
        Long count = ColonyLinkAccess.whole(params, "count");
        Boolean keep = params != null && params.has("keep") ? ColonyLinkAccess.bool(params, "keep") : Boolean.FALSE;
        if (item == null || keep == null) {
            return ColonyLinkTrade.invalid("The 'item' parameter must be an item id, for example 'minecraft:bread', "
                    + "and 'keep' must be true or false.");
        }
        if (count == null || count < 1L || count > Integer.MAX_VALUE) {
            return ColonyLinkTrade.invalid("The 'count' parameter must be a whole number of at least 1.");
        }
        return answer(server, request.colony(),
                OrderDesk.place(request.player(), request.colony(), item, count.intValue(), keep), result -> {
                    result.addProperty("item", item.toString());
                    result.addProperty("count", count);
                    result.addProperty("keep", keep);
                });
    }

    /** {@code order_cancel}: {@code colony}, {@code order}. */
    static LinkActionResult cancel(MinecraftServer server, UUID playerId, @Nullable JsonObject params) {
        ColonyLinkTrade.Request request = ColonyLinkTrade.Request.of(server, playerId, params, "cancel an order");
        if (request.refusal() != null) {
            return request.refusal();
        }
        Long order = ColonyLinkAccess.whole(params, "order");
        if (order == null) {
            return ColonyLinkTrade.invalid("The 'order' parameter must be an order number.");
        }
        return answer(server, request.colony(), OrderDesk.cancel(request.player(), request.colony(), order),
                result -> result.addProperty("order", order));
    }

    private static LinkActionResult answer(MinecraftServer server, Colony colony, String outcome,
            Consumer<JsonObject> fields) {
        if (!OrderDesk.good(outcome)) {
            return LinkActionResult.error(OrderDesk.NOT_ALLOWED.equals(outcome) ? LinkActionResult.Error.NOT_OWNER
                    : OrderDesk.OFF.equals(outcome) ? LinkActionResult.Error.ACTION_DISABLED
                            : LinkActionResult.Error.VALIDATION, sentence(outcome));
        }
        ColonySync.refresh(server, colony.colonyId());
        JsonObject result = new JsonObject();
        result.addProperty("schema_version", ColonyLinkModule.SCHEMA_VERSION);
        result.addProperty("colony", colony.colonyId().toString());
        fields.accept(result);
        return LinkActionResult.ok(result);
    }

    /** {@link OrderDesk}'s refusals in words: a dedicated server has no language file to look them up in. */
    static String sentence(String outcome) {
        return switch (outcome) {
            case OrderDesk.NOT_ALLOWED -> "Only the colony's owner or a Chief can do that.";
            case OrderDesk.OFF -> "Colony orders are switched off on this server.";
            case OrderDesk.CANNOT_MAKE -> "None of that colony's buildings can make that item.";
            case OrderDesk.BAD_COUNT -> "That count is larger than this server allows for one order.";
            case OrderDesk.TOO_MANY -> "That colony has as many orders as it can hold.";
            case OrderDesk.NO_ORDER -> "That colony has no order with that number.";
            default -> "That is not possible right now.";
        };
    }
}
