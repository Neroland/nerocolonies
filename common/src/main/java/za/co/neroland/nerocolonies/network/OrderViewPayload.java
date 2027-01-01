package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.orders.OrderCycle;
import za.co.neroland.nerocolonies.colony.orders.OrderView;

/**
 * Server &rarr; client: the orders of the colony whose Order Board the player has open. Since 1.13.0. Sent when the
 * screen opens, after every action and about once a second. Items and counts; never a player and never a place.
 *
 * @param menu    the container id of the open menu, so a late view of a closed one is not shown
 * @param exhibit whether this is a gallery colony, where nothing can be changed
 * @param message the language key that answers the player's last action, or empty
 * @param good    whether that answer is a success
 * @param fresh   whether the list of what can be made is in this view; otherwise the last one still holds
 */
public record OrderViewPayload(int menu, boolean exhibit, String message, boolean good, boolean fresh,
        OrderView view) implements CustomPacketPayload {

    /** Orders, and things that can be made, that cross the wire at most. */
    static final int MAX_ORDERS = 64;
    static final int MAX_MAKES = 4_096;

    private static final int MAX_NAME_CHARS = 64;
    private static final int MAX_KEY_CHARS = 128;
    private static final int MAX_ID_CHARS = 256;
    private static final int MAX_TRADES = 256;

    //? if >=1.20.5 {
    public static final Type<OrderViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "order_view"));
    //?} else {
    /*public static final Type<OrderViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "order_view"), OrderViewPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, OrderViewPayload> STREAM_CODEC =
            StreamCodec.of(OrderViewPayload::write, OrderViewPayload::read);

    private static String bounded(String value, int max) {
        return value == null ? "" : value.length() > max ? value.substring(0, max) : value;
    }

    private static <T> List<T> capped(List<T> rows, int max) {
        return rows.size() > max ? rows.subList(0, max) : rows;
    }

    static void write(FriendlyByteBuf buf, OrderViewPayload payload) {
        OrderView view = payload.view;
        buf.writeVarInt(payload.menu);
        buf.writeBoolean(payload.exhibit);
        buf.writeUtf(bounded(payload.message, MAX_KEY_CHARS), MAX_KEY_CHARS);
        buf.writeBoolean(payload.good);
        buf.writeUtf(bounded(view.name(), MAX_NAME_CHARS), MAX_NAME_CHARS);
        buf.writeBoolean(view.manage());
        buf.writeBoolean(view.enabled());
        buf.writeVarInt(view.limit());
        buf.writeVarInt(view.largest());
        buf.writeBoolean(view.counter());
        buf.writeVarInt(view.waiting());
        buf.writeVarInt(view.filled());
        List<OrderView.Row> orders = capped(view.orders(), MAX_ORDERS);
        buf.writeVarInt(orders.size());
        for (OrderView.Row row : orders) {
            buf.writeVarLong(row.id());
            item(buf, row.item());
            buf.writeVarInt(row.count());
            buf.writeBoolean(row.keep());
            buf.writeVarInt(row.have());
            buf.writeVarInt(row.state().ordinal());
            List<OrderView.Lack> lacks = capped(row.lacks(), OrderView.MAX_LACKS);
            buf.writeVarInt(lacks.size());
            for (OrderView.Lack lack : lacks) {
                item(buf, lack.item());
                buf.writeBoolean(lack.like());
                buf.writeVarInt(lack.count());
            }
        }
        buf.writeBoolean(payload.fresh);
        if (!payload.fresh) {
            return;
        }
        List<OrderView.Make> makes = capped(view.makes(), MAX_MAKES);
        List<Identifier> trades = makes.stream().map(OrderView.Make::trade).distinct().limit(MAX_TRADES).toList();
        buf.writeVarInt(trades.size());
        trades.forEach(trade -> buf.writeUtf(bounded(trade.toString(), MAX_ID_CHARS), MAX_ID_CHARS));
        buf.writeVarInt(makes.size());
        for (OrderView.Make make : makes) {
            item(buf, make.item());
            buf.writeVarInt(make.stock());
            buf.writeVarInt(Math.max(0, trades.indexOf(make.trade())));
        }
    }

    static OrderViewPayload read(FriendlyByteBuf buf) {
        int menu = buf.readVarInt();
        boolean exhibit = buf.readBoolean();
        String message = buf.readUtf(MAX_KEY_CHARS);
        boolean good = buf.readBoolean();
        String name = buf.readUtf(MAX_NAME_CHARS);
        boolean manage = buf.readBoolean();
        boolean enabled = buf.readBoolean();
        int limit = buf.readVarInt();
        int largest = buf.readVarInt();
        boolean counter = buf.readBoolean();
        int waiting = buf.readVarInt();
        int filled = buf.readVarInt();
        List<OrderView.Row> orders = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, MAX_ORDERS); left > 0; left--) {
            long id = buf.readVarLong();
            Identifier item = item(buf);
            int count = buf.readVarInt();
            boolean keep = buf.readBoolean();
            int have = buf.readVarInt();
            int state = buf.readVarInt();
            OrderCycle.State[] states = OrderCycle.State.values();
            List<OrderView.Lack> lacks = new ArrayList<>();
            for (int more = Math.clamp(buf.readVarInt(), 0, OrderView.MAX_LACKS); more > 0; more--) {
                lacks.add(new OrderView.Lack(item(buf), buf.readBoolean(), buf.readVarInt()));
            }
            orders.add(new OrderView.Row(id, item, count, keep, have,
                    states[state >= 0 && state < states.length ? state : 0], List.copyOf(lacks)));
        }
        boolean fresh = buf.readBoolean();
        List<OrderView.Make> makes = new ArrayList<>();
        if (fresh) {
            List<Identifier> trades = new ArrayList<>();
            for (int left = Math.clamp(buf.readVarInt(), 0, MAX_TRADES); left > 0; left--) {
                Identifier trade = Identifier.tryParse(buf.readUtf(MAX_ID_CHARS));
                trades.add(trade == null ? Identifier.withDefaultNamespace("air") : trade);
            }
            for (int left = Math.clamp(buf.readVarInt(), 0, MAX_MAKES); left > 0; left--) {
                Identifier item = item(buf);
                int stock = buf.readVarInt();
                int trade = buf.readVarInt();
                makes.add(new OrderView.Make(item, stock, trade >= 0 && trade < trades.size() ? trades.get(trade)
                        : Identifier.withDefaultNamespace("air")));
            }
        }
        return new OrderViewPayload(menu, exhibit, message, good, fresh, new OrderView(name, manage, enabled, limit,
                largest, counter, waiting, filled, List.copyOf(orders), List.copyOf(makes)));
    }

    /** Items cross by their registry number, which both sides agree on: a long list stays small. */
    private static void item(FriendlyByteBuf buf, Identifier item) {
        buf.writeVarInt(BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.getValue(item)));
    }

    private static Identifier item(FriendlyByteBuf buf) {
        return BuiltInRegistries.ITEM.getKey(BuiltInRegistries.ITEM.byId(buf.readVarInt()));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
