package za.co.neroland.nerocolonies.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Client &rarr; server: one thing a player asked for on the Order Board's screen. Since 1.13.0. Nothing in it is
 * trusted, and the colony that acts is the one of the sender's own open menu. See {@link OrderIntents}.
 *
 * @param menu  the container id of the menu the player acted in
 * @param op    one of the {@code OP_*} codes
 * @param order the order's number, for everything but a new one
 * @param count how many
 * @param item  the item id of a new order
 */
public record OrderIntentPayload(int menu, int op, long order, int count, String item)
        implements CustomPacketPayload {

    /** Make {@code count} of {@code item} once. */
    public static final int OP_ONCE = 0;
    /** Keep {@code count} of {@code item} in stock. */
    public static final int OP_KEEP = 1;
    public static final int OP_CANCEL = 2;
    public static final int OP_UP = 3;
    public static final int OP_DOWN = 4;
    /** Change an order to {@code count}. */
    public static final int OP_CHANGE = 5;

    private static final int OPS = 6;

    private static final int MAX_ID_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<OrderIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "order_intent"));
    //?} else {
    /*public static final Type<OrderIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "order_intent"), OrderIntentPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, OrderIntentPayload> STREAM_CODEC =
            StreamCodec.of(OrderIntentPayload::write, OrderIntentPayload::read);

    public OrderIntentPayload {
        item = item == null ? "" : item.length() > MAX_ID_CHARS ? item.substring(0, MAX_ID_CHARS) : item;
    }

    /** Whether the op is one this jar knows. */
    public boolean validOp() {
        return this.op >= 0 && this.op < OPS;
    }

    static void write(FriendlyByteBuf buf, OrderIntentPayload payload) {
        buf.writeVarInt(payload.menu);
        buf.writeVarInt(payload.op);
        buf.writeVarLong(payload.order);
        buf.writeVarInt(payload.count);
        buf.writeUtf(payload.item, MAX_ID_CHARS);
    }

    static OrderIntentPayload read(FriendlyByteBuf buf) {
        return new OrderIntentPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarInt(),
                buf.readUtf(MAX_ID_CHARS));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
