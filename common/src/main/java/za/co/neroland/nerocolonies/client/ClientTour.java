package za.co.neroland.nerocolonies.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.tour.Words;
import za.co.neroland.nerocolonies.network.TourChoicesPayload;
import za.co.neroland.nerocolonies.network.TourIntentPayload;
import za.co.neroland.nerocolonies.network.TourViewPayload;
import za.co.neroland.nerocolonies.platform.Services;
import za.co.neroland.nerolandcore.client.notify.NeroNotifications;

/**
 * The client's side of the colony tour (since 2.0.0): the choices of the open tour screen, and the panel that says what
 * the guest is looking at. One key goes on to the next stop; with sneak held it ends the tour. The panel keeps its place
 * in Neroland Core's notification stack. Nothing is kept after the tour.
 */
public final class ClientTour {

    private static final int MARGIN = 4;
    private static final int PAD = 5;
    private static final int LINE = 10;
    private static final int TEXT = 176;
    private static final int WIDTH = TEXT + 2 * PAD + 2;

    private static final int FILL = 0xC8101820;
    private static final int EDGE = 0xFF2A3A4D;
    private static final int TRACK = 0xFF24323F;
    private static final int ACCENT = 0xFFF2B13C;
    private static final int TITLE = 0xFFFFF2D8;
    private static final int TEXT_COLOR = 0xFFD6ECFF;
    private static final int SUBTLE = 0xFF8DA0B4;
    private static final int WORK = 0xFF8FD6A4;
    private static final int TROUBLE = 0xFFFF9A6B;

    /** How long the last word of a tour stays. */
    private static final long GOODBYE_NANOS = 6_000_000_000L;

    //? if >=1.21.9 {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "nerocolonies"));
    //?} else {
    /*private static final String CATEGORY = "key.category.nerocolonies.nerocolonies";
    *///?}

    private static final int KEY_H = 72;
    private static final KeyMapping NEXT = new KeyMapping("key.nerocolonies.tour", KEY_H, CATEGORY);

    /** One row of the panel: text, colour and how far it is moved in. */
    private record Row(FormattedCharSequence text, int color, int indent, boolean dot) {
    }

    @Nullable
    private static volatile TourChoicesPayload choices;
    @Nullable
    private static volatile TourViewPayload view;
    private static volatile long viewAt;
    private static volatile int bottom;

    private ClientTour() {
    }

