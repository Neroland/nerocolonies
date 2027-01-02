package za.co.neroland.nerocolonies.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Client &rarr; server: a player picked what a Neran shall learn on the School Board's screen (since 2.0.0). Nothing
 * in it is trusted, and the colony that acts is the one of the sender's own open menu. See {@link SchoolIntents}.
 *
 * @param menu  the container id of the menu the player acted in
 * @param neran the entity number of the Neran, as the view has it
 * @param trade the trade to learn; empty for none
 */
public record SchoolIntentPayload(int menu, int neran, String trade) implements CustomPacketPayload {

    private static final int MAX_ID_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<SchoolIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "school_intent"));
    //?} else {
    /*public static final Type<SchoolIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "school_intent"), SchoolIntentPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, SchoolIntentPayload> STREAM_CODEC =
            StreamCodec.of(SchoolIntentPayload::write, SchoolIntentPayload::read);

    public SchoolIntentPayload {
        trade = trade == null ? "" : trade.length() > MAX_ID_CHARS ? trade.substring(0, MAX_ID_CHARS) : trade;
    }

    static void write(FriendlyByteBuf buf, SchoolIntentPayload payload) {
        buf.writeVarInt(payload.menu);
        buf.writeVarInt(payload.neran);
        buf.writeUtf(payload.trade, MAX_ID_CHARS);
    }

    static SchoolIntentPayload read(FriendlyByteBuf buf) {
        return new SchoolIntentPayload(buf.readVarInt(), buf.readVarInt(), buf.readUtf(MAX_ID_CHARS));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
