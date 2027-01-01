package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.designs.Design;
import za.co.neroland.nerocolonies.colony.designs.DesignProblem;
import za.co.neroland.nerocolonies.colony.designs.DesignView;

/**
 * Server &rarr; client: a colony's own designs, for its Design Book. Since 1.16.0. Names of designs and files, sizes
 * and counts; never a player and never a place.
 *
 * @param menu    the container id of the menu it is for
 * @param message the language key of an answer, or empty
 * @param good    whether the answer is a success
 */
public record DesignViewPayload(int menu, String message, boolean good, DesignView view)
        implements CustomPacketPayload {

    static final int MAX_DESIGNS = 64;
    static final int MAX_MATERIALS = 256;
    static final int MAX_PROBLEMS = 64;
    static final int MAX_TRADES = 128;
    static final int MAX_FILES = 64;

    private static final int MAX_NAME_CHARS = 64;
    private static final int MAX_KEY_CHARS = 128;
    private static final int MAX_ID_CHARS = 256;

    //? if >=1.20.5 {
    public static final Type<DesignViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "design_view"));
    //?} else {
    /*public static final Type<DesignViewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "design_view"), DesignViewPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, DesignViewPayload> STREAM_CODEC =
            StreamCodec.of(DesignViewPayload::write, DesignViewPayload::read);

    private static void text(FriendlyByteBuf buf, String value, int max) {
        buf.writeUtf(value == null ? "" : value.length() > max ? value.substring(0, max) : value, max);
    }

    private static <T> void list(FriendlyByteBuf buf, List<T> rows, int max, Consumer<T> each) {
        int size = Math.min(rows.size(), max);
        buf.writeVarInt(size);
        for (int i = 0; i < size; i++) {
            each.accept(rows.get(i));
        }
    }

    private static <T> List<T> list(FriendlyByteBuf buf, int max, Supplier<T> each) {
        int size = buf.readVarInt();
        List<T> out = new ArrayList<>();
        for (int i = 0; i < size && i < max; i++) {
            out.add(each.get());
        }
        return List.copyOf(out);
    }

    private static <E extends Enum<E>> E pick(E[] values, int ordinal) {
        return values[ordinal >= 0 && ordinal < values.length ? ordinal : 0];
    }

    private static void size(FriendlyByteBuf buf, DesignView.Size size) {
        buf.writeVarInt(size.width());
        buf.writeVarInt(size.height());
        buf.writeVarInt(size.depth());
        buf.writeVarInt(size.blocks());
    }

    private static DesignView.Size size(FriendlyByteBuf buf) {
        return new DesignView.Size(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    static void write(FriendlyByteBuf buf, DesignViewPayload payload) {
        DesignView view = payload.view;
        buf.writeVarInt(payload.menu);
        text(buf, payload.message, MAX_KEY_CHARS);
        buf.writeBoolean(payload.good);
        text(buf, view.name(), MAX_NAME_CHARS);
        buf.writeBoolean(view.manage());
        buf.writeBoolean(view.enabled());
        buf.writeVarInt(view.limit());
        buf.writeVarInt(view.largest());
        buf.writeVarInt(view.highest());
        list(buf, view.designs(), MAX_DESIGNS, row -> {
            buf.writeVarLong(row.number());
            text(buf, row.name(), MAX_NAME_CHARS);
            buf.writeVarInt(row.purpose().ordinal());
            text(buf, row.trade(), MAX_ID_CHARS);
            list(buf, row.levels(), Design.MAX_LEVELS, size -> size(buf, size));
            buf.writeVarInt(row.standing());
        });
        DesignView.Marks marks = view.marks();
        buf.writeBoolean(marks != null);
        if (marks != null) {
            buf.writeVarInt(marks.width());
            buf.writeVarInt(marks.height());
            buf.writeVarInt(marks.depth());
            buf.writeVarInt(marks.front() + 1);
        }
        text(buf, view.setup().name(), MAX_NAME_CHARS);
        buf.writeVarInt(view.setup().purpose().ordinal());
        text(buf, view.setup().trade(), MAX_ID_CHARS);
        buf.writeVarLong(view.setup().after());
        DesignView.Draft draft = view.draft();
        buf.writeBoolean(draft != null);
        if (draft != null) {
            list(buf, draft.levels(), Design.MAX_LEVELS, size -> size(buf, size));
            buf.writeVarInt(draft.leftOut());
            list(buf, draft.problems(), MAX_PROBLEMS, problem -> {
                buf.writeVarInt(problem.level());
                buf.writeVarInt(problem.problem().ordinal());
                buf.writeVarInt(problem.count());
            });
        }
        buf.writeVarLong(view.chosen());
        buf.writeVarInt(view.level());
        list(buf, view.bill(), MAX_MATERIALS, material -> {
            buf.writeVarInt(BuiltInRegistries.ITEM.getId(BuiltInRegistries.ITEM.getValue(material.item())));
            buf.writeVarInt(material.count());
            buf.writeVarInt(material.have());
        });
        list(buf, view.trades(), MAX_TRADES, trade -> text(buf, trade.toString(), MAX_ID_CHARS));
        list(buf, view.files(), MAX_FILES, file -> text(buf, file, MAX_NAME_CHARS));
    }

    static DesignViewPayload read(FriendlyByteBuf buf) {
        int menu = buf.readVarInt();
        String message = buf.readUtf(MAX_KEY_CHARS);
        boolean good = buf.readBoolean();
        String name = buf.readUtf(MAX_NAME_CHARS);
        boolean manage = buf.readBoolean();
        boolean enabled = buf.readBoolean();
        int limit = buf.readVarInt();
        int largest = buf.readVarInt();
        int highest = buf.readVarInt();
        List<DesignView.Row> designs = list(buf, MAX_DESIGNS, () -> new DesignView.Row(buf.readVarLong(),
                buf.readUtf(MAX_NAME_CHARS), pick(Design.Purpose.values(), buf.readVarInt()),
                buf.readUtf(MAX_ID_CHARS), list(buf, Design.MAX_LEVELS, () -> size(buf)), buf.readVarInt()));
        DesignView.Marks marks = !buf.readBoolean() ? null : new DesignView.Marks(buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt() - 1);
        DesignView.Setup setup = new DesignView.Setup(buf.readUtf(MAX_NAME_CHARS),
                pick(Design.Purpose.values(), buf.readVarInt()), buf.readUtf(MAX_ID_CHARS), buf.readVarLong());
        DesignView.Draft draft = !buf.readBoolean() ? null : new DesignView.Draft(
                list(buf, Design.MAX_LEVELS, () -> size(buf)), buf.readVarInt(),
                list(buf, MAX_PROBLEMS, () -> new DesignView.Problem(buf.readVarInt(),
                        pick(DesignProblem.values(), buf.readVarInt()), buf.readVarInt())));
        long chosen = buf.readVarLong();
        int level = buf.readVarInt();
        List<DesignView.Material> bill = list(buf, MAX_MATERIALS, () -> new DesignView.Material(
                BuiltInRegistries.ITEM.getKey(BuiltInRegistries.ITEM.byId(buf.readVarInt())), buf.readVarInt(),
                buf.readVarInt()));
        List<Identifier> trades = list(buf, MAX_TRADES, () -> {
            Identifier trade = Identifier.tryParse(buf.readUtf(MAX_ID_CHARS));
            return trade == null ? Identifier.withDefaultNamespace("air") : trade;
        });
        List<String> files = list(buf, MAX_FILES, () -> buf.readUtf(MAX_NAME_CHARS));
        return new DesignViewPayload(menu, message, good, new DesignView(name, manage, enabled, limit, largest,
                highest, designs, marks, setup, draft, chosen, level, bill, trades, files));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
