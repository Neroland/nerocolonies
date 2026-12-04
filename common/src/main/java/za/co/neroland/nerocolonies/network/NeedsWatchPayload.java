package za.co.neroland.nerocolonies.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Client &rarr; server: switch the "Show colony needs" overlay on for one colony, or off. Since 1.0.0.
 *
 * <p>The colony id comes from the snapshot the client was sent; the server never trusts it beyond
 * looking it up and checking that the sender is a member (see {@link NeedsHud#watch}).
 */
public record NeedsWatchPayload(String colonyId, boolean on) implements CustomPacketPayload {

    private static final int MAX_ID_CHARS = 64;

    //? if >=1.20.5 {
    public static final Type<NeedsWatchPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "needs_watch"));
    //?} else {
    /*public static final Type<NeedsWatchPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "needs_watch"), NeedsWatchPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, NeedsWatchPayload> STREAM_CODEC =
            StreamCodec.of(NeedsWatchPayload::write, NeedsWatchPayload::read);

    public NeedsWatchPayload {
        colonyId = colonyId == null ? "" : colonyId.length() > MAX_ID_CHARS
                ? colonyId.substring(0, MAX_ID_CHARS) : colonyId;
    }

    private static void write(RegistryFriendlyByteBuf buf, NeedsWatchPayload payload) {
        buf.writeUtf(payload.colonyId, MAX_ID_CHARS);
        buf.writeBoolean(payload.on);
    }

    private static NeedsWatchPayload read(RegistryFriendlyByteBuf buf) {
        return new NeedsWatchPayload(buf.readUtf(MAX_ID_CHARS), buf.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