    static void init() {
        NeroNotifications.reserve(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "colony_tour"),
                NeroNotifications.Corner.TOP_LEFT, () -> bottom);
    }

    /** The keys each loader registers. */
    public static List<KeyMapping> keys() {
        return List.of(NEXT);
    }

    public static void accept(TourChoicesPayload payload) {
        choices = payload;
    }

    public static void accept(TourViewPayload payload) {
        view = payload;
        viewAt = System.nanoTime();
    }

    public static void clear() {
        choices = null;
        view = null;
        bottom = 0;
    }

    @Nullable
    public static TourChoicesPayload choices(int menu) {
        TourChoicesPayload now = choices;
        return now != null && now.menu() == menu ? now : null;
    }

    /** What the panel shows now, or null. */
    @Nullable
    public static TourViewPayload view() {
        TourViewPayload now = view;
        if (now != null && now.phase() == TourViewPayload.OVER && System.nanoTime() - viewAt > GOODBYE_NANOS) {
            view = null;
            return null;
        }
        return now;
    }

    // --- the panel --------------------------------------------------------------------

    static void render(GuiGraphicsExtractor g, int above, boolean hidden) {
        Minecraft mc = Minecraft.getInstance();
        TourViewPayload now = view();
        keys(mc, now);
        if (now == null || hidden || mc.player == null) {
            bottom = 0;
            return;
        }
        Font font = mc.font;
        List<Row> rows = rows(font, now);
        boolean over = now.phase() == TourViewPayload.OVER;
        int head = over ? 0 : LINE + 7;
        int y0 = above == 0 ? MARGIN : above + MARGIN;
        int height = PAD + head + rows.size() * LINE + PAD - 2;
        int x0 = MARGIN;
        g.fill(x0 - 1, y0 - 1, x0 + WIDTH + 1, y0 + height + 1, EDGE);
        g.fill(x0, y0, x0 + WIDTH, y0 + height, FILL);
        g.fill(x0, y0, x0 + 2, y0 + height, ACCENT);
        int x = x0 + PAD + 2;
        int y = y0 + PAD;
        if (!over) {
            g.text(font, Component.translatable("hud.nerocolonies.tour.title"), x, y, ACCENT, false);
            Component count = Component.translatable("gui.nerocolonies.value.ratio", now.stop(), now.stops());
            g.text(font, count, x0 + WIDTH - PAD - font.width(count), y, SUBTLE, false);
            int track = WIDTH - 2 * PAD - 2;
            g.fill(x, y + LINE, x + track, y + LINE + 2, TRACK);
            g.fill(x, y + LINE, x + track * now.stop() / Math.max(1, now.stops()), y + LINE + 2, ACCENT);
            y += head;
        }
        for (Row row : rows) {
            if (row.dot) {
                g.fill(x + 1, y + 3, x + 4, y + 6, row.color);
            }
            g.text(font, row.text, x + row.indent, y, row.color, false);
            y += LINE;
        }
        bottom = y0 + height + 1;
    }

    private static List<Row> rows(Font font, TourViewPayload now) {
        List<Row> rows = new ArrayList<>();
        if (now.phase() == TourViewPayload.OVER) {
            add(font, rows, Component.translatable(now.line()), TITLE, false);
            return rows;
        }
        Component name = now.name().text();
        if (now.level() > 1 || now.level() == 1 && now.phase() == TourViewPayload.HERE) {
            name = Component.translatable("hud.nerocolonies.tour.level", name, now.level());
        }
        add(font, rows, name, TITLE, false);
        if (now.phase() == TourViewPayload.ON_THE_WAY) {
            add(font, rows, Component.translatable("hud.nerocolonies.tour." + switch (now.guide()) {
                case TourViewPayload.GUIDED -> "follow";
                case TourViewPayload.WAITS -> "waits";
                case TourViewPayload.GUIDE_LEFT -> "guide_left";
                default -> "alone";
            }), SUBTLE, false);
        } else {
            add(font, rows, Component.translatable(now.line()), TEXT_COLOR, false);
            if (now.alike() > 1) {
                add(font, rows, Component.translatable("hud.nerocolonies.tour.alike", now.alike()), SUBTLE, false);
            }
            for (Words words : now.work()) {
                add(font, rows, words.text(), WORK, true);
            }
            if (!now.trouble().isEmpty()) {
                add(font, rows, Component.translatable("hud.nerocolonies.tour.trouble"), TROUBLE, false);
                for (Words words : now.trouble()) {
                    add(font, rows, words.text(), TROUBLE, true);
                }
            }
        }
        Component key = NEXT.getTranslatedKeyMessage();
        add(font, rows, now.next().isEmpty() ? Component.translatable("hud.nerocolonies.tour.last", key)
                : Component.translatable("hud.nerocolonies.tour.next", key, now.next().text()), SUBTLE, false);
        add(font, rows, Component.translatable("hud.nerocolonies.tour.stop", key), SUBTLE, false);
        return rows;
    }

    private static void add(Font font, List<Row> rows, Component text, int color, boolean dot) {
        int indent = dot ? 8 : 0;
        boolean first = true;
        for (FormattedCharSequence line : font.split((FormattedText) text, TEXT - indent)) {
            rows.add(new Row(line, color, indent, dot && first));
            first = false;
        }
    }

    private static void keys(Minecraft mc, @Nullable TourViewPayload now) {
        boolean pressed = false;
        while (NEXT.consumeClick()) {
            pressed = true;
        }
        if (pressed && now != null && now.phase() != TourViewPayload.OVER && mc.player != null) {
            Services.NETWORK.sendToServer(TourIntentPayload.of(
                    mc.player.isShiftKeyDown() ? TourIntentPayload.STOP : TourIntentPayload.NEXT));
        }
    }
}
