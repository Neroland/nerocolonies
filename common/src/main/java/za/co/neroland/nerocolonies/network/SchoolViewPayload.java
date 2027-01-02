package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.school.SchoolView;

/**
 * Server &rarr; client: the School of the colony whose School Board the player has open (since 2.0.0). Sent when the
 * screen opens, after every action and about once a second. Trades, levels and generated names; never a player and never a place.
 *
 * @param menu    the container id of the open menu, so a late view of a closed one is not shown
 * @param exhibit whether this is a gallery colony, where nothing can be changed
 * @param message the language key that answers the player's last action, or empty
 * @param good    whether that answer is a success
 */
public record SchoolViewPayload(int menu, boolean exhibit, String message, boolean good, SchoolView view)
        implements CustomPacketPayload {

    private static final int MAX_NAME_CHARS = 64;
    private static final int MAX_KEY_CHARS = 128;
    private static final int MAX_ID_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<SchoolViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "school_view"));
    //?} else {
    /*public static final Type<SchoolViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "school_view"), SchoolViewPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, SchoolViewPayload> STREAM_CODEC =
            StreamCodec.of(SchoolViewPayload::write, SchoolViewPayload::read);

    private static String bounded(String value, int max) {
        return value == null ? "" : value.length() > max ? value.substring(0, max) : value;
    }

    private static <T> List<T> capped(List<T> rows, int max) {
        return rows.size() > max ? rows.subList(0, max) : rows;
    }

    static void write(FriendlyByteBuf buf, SchoolViewPayload payload) {
        SchoolView view = payload.view;
        buf.writeVarInt(payload.menu);
        buf.writeBoolean(payload.exhibit);
        text(buf, payload.message);
        buf.writeBoolean(payload.good);
        buf.writeUtf(bounded(view.name(), MAX_NAME_CHARS), MAX_NAME_CHARS);
        buf.writeBoolean(view.manage());
        buf.writeBoolean(view.enabled());
        buf.writeVarInt(view.level());
        buf.writeBoolean(view.teacher());
        buf.writeVarInt(view.seats());
        List<SchoolView.Trade> trades = capped(view.trades(), SchoolView.MAX_TRADES);
        buf.writeVarInt(trades.size());
        for (SchoolView.Trade trade : trades) {
            buf.writeUtf(bounded(trade.id().toString(), MAX_ID_CHARS), MAX_ID_CHARS);
            text(buf, trade.name());
            buf.writeUtf(bounded(trade.icon().toString(), MAX_ID_CHARS), MAX_ID_CHARS);
            buf.writeVarInt(trade.free());
        }
        List<SchoolView.Person> people = capped(view.people(), SchoolView.MAX_PEOPLE);
        buf.writeVarInt(people.size());
        for (SchoolView.Person one : people) {
            buf.writeVarInt(one.entity() + 1);
            text(buf, one.name());
            buf.writeBoolean(one.child());
            text(buf, one.trade());
            buf.writeUtf(bounded(one.icon().toString(), MAX_ID_CHARS), MAX_ID_CHARS);
            buf.writeVarInt(one.level());
            buf.writeBoolean(one.master());
            text(buf, one.talent());
            text(buf, one.wish());
            text(buf, one.mentor());
            buf.writeVarInt(one.percent());
            buf.writeVarInt(one.state().ordinal());
        }
    }

    private static void text(FriendlyByteBuf buf, String key) {
        buf.writeUtf(bounded(key, MAX_KEY_CHARS), MAX_KEY_CHARS);
    }

    private static Identifier icon(FriendlyByteBuf buf) {
        Identifier id = Identifier.tryParse(buf.readUtf(MAX_ID_CHARS));
        return id == null ? Identifier.withDefaultNamespace("book") : id;
    }

    static SchoolViewPayload read(FriendlyByteBuf buf) {
        int menu = buf.readVarInt();
        boolean exhibit = buf.readBoolean();
        String message = buf.readUtf(MAX_KEY_CHARS);
        boolean good = buf.readBoolean();
        String name = buf.readUtf(MAX_NAME_CHARS);
        boolean manage = buf.readBoolean();
        boolean enabled = buf.readBoolean();
        int level = buf.readVarInt();
        boolean teacher = buf.readBoolean();
        int seats = buf.readVarInt();
        List<SchoolView.Trade> trades = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, SchoolView.MAX_TRADES); left > 0; left--) {
            Identifier id = Identifier.tryParse(buf.readUtf(MAX_ID_CHARS));
            String key = buf.readUtf(MAX_KEY_CHARS);
            Identifier icon = icon(buf);
            int free = buf.readVarInt();
            if (id != null) {
                trades.add(new SchoolView.Trade(id, key, icon, free));
            }
        }
        List<SchoolView.Person> people = new ArrayList<>();
        SchoolView.State[] states = SchoolView.State.values();
        for (int left = Math.clamp(buf.readVarInt(), 0, SchoolView.MAX_PEOPLE); left > 0; left--) {
            people.add(new SchoolView.Person(buf.readVarInt() - 1, buf.readUtf(MAX_KEY_CHARS), buf.readBoolean(),
                    buf.readUtf(MAX_KEY_CHARS), icon(buf), buf.readVarInt(), buf.readBoolean(),
                    buf.readUtf(MAX_KEY_CHARS), buf.readUtf(MAX_KEY_CHARS), buf.readUtf(MAX_KEY_CHARS),
                    Math.clamp(buf.readVarInt(), 0, 100), states[Math.clamp(buf.readVarInt(), 0,
                            states.length - 1)]));
        }
        return new SchoolViewPayload(menu, exhibit, message, good, new SchoolView(name, manage, enabled, level,
                teacher, seats, List.copyOf(trades), List.copyOf(people)));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
