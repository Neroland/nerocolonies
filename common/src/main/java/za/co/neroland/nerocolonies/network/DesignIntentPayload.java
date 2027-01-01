package za.co.neroland.nerocolonies.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerolandcore.plan.PlanCode;

/**
 * Client &rarr; server: one thing a player asked for in the Design Book. Since 1.16.0. Nothing in it is trusted, and
 * the colony that acts is the one of the sender's own open menu. See {@link DesignIntents}.
 *
 * @param menu   the container id of the menu the player acted in
 * @param op     one of the {@code OP_*} codes
 * @param number the design's number, or 0
 * @param level  a level of it, or a purpose's number for {@link #OP_SETUP}
 * @param text   a name, a file or a share code
 * @param trade  the trade of a workplace, for {@link #OP_SETUP}
 */
public record DesignIntentPayload(int menu, int op, long number, int level, String text, String trade)
        implements CustomPacketPayload {

    /** Draw what stands in the marked box. */
    public static final int OP_READ = 0;
    /** What the next design is: {@code text} its name, {@code level} its purpose, {@code number} what it follows. */
    public static final int OP_SETUP = 1;
    public static final int OP_ADD = 2;
    /** Show the materials of a design's level, or of the drawing for number 0. */
    public static final int OP_CHOOSE = 3;
    public static final int OP_DELETE = 4;
    public static final int OP_REMOVE_LEVEL = 5;
    /** Ask for the share code of a level. */
    public static final int OP_COPY = 6;
    /** Take the share code in {@code text} as the drawing. */
    public static final int OP_PASTE = 7;
    public static final int OP_SAVE = 8;
    /** Take the file named {@code text} as the drawing. */
    public static final int OP_LOAD = 9;
    public static final int OP_CLEAR = 10;

    private static final int OPS = 11;

    /** A code is the longest text there is, and it still fits what a client may send at once. */
    static final int MAX_TEXT = PlanCode.LONGEST_TEXT;
    private static final int MAX_ID_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<DesignIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "design_intent"));
    //?} else {
    /*public static final Type<DesignIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "design_intent"), DesignIntentPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, DesignIntentPayload> STREAM_CODEC =
            StreamCodec.of(DesignIntentPayload::write, DesignIntentPayload::read);

    public DesignIntentPayload {
        text = text == null || text.length() > MAX_TEXT ? "" : text;
        trade = trade == null || trade.length() > MAX_ID_CHARS ? "" : trade;
    }

    /** Whether the op is one this jar knows. */
    public boolean validOp() {
        return this.op >= 0 && this.op < OPS;
    }

    /** Whether it reads a whole building, which is more work than a click. */
    public boolean heavy() {
        return this.op == OP_READ || this.op == OP_ADD || this.op == OP_COPY || this.op == OP_PASTE
                || this.op == OP_SAVE || this.op == OP_LOAD;
    }

    static void write(FriendlyByteBuf buf, DesignIntentPayload payload) {
        buf.writeVarInt(payload.menu);
        buf.writeVarInt(payload.op);
        buf.writeVarLong(payload.number);
        buf.writeVarInt(payload.level);
        buf.writeUtf(payload.text, MAX_TEXT);
        buf.writeUtf(payload.trade, MAX_ID_CHARS);
    }

    static DesignIntentPayload read(FriendlyByteBuf buf) {
        return new DesignIntentPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarInt(),
                buf.readUtf(MAX_TEXT), buf.readUtf(MAX_ID_CHARS));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
