package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.mine.MineCycle;
import za.co.neroland.nerocolonies.colony.mine.MineView;

/**
 * Server &rarr; client: the Deep Mine of the colony whose Mine Desk the player has open (since 2.0.0). Sent when the
 * screen opens, after every action and about once a second. Depths and counts; never a player and never a place.
 *
 * @param menu    the container id of the open menu, so a late view of a closed one is not shown
 * @param exhibit whether this is a gallery colony, where nothing can be changed
 * @param message the language key that answers the player's last action, or empty
 * @param good    whether that answer is a success
 */
public record MineViewPayload(int menu, boolean exhibit, String message, boolean good, MineView view)
        implements CustomPacketPayload {

    private static final int MAX_NAME_CHARS = 64;
    private static final int MAX_KEY_CHARS = 128;
    private static final int MAX_ID_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<MineViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "mine_view"));
    //?} else {
    /*public static final Type<MineViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "mine_view"), MineViewPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, MineViewPayload> STREAM_CODEC =
            StreamCodec.of(MineViewPayload::write, MineViewPayload::read);

    private static String bounded(String value, int max) {
        return value == null ? "" : value.length() > max ? value.substring(0, max) : value;
    }

    private static <T> List<T> capped(List<T> rows, int max) {
        return rows.size() > max ? rows.subList(0, max) : rows;
    }

    static void write(FriendlyByteBuf buf, MineViewPayload payload) {
        MineView view = payload.view;
        buf.writeVarInt(payload.menu);
        buf.writeBoolean(payload.exhibit);
        buf.writeUtf(bounded(payload.message, MAX_KEY_CHARS), MAX_KEY_CHARS);
        buf.writeBoolean(payload.good);
        buf.writeUtf(bounded(view.name(), MAX_NAME_CHARS), MAX_NAME_CHARS);
        buf.writeBoolean(view.manage());
        buf.writeBoolean(view.enabled());
        buf.writeVarInt(view.headLevel());
        buf.writeBoolean(view.open());
        buf.writeVarInt(view.depth());
        buf.writeVarInt(view.maxDepth());
        buf.writeVarInt(view.shaftDepth());
        buf.writeBoolean(view.digging());
        buf.writeVarInt(view.status().ordinal());
        buf.writeUtf(bounded(view.ore(), MAX_ID_CHARS), MAX_ID_CHARS);
        buf.writeVarInt(view.bonus());
        buf.writeVarInt(view.cap());
        buf.writeVarLong(view.dug());
        List<MineView.Ore> ores = capped(view.ores(), MineView.MAX_ORES);
        buf.writeVarInt(ores.size());
        for (MineView.Ore ore : ores) {
            buf.writeUtf(bounded(ore.id().toString(), MAX_ID_CHARS), MAX_ID_CHARS);
            buf.writeUtf(bounded(ore.icon().toString(), MAX_ID_CHARS), MAX_ID_CHARS);
            buf.writeUtf(bounded(ore.name(), MAX_KEY_CHARS), MAX_KEY_CHARS);
        }
        List<MineView.Floor> floors = capped(view.floors(), MineView.MAX_FLOORS);
        buf.writeVarInt(floors.size());
        for (MineView.Floor floor : floors) {
            buf.writeVarInt(floor.depth());
            buf.writeVarInt(floor.percent());
            buf.writeBoolean(floor.reachable());
        }
        List<MineView.Seen> finds = capped(view.finds(), MineView.MAX_FINDS);
        buf.writeVarInt(finds.size());
        for (MineView.Seen find : finds) {
            buf.writeVarInt(find.id());
            buf.writeBoolean(find.crystal());
            buf.writeVarInt(find.depth());
            buf.writeBoolean(find.opened());
        }
    }

    static MineViewPayload read(FriendlyByteBuf buf) {
        int menu = buf.readVarInt();
        boolean exhibit = buf.readBoolean();
        String message = buf.readUtf(MAX_KEY_CHARS);
        boolean good = buf.readBoolean();
        String name = buf.readUtf(MAX_NAME_CHARS);
        boolean manage = buf.readBoolean();
        boolean enabled = buf.readBoolean();
        int head = buf.readVarInt();
        boolean open = buf.readBoolean();
        int depth = buf.readVarInt();
        int maxDepth = buf.readVarInt();
        int shaft = buf.readVarInt();
        boolean digging = buf.readBoolean();
        int state = buf.readVarInt();
        MineCycle.Status[] states = MineCycle.Status.values();
        String wanted = buf.readUtf(MAX_ID_CHARS);
        int bonus = buf.readVarInt();
        int cap = buf.readVarInt();
        long dug = buf.readVarLong();
        List<MineView.Ore> ores = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, MineView.MAX_ORES); left > 0; left--) {
            Identifier id = Identifier.tryParse(buf.readUtf(MAX_ID_CHARS));
            Identifier icon = Identifier.tryParse(buf.readUtf(MAX_ID_CHARS));
            String key = buf.readUtf(MAX_KEY_CHARS);
            if (id != null && icon != null) {
                ores.add(new MineView.Ore(id, icon, key));
            }
        }
        List<MineView.Floor> floors = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, MineView.MAX_FLOORS); left > 0; left--) {
            floors.add(new MineView.Floor(buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));
        }
        List<MineView.Seen> finds = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, MineView.MAX_FINDS); left > 0; left--) {
            finds.add(new MineView.Seen(buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readBoolean()));
        }
        return new MineViewPayload(menu, exhibit, message, good, new MineView(name, manage, enabled, head, open,
                depth, maxDepth, shaft, digging, states[state >= 0 && state < states.length ? state : 0], wanted,
                bonus, cap, dug, List.copyOf(ores), List.copyOf(floors), List.copyOf(finds)));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
