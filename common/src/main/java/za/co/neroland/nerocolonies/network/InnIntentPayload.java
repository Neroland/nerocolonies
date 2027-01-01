package za.co.neroland.nerocolonies.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Client to server: something clicked on the Reception Desk's screen (since 2.0.0). Checked again on the server.
 *
 * @param action one of the numbers of {@link InnIntents}
 * @param guest  the number of the guest it is about, or 0
 */
public record InnIntentPayload(int menu, int action, int guest) implements CustomPacketPayload {

    //? if >=1.20.5 {
    public static final Type<InnIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "inn_intent"));
    //?} else {
    /*public static final Type<InnIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "inn_intent"), InnIntentPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, InnIntentPayload> STREAM_CODEC =
            StreamCodec.of(InnIntentPayload::write, InnIntentPayload::read);

    static void write(FriendlyByteBuf buf, InnIntentPayload payload) {
        buf.writeVarInt(payload.menu);
        buf.writeVarInt(payload.action);
        buf.writeInt(payload.guest);
    }

    static InnIntentPayload read(FriendlyByteBuf buf) {
        return new InnIntentPayload(buf.readVarInt(), buf.readVarInt(), buf.readInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
