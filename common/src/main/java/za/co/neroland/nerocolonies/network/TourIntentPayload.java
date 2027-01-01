package za.co.neroland.nerocolonies.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * Serverbound (since 2.0.0): what a player wants of the colony tour. The server checks all of it again.
 *
 * @param op   {@link #OPEN}, {@link #START}, {@link #NEXT} or {@link #STOP}
 * @param menu the container id of the menu it was clicked in; 0 for the panel's keys
 * @param kind what the tour is about: {@code full}, {@code trade} or {@code mod}
 * @param what the trade or the mod
 */
public record TourIntentPayload(int op, int menu, String kind, String what) implements CustomPacketPayload {

    public static final int OPEN = 0;
    public static final int START = 1;
    public static final int NEXT = 2;
    public static final int STOP = 3;

    private static final int MAX_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<TourIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "tour_intent"));
    //?} else {
    /*public static final Type<TourIntentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "tour_intent"), TourIntentPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, TourIntentPayload> STREAM_CODEC =
            StreamCodec.of(TourIntentPayload::write, TourIntentPayload::read);

    public static TourIntentPayload of(int op) {
        return new TourIntentPayload(op, 0, "", "");
    }

    static void write(FriendlyByteBuf buf, TourIntentPayload payload) {
        buf.writeVarInt(payload.op);
        buf.writeVarInt(payload.menu);
        buf.writeUtf(payload.kind, MAX_CHARS);
        buf.writeUtf(payload.what, MAX_CHARS);
    }

    static TourIntentPayload read(FriendlyByteBuf buf) {
        return new TourIntentPayload(buf.readVarInt(), buf.readVarInt(), buf.readUtf(MAX_CHARS),
                buf.readUtf(MAX_CHARS));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
