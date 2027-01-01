package za.co.neroland.nerocolonies.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Client &rarr; server: one thing a player asked for on the Mine Desk's screen (since 2.0.0). Nothing in it is
 * trusted, and the colony that acts is the one of the sender's own open menu. See {@link MineIntents}.
 *
 * @param menu   the container id of the menu the player acted in
 * @param op     one of the {@code OP_*} codes
 * @param number the depth, or the number of a find
 * @param ore    the ore to look for; empty for any
 */
public record MineIntentPayload(int menu, int op, int number, String ore) implements CustomPacketPayload {

    public static final int OP_OPEN = 0;
    public static final int OP_START = 1;
    public static final int OP_STOP = 2;
    public static final int OP_DEPTH = 3;
    public static final int OP_ORE = 4;
    public static final int OP_FIND = 5;
    public static final int OP_CLOSE = 6;

    private static final int OPS = 7;

    private static final int MAX_ID_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<MineIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "mine_intent"));
    //?} else {
    /*public static final Type<MineIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "mine_intent"), MineIntentPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, MineIntentPayload> STREAM_CODEC =
            StreamCodec.of(MineIntentPayload::write, MineIntentPayload::read);

    public MineIntentPayload {
        ore = ore == null ? "" : ore.length() > MAX_ID_CHARS ? ore.substring(0, MAX_ID_CHARS) : ore;
    }

    /** Whether the op is one this jar knows. */
    public boolean validOp() {
        return this.op >= 0 && this.op < OPS;
    }

    static void write(FriendlyByteBuf buf, MineIntentPayload payload) {
        buf.writeVarInt(payload.menu);
        buf.writeVarInt(payload.op);
        buf.writeVarInt(payload.number);
        buf.writeUtf(payload.ore, MAX_ID_CHARS);
    }

    static MineIntentPayload read(FriendlyByteBuf buf) {
        return new MineIntentPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readUtf(MAX_ID_CHARS));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
