package za.co.neroland.nerocolonies.network;

import java.util.UUID;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Client &rarr; server: one thing a player asked for on the Trade Dock's screen. Since 1.10.0.
 *
 * <p>Nothing in it is trusted. The colony that acts is the one of the sender's own open menu, never
 * one named here; {@link #other} is only the colony at the far end. See {@link TradeIntents}.
 *
 * @param menu   the container id of the menu the player acted in
 * @param op     one of the {@code OP_*} codes
 * @param other  the other colony, for links and new lanes
 * @param lane   the lane's number, for everything about a lane
 * @param number an amount, a price, a party size, or 1 and 0 for on and off
 * @param text   an item id, a colony name or an expedition id
 */
public record TradeIntentPayload(int menu, int op, UUID other, long lane, long number, String text)
        implements CustomPacketPayload {

    /** Link with the colony called {@code text}. */
    public static final int OP_LINK_NAME = 0;
    /** Link with {@code other}, or say yes to it. */
    public static final int OP_LINK = 1;
    /** End the link with {@code other}, take a request back or turn one down. */
    public static final int OP_UNLINK = 2;
    public static final int OP_LANE_OPEN = 3;
    public static final int OP_LANE_CLOSE = 4;
    /** Keep {@code number} of the item {@code text} at the other end; 0 takes the order off. */
    public static final int OP_ORDER = 5;
    public static final int OP_RESERVE = 6;
    /** The sender's price per item. */
    public static final int OP_PRICE = 7;
    /** The most the receiver pays per item. */
    public static final int OP_PAY = 8;
    public static final int OP_PAUSE = 9;
    /** Send {@code number} Nerans on the expedition {@code text}. */
    public static final int OP_EXPEDITION = 10;

    private static final int OP_COUNT = 11;

    static final int MAX_TEXT_CHARS = 256;

    /** Stands for "no colony" in {@link #other}. */
    public static final UUID NOBODY = new UUID(0L, 0L);

    //? if >=1.20.5 {
    public static final Type<TradeIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "trade_intent"));
    //?} else {
    /*public static final Type<TradeIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "trade_intent"), TradeIntentPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, TradeIntentPayload> STREAM_CODEC =
            StreamCodec.of(TradeIntentPayload::write, TradeIntentPayload::read);

    public TradeIntentPayload {
        other = other == null ? NOBODY : other;
        text = text == null ? "" : text.length() > MAX_TEXT_CHARS ? text.substring(0, MAX_TEXT_CHARS) : text;
    }

    /** Whether the op is one this jar knows. Never trust a number off the wire. */
    public boolean validOp() {
        return this.op >= 0 && this.op < OP_COUNT;
    }

    static void write(FriendlyByteBuf buf, TradeIntentPayload payload) {
        buf.writeVarInt(payload.menu);
        buf.writeVarInt(payload.op);
        buf.writeUUID(payload.other);
        buf.writeVarLong(payload.lane);
        buf.writeVarLong(payload.number);
        buf.writeUtf(payload.text, MAX_TEXT_CHARS);
    }

    static TradeIntentPayload read(FriendlyByteBuf buf) {
        return new TradeIntentPayload(buf.readVarInt(), buf.readVarInt(), buf.readUUID(), buf.readVarLong(),
                buf.readVarLong(), buf.readUtf(MAX_TEXT_CHARS));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
