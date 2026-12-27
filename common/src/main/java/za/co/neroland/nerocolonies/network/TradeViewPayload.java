package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.trade.ExpeditionKind;
import za.co.neroland.nerocolonies.colony.trade.TradeLane;
import za.co.neroland.nerocolonies.colony.trade.TradeRules;
import za.co.neroland.nerocolonies.colony.trade.TradeView;

/**
 * Server &rarr; client: the trade of the colony whose Trade Dock the player has open. Since 1.10.0.
 *
 * <p>Sent when the screen opens, after every action and about once a second while it stays open. It
 * holds colony names and ids, items and counts; never a player and never a place.
 *
 * @param menu    the container id of the open menu, so a late view of a closed one is not shown
 * @param exhibit whether this is a gallery colony, where nothing can be changed
 * @param message the language key that answers the player's last action, or empty
 * @param good    whether that answer is a success
 * @param lengths how long each kind of expedition takes on this server, in ticks
 */
public record TradeViewPayload(int menu, boolean exhibit, String message, boolean good, List<Long> lengths,
        TradeView view) implements CustomPacketPayload {

    /** Rows of each list that cross the wire at most. */
    static final int MAX_ROWS = 64;

    private static final int MAX_NAME_CHARS = 64;
    private static final int MAX_KEY_CHARS = 128;
    private static final int MAX_ID_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<TradeViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "trade_view"));
    //?} else {
    /*public static final Type<TradeViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "trade_view"), TradeViewPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, TradeViewPayload> STREAM_CODEC =
            StreamCodec.of(TradeViewPayload::write, TradeViewPayload::read);

    public TradeViewPayload {
        message = bounded(message, MAX_KEY_CHARS);
        lengths = lengths == null ? List.of() : capped(lengths, ExpeditionKind.values().length);
    }

    private static String bounded(@Nullable String value, int max) {
        return value == null ? "" : value.length() > max ? value.substring(0, max) : value;
    }

    private static <T> List<T> capped(List<T> rows, int max) {
        return rows.size() > max ? List.copyOf(rows.subList(0, max)) : List.copyOf(rows);
    }

    // --- wire ---------------------------------------------------------------

    static void write(FriendlyByteBuf buf, TradeViewPayload payload) {
        buf.writeVarInt(payload.menu);
        buf.writeBoolean(payload.exhibit);
        buf.writeUtf(payload.message, MAX_KEY_CHARS);
        buf.writeBoolean(payload.good);
        buf.writeVarInt(payload.lengths.size());
        payload.lengths.forEach(buf::writeVarLong);
        writeView(buf, payload.view);
    }

    static TradeViewPayload read(FriendlyByteBuf buf) {
        int menu = buf.readVarInt();
        boolean exhibit = buf.readBoolean();
        String message = buf.readUtf(MAX_KEY_CHARS);
        boolean good = buf.readBoolean();
        List<Long> lengths = rows(buf, ExpeditionKind.values().length, FriendlyByteBuf::readVarLong);
        return new TradeViewPayload(menu, exhibit, message, good, lengths, readView(buf));
    }

    static void writeView(FriendlyByteBuf buf, TradeView view) {
        buf.writeUUID(view.colony());
        name(buf, view.name());
        buf.writeBoolean(view.manage());
        buf.writeVarInt(view.dockLevel());
        buf.writeVarInt(view.laneLimit());
        buf.writeVarInt(view.loadStacks());
        buf.writeBoolean(view.money());
        buf.writeVarInt(view.onDock());
        buf.writeVarLong(view.owed());
        buf.writeVarLong(view.sent());
        buf.writeVarLong(view.received());
        List<TradeView.Sister> sisters = capped(view.sisters(), MAX_ROWS);
        buf.writeVarInt(sisters.size());
        for (TradeView.Sister sister : sisters) {
            buf.writeUUID(sister.id());
            name(buf, sister.name());
            buf.writeVarInt(sister.tie().ordinal());
            buf.writeBoolean(sister.dock());
        }
        lanes(buf, view.lanes());
        lanes(buf, view.incoming());
        List<TradeView.Moving> moving = capped(view.moving(), MAX_ROWS);
        buf.writeVarInt(moving.size());
        for (TradeView.Moving load : moving) {
            buf.writeBoolean(load.incoming());
            name(buf, load.name());
            key(buf, load.carrier());
            buf.writeVarInt(load.items());
            buf.writeLong(load.left());
            buf.writeLong(load.total());
        }
        TradeView.Away away = view.away();
        buf.writeBoolean(away.enabled());
        buf.writeVarInt(away.kind() == null ? 0 : away.kind().ordinal() + 1);
        buf.writeVarInt(away.party());
        buf.writeVarLong(away.left());
        buf.writeVarLong(away.total());
        buf.writeVarInt(away.largest());
        buf.writeVarInt(away.food());
        List<Boolean> tools = capped(away.tools(), ExpeditionKind.values().length);
        buf.writeVarInt(tools.size());
        tools.forEach(buf::writeBoolean);
        buf.writeVarLong(away.trips());
    }

    static TradeView readView(FriendlyByteBuf buf) {
        UUID colony = buf.readUUID();
        String name = buf.readUtf(MAX_NAME_CHARS);
        boolean manage = buf.readBoolean();
        int dockLevel = buf.readVarInt();
        int laneLimit = buf.readVarInt();
        int loadStacks = buf.readVarInt();
        boolean money = buf.readBoolean();
        int onDock = buf.readVarInt();
        long owed = buf.readVarLong();
        long sent = buf.readVarLong();
        long received = buf.readVarLong();
        List<TradeView.Sister> sisters = rows(buf, MAX_ROWS, in -> new TradeView.Sister(in.readUUID(),
                in.readUtf(MAX_NAME_CHARS), pick(TradeView.Tie.values(), in.readVarInt()), in.readBoolean()));
        List<TradeView.Lane> lanes = rows(buf, MAX_ROWS, TradeViewPayload::lane);
        List<TradeView.Lane> incoming = rows(buf, MAX_ROWS, TradeViewPayload::lane);
        List<TradeView.Moving> moving = rows(buf, MAX_ROWS, in -> new TradeView.Moving(in.readBoolean(),
                in.readUtf(MAX_NAME_CHARS), in.readUtf(MAX_KEY_CHARS), in.readVarInt(), in.readLong(),
                in.readLong()));
        boolean enabled = buf.readBoolean();
        int kind = buf.readVarInt();
        TradeView.Away away = new TradeView.Away(enabled,
                kind <= 0 ? null : pick(ExpeditionKind.values(), kind - 1), buf.readVarInt(), buf.readVarLong(),
                buf.readVarLong(), buf.readVarInt(), buf.readVarInt(),
                rows(buf, ExpeditionKind.values().length, FriendlyByteBuf::readBoolean), buf.readVarLong());
        return new TradeView(colony, name, manage, dockLevel, laneLimit, loadStacks, money, onDock, owed, sent,
                received, sisters, lanes, incoming, moving, away);
    }

    private static void lanes(FriendlyByteBuf buf, List<TradeView.Lane> all) {
        List<TradeView.Lane> lanes = capped(all, MAX_ROWS);
        buf.writeVarInt(lanes.size());
        for (TradeView.Lane lane : lanes) {
            buf.writeVarLong(lane.id());
            buf.writeUUID(lane.other());
            name(buf, lane.name());
            buf.writeVarInt(lane.status().ordinal());
            buf.writeBoolean(lane.paused());
            buf.writeVarInt(lane.reserve());
            buf.writeVarLong(lane.ask());
            buf.writeVarLong(lane.bid());
            key(buf, lane.carrier());
            List<TradeView.Order> orders = capped(lane.orders(), TradeRules.MAX_ORDERS);
            buf.writeVarInt(orders.size());
            for (TradeView.Order order : orders) {
                buf.writeUtf(order.item().toString(), MAX_ID_CHARS);
                buf.writeVarInt(order.keep());
                buf.writeVarInt(order.there());
                buf.writeVarInt(order.loaded());
            }
        }
    }

    private static TradeView.Lane lane(FriendlyByteBuf buf) {
        long id = buf.readVarLong();
        UUID other = buf.readUUID();
        String name = buf.readUtf(MAX_NAME_CHARS);
        TradeLane.Status status = pick(TradeLane.Status.values(), buf.readVarInt());
        boolean paused = buf.readBoolean();
        int reserve = buf.readVarInt();
        long ask = buf.readVarLong();
        long bid = buf.readVarLong();
        String carrier = buf.readUtf(MAX_KEY_CHARS);
        List<TradeView.Order> orders = rows(buf, TradeRules.MAX_ORDERS, in -> {
            Identifier item = Identifier.tryParse(in.readUtf(MAX_ID_CHARS));
            return new TradeView.Order(item == null ? Identifier.withDefaultNamespace("air") : item,
                    in.readVarInt(), in.readVarInt(), in.readVarInt());
        });
        return new TradeView.Lane(id, other, name, status, paused, reserve, ask, bid, carrier, orders);
    }

    private static void name(FriendlyByteBuf buf, String name) {
        buf.writeUtf(bounded(name, MAX_NAME_CHARS), MAX_NAME_CHARS);
    }

    private static void key(FriendlyByteBuf buf, String key) {
        buf.writeUtf(bounded(key, MAX_KEY_CHARS), MAX_KEY_CHARS);
    }

    /** One row off the wire. */
    @FunctionalInterface
    private interface Row<T> {
        T read(FriendlyByteBuf buf);
    }

    private static <T> List<T> rows(FriendlyByteBuf buf, int max, Row<T> row) {
        int count = Math.clamp(buf.readVarInt(), 0, max);
        List<T> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(row.read(buf));
        }
        return List.copyOf(out);
    }

    /** An enum constant by its number; a number this jar does not know reads as the first one. */
    private static <T> T pick(T[] values, int index) {
        return values[index >= 0 && index < values.length ? index : 0];
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
