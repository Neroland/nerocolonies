package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.visitors.InnPolicy;
import za.co.neroland.nerocolonies.colony.visitors.InnView;
import za.co.neroland.nerocolonies.colony.visitors.VisitorKind;
import za.co.neroland.nerocolonies.colony.visitors.VisitorWay;
import za.co.neroland.nerocolonies.content.AttractionDefinition;

/**
 * Server to client: what the Reception Desk of the open menu shows (since 2.0.0). Visitors and buildings only, never
 * a player.
 *
 * @param menu    the container id this view belongs to
 * @param exhibit whether this is a gallery desk, where nothing can be clicked
 * @param message the language key of the answer to what the viewer just did, or empty
 * @param good    whether that answer is a success
 */
public record InnViewPayload(int menu, boolean exhibit, String message, boolean good, InnView view)
        implements CustomPacketPayload {

    private static final int MAX_NAME_CHARS = 64;
    private static final int MAX_KEY_CHARS = 128;
    private static final int MAX_ID_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<InnViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "inn_view"));
    //?} else {
    /*public static final Type<InnViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "inn_view"), InnViewPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, InnViewPayload> STREAM_CODEC =
            StreamCodec.of(InnViewPayload::write, InnViewPayload::read);

    private static String bounded(String value, int max) {
        return value == null ? "" : value.length() > max ? value.substring(0, max) : value;
    }

    private static <T> List<T> capped(List<T> rows, int max) {
        return rows.size() > max ? rows.subList(0, max) : rows;
    }

    static void write(FriendlyByteBuf buf, InnViewPayload payload) {
        InnView view = payload.view;
        buf.writeVarInt(payload.menu);
        buf.writeBoolean(payload.exhibit);
        text(buf, payload.message);
        buf.writeBoolean(payload.good);
        buf.writeUtf(bounded(view.name(), MAX_NAME_CHARS), MAX_NAME_CHARS);
        buf.writeBoolean(view.manage());
        buf.writeBoolean(view.enabled());
        buf.writeVarInt(view.level());
        buf.writeVarInt(view.room());
        buf.writeBoolean(view.host());
        buf.writeVarInt(view.fame());
        buf.writeVarInt(view.policy().ordinal());
        buf.writeBoolean(view.money());
        buf.writeVarInt(view.till());
        buf.writeVarLong(view.coins());
        buf.writeVarLong(view.parcels());
        buf.writeVarInt(view.came());
        buf.writeVarInt(view.stayed());
        buf.writeBoolean(view.bed());
        List<InnView.Row> guests = capped(view.guests(), InnView.MAX_GUESTS);
        buf.writeVarInt(guests.size());
        for (InnView.Row one : guests) {
            buf.writeInt(one.guest());
            text(buf, one.name());
            buf.writeVarInt(one.kind().ordinal());
            buf.writeVarInt(one.way().ordinal());
            text(buf, one.doing());
            buf.writeVarInt(one.joy());
            buf.writeVarInt(one.hours());
            text(buf, one.asks());
            buf.writeUtf(bounded(one.icon().toString(), MAX_ID_CHARS), MAX_ID_CHARS);
            buf.writeVarInt(one.skill());
        }
        List<InnView.Sight> sights = capped(view.sights(), InnView.MAX_SIGHTS);
        buf.writeVarInt(sights.size());
        for (InnView.Sight one : sights) {
            text(buf, one.name());
            buf.writeVarInt(one.does().ordinal());
            buf.writeVarInt(one.joy());
            buf.writeVarInt(one.coins());
        }
    }

    private static <E> E one(E[] values, int ordinal) {
        return values[Math.clamp(ordinal, 0, values.length - 1)];
    }

    private static void text(FriendlyByteBuf buf, String key) {
        buf.writeUtf(bounded(key, MAX_KEY_CHARS), MAX_KEY_CHARS);
    }

    private static Identifier icon(FriendlyByteBuf buf) {
        Identifier id = Identifier.tryParse(buf.readUtf(MAX_ID_CHARS));
        return id == null ? Identifier.withDefaultNamespace("book") : id;
    }

    static InnViewPayload read(FriendlyByteBuf buf) {
        int menu = buf.readVarInt();
        boolean exhibit = buf.readBoolean();
        String message = buf.readUtf(MAX_KEY_CHARS);
        boolean good = buf.readBoolean();
        String name = buf.readUtf(MAX_NAME_CHARS);
        boolean manage = buf.readBoolean();
        boolean enabled = buf.readBoolean();
        int level = buf.readVarInt();
        int room = buf.readVarInt();
        boolean host = buf.readBoolean();
        int fame = buf.readVarInt();
        InnPolicy policy = one(InnPolicy.values(), buf.readVarInt());
        boolean money = buf.readBoolean();
        int till = buf.readVarInt();
        long coins = buf.readVarLong();
        long parcels = buf.readVarLong();
        int came = buf.readVarInt();
        int stayed = buf.readVarInt();
        boolean bed = buf.readBoolean();
        List<InnView.Row> guests = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, InnView.MAX_GUESTS); left > 0; left--) {
            guests.add(new InnView.Row(buf.readInt(), buf.readUtf(MAX_KEY_CHARS),
                    one(VisitorKind.values(), buf.readVarInt()), one(VisitorWay.values(), buf.readVarInt()),
                    buf.readUtf(MAX_KEY_CHARS), Math.clamp(buf.readVarInt(), 0, 100), buf.readVarInt(),
                    buf.readUtf(MAX_KEY_CHARS), icon(buf), buf.readVarInt()));
        }
        List<InnView.Sight> sights = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, InnView.MAX_SIGHTS); left > 0; left--) {
            sights.add(new InnView.Sight(buf.readUtf(MAX_KEY_CHARS),
                    one(AttractionDefinition.Does.values(), buf.readVarInt()), buf.readVarInt(), buf.readVarInt()));
        }
        return new InnViewPayload(menu, exhibit, message, good, new InnView(name, manage, enabled, level, room, host,
                fame, policy, money, till, coins, parcels, came, stayed, bed, guests, sights));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
