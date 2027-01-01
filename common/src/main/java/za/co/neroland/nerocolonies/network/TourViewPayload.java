package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.tour.Words;

/**
 * Clientbound (since 2.0.0): what the panel of a colony tour shows its guest. No player and no place is in it; the pin
 * in the world shows where the stop is.
 *
 * @param phase   {@link #OVER}, {@link #ON_THE_WAY} or {@link #HERE}
 * @param stop    which stop this is, from 1
 * @param name    what is shown
 * @param level   the level of the building, or 0
 * @param alike   how many of the kind the stop stands for
 * @param line    the key of the line that says what it does; when the tour is over, why
 * @param work    who works there now
 * @param trouble what needs attention; empty for anybody who is not a member
 * @param next    the next stop, or nothing at the last one
 * @param guide   {@link #ALONE}, {@link #GUIDED}, {@link #WAITS} or {@link #GUIDE_LEFT}
 */
public record TourViewPayload(int phase, int stop, int stops, Words name, int level, int alike, String line,
        List<Words> work, List<Words> trouble, Words next, int guide) implements CustomPacketPayload {

    public static final int OVER = 0;
    public static final int ON_THE_WAY = 1;
    public static final int HERE = 2;

    public static final int ALONE = 0;
    public static final int GUIDED = 1;
    public static final int WAITS = 2;
    public static final int GUIDE_LEFT = 3;

    private static final int MAX_CHARS = 256;
    private static final int MAX_ARGS = 4;
    private static final int MAX_LINES = 8;

    //? if >=1.20.5 {
    public static final Type<TourViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "tour_view"));
    //?} else {
    /*public static final Type<TourViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "tour_view"), TourViewPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, TourViewPayload> STREAM_CODEC =
            StreamCodec.of(TourViewPayload::write, TourViewPayload::read);

    public TourViewPayload {
        work = List.copyOf(work);
        trouble = List.copyOf(trouble);
    }

    public static TourViewPayload ended(String why) {
        return new TourViewPayload(OVER, 0, 0, Words.NONE, 0, 0, why, List.of(), List.of(), Words.NONE, ALONE);
    }

    static void write(FriendlyByteBuf buf, TourViewPayload view) {
        buf.writeVarInt(view.phase);
        buf.writeVarInt(view.stop);
        buf.writeVarInt(view.stops);
        words(buf, view.name);
        buf.writeVarInt(view.level);
        buf.writeVarInt(view.alike);
        text(buf, view.line);
        lines(buf, view.work);
        lines(buf, view.trouble);
        words(buf, view.next);
        buf.writeVarInt(view.guide);
    }

    static TourViewPayload read(FriendlyByteBuf buf) {
        return new TourViewPayload(Math.clamp(buf.readVarInt(), OVER, HERE), buf.readVarInt(), buf.readVarInt(),
                words(buf), buf.readVarInt(), buf.readVarInt(), buf.readUtf(MAX_CHARS), lines(buf), lines(buf),
                words(buf), Math.clamp(buf.readVarInt(), ALONE, GUIDE_LEFT));
    }

    private static void text(FriendlyByteBuf buf, String text) {
        buf.writeUtf(text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) : text, MAX_CHARS);
    }

    private static void words(FriendlyByteBuf buf, Words words) {
        text(buf, words.key());
        int args = Math.min(MAX_ARGS, words.args().size());
        buf.writeVarInt(args);
        words.args().subList(0, args).forEach(arg -> text(buf, arg));
    }

    private static Words words(FriendlyByteBuf buf) {
        String key = buf.readUtf(MAX_CHARS);
        List<String> args = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, MAX_ARGS); left > 0; left--) {
            args.add(buf.readUtf(MAX_CHARS));
        }
        return new Words(key, args);
    }

    private static void lines(FriendlyByteBuf buf, List<Words> lines) {
        int count = Math.min(MAX_LINES, lines.size());
        buf.writeVarInt(count);
        lines.subList(0, count).forEach(line -> words(buf, line));
    }

    private static List<Words> lines(FriendlyByteBuf buf) {
        List<Words> out = new ArrayList<>();
        for (int left = Math.clamp(buf.readVarInt(), 0, MAX_LINES); left > 0; left--) {
            out.add(words(buf));
        }
        return out;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
