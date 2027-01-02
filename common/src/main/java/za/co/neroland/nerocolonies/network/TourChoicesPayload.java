package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.tour.TourDesk;

/**
 * Clientbound (since 2.0.0): which tours the open tour screen offers.
 *
 * @param menu   the container id of the menu
 * @param colony the colony's name
 * @param answer the language key that answers the player's last click, or empty
 * @param places how many stops the full tour has; 0 when there is nothing to show
 */
public record TourChoicesPayload(int menu, String colony, String answer, int places, List<TourDesk.Trade> trades,
        List<String> mods) implements CustomPacketPayload {

    private static final int MAX_CHARS = 256;
    private static final int MAX_ROWS = 128;

    //? if >=1.20.5 {
    public static final Type<TourChoicesPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "tour_choices"));
    //?} else {
    /*public static final Type<TourChoicesPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "tour_choices"), TourChoicesPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, TourChoicesPayload> STREAM_CODEC =
            StreamCodec.of(TourChoicesPayload::write, TourChoicesPayload::read);

    public TourChoicesPayload {
        trades = List.copyOf(trades);
        mods = List.copyOf(mods);
    }

    static void write(FriendlyByteBuf buf, TourChoicesPayload payload) {
        buf.writeVarInt(payload.menu);
        text(buf, payload.colony);
        text(buf, payload.answer);
        buf.writeVarInt(payload.places);
        int trades = Math.min(MAX_ROWS, payload.trades.size());
        buf.writeVarInt(trades);
        for (TourDesk.Trade trade : payload.trades.subList(0, trades)) {
            text(buf, trade.id());
            text(buf, trade.nameKey());
        }
        int mods = Math.min(MAX_ROWS, payload.mods.size());
        buf.writeVarInt(mods);
        payload.mods.subList(0, mods).forEach(mod -> text(buf, mod));
    }

    static TourChoicesPayload read(FriendlyByteBuf buf) {
        int menu = buf.readVarInt();
        String colony = buf.readUtf(MAX_CHARS);
        String answer = buf.readUtf(MAX_CHARS);
        int places = buf.readVarInt();
        List<TourDesk.Trade> trades = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, MAX_ROWS); left > 0; left--) {
            trades.add(new TourDesk.Trade(buf.readUtf(MAX_CHARS), buf.readUtf(MAX_CHARS)));
        }
        List<String> mods = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, MAX_ROWS); left > 0; left--) {
            mods.add(buf.readUtf(MAX_CHARS));
        }
        return new TourChoicesPayload(menu, colony, answer, places, trades, mods);
    }

    private static void text(FriendlyByteBuf buf, String text) {
        buf.writeUtf(text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) : text, MAX_CHARS);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
