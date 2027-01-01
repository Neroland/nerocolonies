package za.co.neroland.nerocolonies.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=1.21.9 {
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import za.co.neroland.nerocolonies.client.ClientTour;
import za.co.neroland.nerocolonies.menu.TourMenu;
import za.co.neroland.nerocolonies.network.TourChoicesPayload;
import za.co.neroland.nerocolonies.network.TourIntentPayload;
import za.co.neroland.nerocolonies.platform.Services;

/** Picks a colony tour (since 2.0.0): all of it, one trade or one mod. The server offers and starts them. */
public class TourScreen extends NeroColoniesScreen<TourMenu> {

    private static final int WIDTH = 268;
    private static final int HEIGHT = 206;
    private static final int ACCENT = 0xFFF2B13C;

    private static final int LEFT = 8;
    private static final int RIGHT = WIDTH - 8;
    private static final int FULL_Y = 20;
    private static final int FULL_H = 30;
    private static final int LIST_Y = 68;
    private static final int ROW_H = 15;
    private static final int ROWS = 8;
    private static final int GAP = 8;
    private static final int COLUMN = (RIGHT - LEFT - GAP) / 2;

    /** Something to pick, with the name it is sorted by. */
    private record Entry(String kind, String what, Component name) {
    }

    private TourChoicesPayload shown;
    private List<Entry> trades = List.of();
    private List<Entry> mods = List.of();
    private int tradeTop;
    private int modTop;

    public TourScreen(TourMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, ACCENT, WIDTH, HEIGHT);
        this.titleLabelX = 8;
        this.titleLabelY = 5;
    }

    @Override
    protected boolean drawInventoryDivider() {
        return false;
    }

    @Override
    //? if >=26.4 {
    protected void extractLabels(GuiGraphicsExtractor extractor) {
    //?} else {
    /*protected void extractLabels(GuiGraphicsExtractor extractor, int mouseX, int mouseY) {
    *///?}
        // The title is drawn with the rest; there is no inventory to name.
    }

    private void fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        g.fill(this.leftPos + x0, this.topPos + y0, this.leftPos + x1, this.topPos + y1, color);
    }

    private void read(TourChoicesPayload payload) {
        if (payload == this.shown) {
            return;
        }
        this.shown = payload;
        List<Entry> found = new ArrayList<>();
        payload.trades().forEach(trade -> found.add(new Entry("trade", trade.id(),
                Component.translatable(trade.nameKey()))));
        found.sort(Comparator.comparing(entry -> entry.name.getString()));
        this.trades = List.copyOf(found);
        found.clear();
        payload.mods().forEach(mod -> found.add(new Entry("mod", mod, modName(mod))));
        found.sort(Comparator.comparing(entry -> entry.name.getString()));
        this.mods = List.copyOf(found);
    }

    /** Every Nero mod names itself on its creative tab. */
    private static Component modName(String mod) {
        String key = "itemGroup." + mod;
        return Language.getInstance().has(key) ? Component.translatable(key)
                : Component.literal(mod.isEmpty() ? mod : mod.substring(0, 1).toUpperCase(Locale.ROOT)
                        + mod.substring(1).replace('_', ' '));
    }

    @Override
    protected void extractForeground(GuiGraphicsExtractor g) {
        TourChoicesPayload payload = ClientTour.choices(this.menu.containerId);
        clampedLabel(g, payload == null ? this.title : Component.translatable("gui.nerocolonies.tour.title_of",
                payload.colony()), this.titleLabelX, this.titleLabelY, WIDTH - 16, TITLE);
        if (payload == null) {
            clampedCentered(g, Component.translatable("gui.nerocolonies.orders.loading"), LEFT, RIGHT - LEFT,
                    HEIGHT / 2, SUBTLE);
            return;
        }
        read(payload);
        boolean any = payload.places() > 0;
        boolean over = any && within(this.hoverX, this.hoverY, LEFT, FULL_Y, RIGHT - LEFT, FULL_H);
        fill(g, LEFT - 1, FULL_Y - 1, RIGHT + 1, FULL_Y + FULL_H + 1, INK);
        fill(g, LEFT, FULL_Y, RIGHT, FULL_Y + FULL_H, over ? SLOT_BEVEL : SLOT_FILL);
        fill(g, LEFT, FULL_Y, LEFT + 3, FULL_Y + FULL_H, any ? ACCENT : SUBTLE);
        flag(g, LEFT + 10, FULL_Y + 6);
        clampedLabel(g, Component.translatable("gui.nerocolonies.tour.full"), LEFT + 30, FULL_Y + 6, 200, TITLE);
        clampedLabel(g, any ? Component.translatable("gui.nerocolonies.tour.full.about", payload.places())
                : Component.translatable("message.nerocolonies.tour.nothing"), LEFT + 30, FULL_Y + 17, 212, SUBTLE);
        this.tradeTop = list(g, LEFT, "gui.nerocolonies.tour.trades", this.trades, this.tradeTop);
        this.modTop = list(g, LEFT + COLUMN + GAP, "gui.nerocolonies.tour.mods", this.mods, this.modTop);
        if (!payload.answer().isEmpty()) {
            clampedLabel(g, Component.translatable(payload.answer()), LEFT, HEIGHT - 13, RIGHT - LEFT, BAD);
        } else {
            clampedLabel(g, Component.translatable("gui.nerocolonies.tour.hint"), LEFT, HEIGHT - 13, RIGHT - LEFT,
                    SUBTLE);
        }
    }

    /** The guide's pennant. */
    private void flag(GuiGraphicsExtractor g, int x, int y) {
        fill(g, x, y, x + 2, y + 18, PANEL_EDGE);
        for (int i = 0; i < 6; i++) {
            fill(g, x + 2, y + i, x + 4 + 2 * i, y + i + 1, ACCENT);
            fill(g, x + 2, y + 10 - i, x + 4 + 2 * i, y + 11 - i, ACCENT);
        }
    }

    private int list(GuiGraphicsExtractor g, int x, String heading, List<Entry> entries, int top) {
        int first = Math.max(0, Math.min(top, entries.size() - ROWS));
        clampedLabel(g, Component.translatable(heading), x, LIST_Y - 11, COLUMN, ACCENT);
        fill(g, x - 1, LIST_Y - 1, x + COLUMN + 1, LIST_Y + ROWS * ROW_H + 1, INK);
        fill(g, x, LIST_Y, x + COLUMN, LIST_Y + ROWS * ROW_H, TROUGH);
        boolean bar = entries.size() > ROWS;
        int width = bar ? COLUMN - 5 : COLUMN;
        for (int i = 0; i < ROWS && first + i < entries.size(); i++) {
            int y = LIST_Y + i * ROW_H;
            boolean over = within(this.hoverX, this.hoverY, x, y, width, ROW_H);
            fill(g, x, y, x + width, y + ROW_H - 1, over ? SLOT_BEVEL : SLOT_FILL);
            clampedLabel(g, entries.get(first + i).name, x + 5, y + 3, width - 8, TITLE);
        }
        if (bar) {
            int room = ROWS * ROW_H;
            int size = Math.max(10, room * ROWS / entries.size());
            int y = LIST_Y + (room - size) * first / Math.max(1, entries.size() - ROWS);
            fill(g, x + COLUMN - 4, y, x + COLUMN - 1, y + size, PANEL_EDGE);
        }
        return first;
    }

    private void start(String kind, String what) {
        Services.NETWORK.sendToServer(new TourIntentPayload(TourIntentPayload.START, this.menu.containerId, kind, what));
    }

    private boolean click(List<Entry> entries, int top, int x, double atX, double atY) {
        for (int i = 0; i < ROWS && top + i < entries.size(); i++) {
            if (within(atX, atY, x, LIST_Y + i * ROW_H, COLUMN, ROW_H)) {
                Entry entry = entries.get(top + i);
                start(entry.kind, entry.what);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - this.leftPos;
        double y = event.y() - this.topPos;
        if (event.button() == 0 && this.shown != null) {
            if (within(x, y, LEFT, FULL_Y, RIGHT - LEFT, FULL_H) && this.shown.places() > 0) {
                start("full", "");
                return true;
            }
            if (click(this.trades, this.tradeTop, LEFT, x, y)
                    || click(this.mods, this.modTop, LEFT + COLUMN + GAP, x, y)) {
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    //? if >=1.20.2 {
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
    //?} else {
    /*@Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
    *///?}
        int turn = scrollY > 0.0D ? -1 : scrollY < 0.0D ? 1 : 0;
        if (mouseX - this.leftPos < LEFT + COLUMN + GAP / 2) {
            this.tradeTop += turn;
        } else {
            this.modTop += turn;
        }
        return true;
    }
}
