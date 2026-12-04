package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Server &rarr; client: what one colony needs, for the "Show colony needs" overlay. Since 1.0.0.
 *
 * <p>Sent only to a player who switched the overlay on for a colony they are a member of (see
 * {@link NeedsHud}). It carries the colony's id (so the client can ask again after a reconnect), its
 * name and the top of its needs list, the same lines the beacon's Needs tab shows. Nothing about any
 * player is in it.
 *
 * <p>{@code present == false} means "stop": the colony is gone, the player is no longer a member, or
 * they switched the overlay off.
 */
public record NeedsHudPayload(boolean present, String colonyId, String name,
        List<ColonySnapshotPayload.NeedLine> needs) implements CustomPacketPayload {

    /** Lines the overlay shows at most. */
    public static final int MAX_LINES = 6;

    private static final int MAX_ID_CHARS = 256;
    private static final int MAX_NAME_CHARS = 64;

    public static final NeedsHudPayload STOP = new NeedsHudPayload(false, "", "", List.of());

    //? if >=1.20.5 {
    public static final Type<NeedsHudPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "needs_hud"));
    //?} else {
    /*public static final Type<NeedsHudPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "needs_hud"), NeedsHudPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, NeedsHudPayload> STREAM_CODEC =
            StreamCodec.of(NeedsHudPayload::write, NeedsHudPayload::read);

    public NeedsHudPayload {
        colonyId = colonyId == null ? "" : bounded(colonyId, MAX_ID_CHARS);
        name = name == null ? "" : bounded(name, MAX_NAME_CHARS);
        needs = needs == null ? List.of()
                : needs.size() > MAX_LINES ? List.copyOf(needs.subList(0, MAX_LINES)) : List.copyOf(needs);
    }

    private static String bounded(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    private static void write(RegistryFriendlyByteBuf buf, NeedsHudPayload payload) {
        buf.writeBoolean(payload.present);
        buf.writeUtf(payload.colonyId, MAX_ID_CHARS);
        buf.writeUtf(payload.name, MAX_NAME_CHARS);
        buf.writeVarInt(payload.needs.size());
        for (ColonySnapshotPayload.NeedLine line : payload.needs) {
            buf.writeUtf(line.label(), MAX_ID_CHARS);
            buf.writeUtf(line.nameKey(), MAX_ID_CHARS);
            buf.writeVarInt(line.have());
            buf.writeVarInt(line.needed());
            buf.writeVarInt(line.etaSoloMinutes());
            buf.writeBoolean(line.priority());
        }
    }

    private static NeedsHudPayload read(RegistryFriendlyByteBuf buf) {
        boolean present = buf.readBoolean();
        String colonyId = buf.readUtf(MAX_ID_CHARS);
        String name = buf.readUtf(MAX_NAME_CHARS);
        int count = Math.clamp(buf.readVarInt(), 0, MAX_LINES);
        List<ColonySnapshotPayload.NeedLine> needs = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            needs.add(new ColonySnapshotPayload.NeedLine(buf.readUtf(MAX_ID_CHARS), buf.readUtf(MAX_ID_CHARS),
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));
        }
        return new NeedsHudPayload(present, colonyId, name, needs);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
