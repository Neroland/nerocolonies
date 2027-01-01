package za.co.neroland.nerocolonies.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Client &rarr; server: one change a player asked for on a tagged machine's screen. Since 1.14.0. Nothing in it is
 * trusted, and it names no machine: that is the one of the sender's own open menu. See {@link MachineIntents}.
 *
 * @param menu    the container id of the menu the player acted in
 * @param op      one of the {@code OP_*} codes
 * @param text    an item id, a {@code #tag} or the name of a side
 * @param flag    whether a line is fuel, or whether a switch is on
 * @param number  how much to keep, or which side is meant (0 input, 1 fuel, 2 output)
 * @param reserve what a line leaves in storage
 */
public record MachineIntentPayload(int menu, int op, String text, boolean flag, int number, int reserve)
        implements CustomPacketPayload {

    /** Keep {@code number} of {@code text} in the machine; 0 takes the line off. */
    public static final int OP_LINE = 0;
    public static final int OP_FACE = 1;
    public static final int OP_OUTPUT = 2;
    public static final int OP_POWER = 3;
    /** Put the suggested settings back. */
    public static final int OP_SUGGEST = 4;
    /** Take the tag off. */
    public static final int OP_UNTAG = 5;

    private static final int OP_COUNT = 6;

    static final int MAX_TEXT_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<MachineIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "machine_intent"));
    //?} else {
    /*public static final Type<MachineIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "machine_intent"), MachineIntentPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, MachineIntentPayload> STREAM_CODEC =
            StreamCodec.of(MachineIntentPayload::write, MachineIntentPayload::read);

    public MachineIntentPayload {
        text = text == null ? "" : text.length() > MAX_TEXT_CHARS ? text.substring(0, MAX_TEXT_CHARS) : text;
    }

    /** Whether the op is one this jar knows. */
    public boolean validOp() {
        return this.op >= 0 && this.op < OP_COUNT;
    }

    static void write(FriendlyByteBuf buf, MachineIntentPayload payload) {
        buf.writeVarInt(payload.menu);
        buf.writeVarInt(payload.op);
        buf.writeUtf(payload.text, MAX_TEXT_CHARS);
        buf.writeBoolean(payload.flag);
        buf.writeVarInt(payload.number);
        buf.writeVarInt(payload.reserve);
    }

    static MachineIntentPayload read(FriendlyByteBuf buf) {
        return new MachineIntentPayload(buf.readVarInt(), buf.readVarInt(), buf.readUtf(MAX_TEXT_CHARS),
                buf.readBoolean(), buf.readVarInt(), buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
