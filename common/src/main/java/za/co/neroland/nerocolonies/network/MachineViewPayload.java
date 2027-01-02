package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.machines.MachineView;
import za.co.neroland.nerocolonies.content.MachinePresetRules;

/**
 * Server &rarr; client: the tagged machine the player has open. Since 1.14.0. It names no player and no place.
 *
 * @param menu    the container id it belongs to
 * @param message the language key of the answer to the player's last click, or empty
 * @param good    whether that answer is a success
 */
public record MachineViewPayload(int menu, String message, boolean good, MachineView view)
        implements CustomPacketPayload {

    private static final int MAX_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<MachineViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "machine_view"));
    //?} else {
    /*public static final Type<MachineViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "machine_view"), MachineViewPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, MachineViewPayload> STREAM_CODEC =
            StreamCodec.of(MachineViewPayload::write, MachineViewPayload::read);

    static void write(FriendlyByteBuf buf, MachineViewPayload payload) {
        MachineView view = payload.view;
        buf.writeVarInt(payload.menu);
        text(buf, payload.message);
        buf.writeBoolean(payload.good);
        text(buf, view.block().toString());
        text(buf, view.status());
        text(buf, view.waiting());
        int lines = Math.min(MachinePresetRules.MAX_LINES, view.lines().size());
        buf.writeVarInt(lines);
        for (MachineView.Line line : view.lines().subList(0, lines)) {
            text(buf, line.target());
            buf.writeBoolean(line.fuel());
            buf.writeVarInt(line.keep());
            buf.writeVarInt(line.reserve());
            buf.writeVarInt(line.inside());
            buf.writeVarInt(line.stored());
        }
        text(buf, view.inputFace());
        text(buf, view.fuelFace());
        text(buf, view.outputFace());
        buf.writeBoolean(view.output());
        buf.writeBoolean(view.power());
        buf.writeBoolean(view.container());
        buf.writeBoolean(view.energy());
        buf.writeBoolean(view.preset());
        buf.writeBoolean(view.manage());
        buf.writeVarInt(view.count());
        buf.writeVarInt(view.cap());
    }

    static MachineViewPayload read(FriendlyByteBuf buf) {
        int menu = buf.readVarInt();
        String message = buf.readUtf(MAX_CHARS);
        boolean good = buf.readBoolean();
        Identifier block = Identifier.tryParse(buf.readUtf(MAX_CHARS));
        String status = buf.readUtf(MAX_CHARS);
        String waiting = buf.readUtf(MAX_CHARS);
        int count = Math.max(0, Math.min(MachinePresetRules.MAX_LINES, buf.readVarInt()));
        List<MachineView.Line> lines = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            lines.add(new MachineView.Line(buf.readUtf(MAX_CHARS), buf.readBoolean(), buf.readVarInt(),
                    buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
        }
        return new MachineViewPayload(menu, message, good, new MachineView(
                block == null ? Identifier.withDefaultNamespace("air") : block, status, waiting, lines,
                buf.readUtf(MAX_CHARS), buf.readUtf(MAX_CHARS), buf.readUtf(MAX_CHARS), buf.readBoolean(),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean(),
                buf.readVarInt(), buf.readVarInt()));
    }

    private static void text(FriendlyByteBuf buf, String text) {
        buf.writeUtf(text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) : text, MAX_CHARS);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
