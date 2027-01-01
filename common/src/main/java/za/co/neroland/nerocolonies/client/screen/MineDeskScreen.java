package za.co.neroland.nerocolonies.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
//? if >=1.21.9 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.client.ClientMineView;
import za.co.neroland.nerocolonies.colony.mine.MineCycle;
import za.co.neroland.nerocolonies.colony.mine.MineView;
import za.co.neroland.nerocolonies.menu.MineDeskMenu;
import za.co.neroland.nerocolonies.network.MineIntentPayload;
import za.co.neroland.nerocolonies.network.MineViewPayload;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * The Mine Desk's screen (since 2.0.0): how the Deep Mine stands, how deep it shall go, its levels and what the Miners
 * closed off, and a page to pick the ore they look for. It draws the server's last {@link MineViewPayload}, sends what
 * is clicked back as a {@link MineIntentPayload} and decides nothing. A control registers its click area as it is drawn.
 */
public class MineDeskScreen extends NeroColoniesScreen<MineDeskMenu> {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 224;
    private static final int ACCENT = 0xFFD98A4A;
    private static final int CARD = 0xFF182230;
    private static final int TIP_FILL = 0xFF0E151F;

    private static final int BAR_Y = 18;
    private static final int CARD_X = 6;
    private static final int CARD_Y = 35;
    private static final int CARD_RIGHT = WIDTH - 6;
    private static final int CARD_BOTTOM = HEIGHT - 17;
    private static final int VIEW_TOP = CARD_Y + 3;
    private static final int VIEW_BOTTOM = CARD_BOTTOM - 3;
    private static final int LIST_X = CARD_X + 3;
    /** Rows end here; the scroll bar has the rest. */
    private static final int LIST_W = CARD_RIGHT - 10 - LIST_X;
    /** Text and controls inside a row. */
    private static final int IN_X = LIST_X + 5;
    private static final int IN_W = LIST_W - 10;
    private static final int BUTTON_H = 12;

    private static final int FIELD_Y = CARD_Y + 30;
    private static final int GRID_Y = FIELD_Y + 22;
    private static final int GRID_COLUMNS = 14;
    private static final int GRID_ROWS = 5;
    private static final int[] STEPS = {-24, -8, 8, 24};

    /** What fills the card: the mine, or the page that asks for an ore. */
    private enum Page {
        LIST, PICK
    }

    /** A click area drawn this frame. */
    private record Hot(int x, int y, int width, int height, Press press) {
    }

    @FunctionalInterface
    private interface Press {
        void run(boolean shift);
    }

    /** Something that can be picked, with its name for the search. */
    private record Found(String id, Component name, ItemStack stack) {
    }

    private final List<Hot> hots = new ArrayList<>();

    private Page page = Page.LIST;
    private int scroll;
    private int contentHeight;
    private int clipTop;
    private int clipBottom = HEIGHT;
    @Nullable
    private Component tip;

    @Nullable
    private EditBox field;
    private String fieldText = "";
    @Nullable
    private String searched;
    private List<MineView.Ore> searchedIn = List.of();
    private List<Found> found = List.of();
    private int gridRow;

    /** Giving the mine up asks once more: for how many more ticks. */
    private int confirmTicks;

    public MineDeskScreen(MineDeskMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, ACCENT, WIDTH, HEIGHT);
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    /** Opens the page that lists the ores, with a search text. */
    public void showOres(String text) {
        turnTo(Page.PICK, text);
    }

    @Nullable
    private MineViewPayload payload() {
        return ClientMineView.get(this.menu.containerId);
    }

    // --- life cycle ---------------------------------------------------------

    @Override
    protected void init() {
        super.init();
        this.field = new EditBox(this.font, this.leftPos + IN_X, this.topPos + FIELD_Y, IN_W, 14,
                Component.translatable("gui.nerocolonies.trade.field"));
        this.field.setMaxLength(64);
        this.field.setBordered(true);
        this.field.setValue(this.fieldText);
        this.addRenderableWidget(this.field);
        updateField();
    }

    private void updateField() {
        if (this.field == null) {
            return;
        }
        boolean show = this.page != Page.LIST;
        //? if >=26.4 {
        this.field.setVisible(show);
        //?} else {
        /*this.field.visible = show;
        *///?}
        this.field.active = show;
        if (show) {
            this.field.setHint(Component.translatable("gui.nerocolonies.orders.pick.hint"));
            setFocused(this.field);
            this.field.setFocused(true);
        } else {
            this.field.setFocused(false);
            if (getFocused() == this.field) {
                setFocused(null);
            }
        }
    }

    private void turnTo(Page next, String text) {
        this.page = next;
        this.fieldText = text;
        this.searched = null;
        this.gridRow = 0;
        if (this.field != null) {
            this.field.setValue(text);
        }
        updateField();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        this.confirmTicks = Math.max(0, this.confirmTicks - 1);
        if (this.field != null) {
            this.fieldText = this.field.getValue();
        }
        MineViewPayload payload = payload();
        if (this.page != Page.LIST && (payload == null || !payload.view().manage() && !payload.exhibit())) {
            turnTo(Page.LIST, "");
        }
        if (this.page == Page.PICK && payload != null
                && (!this.fieldText.equals(this.searched) || this.searchedIn != payload.view().ores())) {
            search(this.fieldText, payload.view().ores());
        }
    }

    // --- sending ------------------------------------------------------------

    private void send(int op, int number, String ore) {
        Services.NETWORK.sendToServer(new MineIntentPayload(this.menu.containerId, op, number, ore));
    }

    // --- frame --------------------------------------------------------------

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

    /** The card is painted under the widgets, so the text field of a page shows on top of it. */
    @Override
    protected void paintTrays(GuiGraphicsExtractor g) {
        fill(g, CARD_X - 1, CARD_Y - 1, CARD_RIGHT + 1, CARD_BOTTOM + 1, INK);
        fill(g, CARD_X, CARD_Y, CARD_RIGHT, CARD_BOTTOM, this.page == Page.LIST ? TROUGH : CARD);
    }

    private void fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        g.fill(this.leftPos + x0, this.topPos + y0, this.leftPos + x1, this.topPos + y1, color);
    }

    @Override
    protected void extractForeground(GuiGraphicsExtractor g) {
        this.hots.clear();
        this.tip = null;
        this.clipTop = 0;
        this.clipBottom = HEIGHT;
        MineViewPayload payload = payload();
        clampedLabel(g, payload == null ? this.title
                : Component.translatable("gui.nerocolonies.mine.title_of", payload.view().name()), this.titleLabelX,
                this.titleLabelY, WIDTH - 16, TITLE);
        if (payload == null) {
            clampedCentered(g, Component.translatable("gui.nerocolonies.orders.loading"), CARD_X,
                    CARD_RIGHT - CARD_X, (CARD_Y + CARD_BOTTOM) / 2 - 4, SUBTLE);
            return;
        }
        drawBar(g, payload.view());
        switch (this.page) {
            case PICK -> drawPick(g);
            default -> drawList(g, payload);
        }
        drawFooter(g, payload);
        drawTip(g);
    }

    /** The line above the card: start or stop, and how much was dug. */
    private void drawBar(GuiGraphicsExtractor g, MineView view) {
        int x = CARD_X;
        if (view.open()) {
            String key = view.digging() ? "gui.nerocolonies.mine.stop" : "gui.nerocolonies.mine.start";
            Component text = Component.translatable(key);
            press(g, x, BAR_Y, buttonWidth(text), text, view.manage() && (view.enabled() || view.digging()),
                    Component.translatable(key + ".tip"), shift -> send(
                            view.digging() ? MineIntentPayload.OP_STOP : MineIntentPayload.OP_START, 0, ""));
            x += buttonWidth(text) + 4;
            Component close = Component.translatable(this.confirmTicks > 0 ? "gui.nerocolonies.trade.sure"
                    : "gui.nerocolonies.mine.close");
            press(g, x, BAR_Y, buttonWidth(close), close, view.manage(),
                    Component.translatable("gui.nerocolonies.mine.close.tip"), shift -> close());
            x += buttonWidth(close) + 8;
        } else {
            Component text = Component.translatable("gui.nerocolonies.mine.open");
            press(g, x, BAR_Y, buttonWidth(text), text, view.manage() && view.enabled() && view.headLevel() > 0,
                    Component.translatable("gui.nerocolonies.mine.open.tip"),
                    shift -> send(MineIntentPayload.OP_OPEN, 0, ""));
            x += buttonWidth(text) + 8;
        }
        int room = CARD_RIGHT - x;
        Component right = view.open() ? Component.translatable("gui.nerocolonies.mine.dug", view.dug())
                : Component.translatable("gui.nerocolonies.mine.head", view.headLevel());
        labelRight(g, Component.literal(clamp(right.getString(), room)), x, room, BAR_Y + 2, SUBTLE);
    }

    /** The first click asks, the second within three seconds gives the mine up. */
    private void close() {
        if (this.confirmTicks > 0) {
            this.confirmTicks = 0;
            send(MineIntentPayload.OP_CLOSE, 0, "");
        } else {
            this.confirmTicks = 60;
        }
    }

    /** The line under the card: what the last click did, or why nothing can be clicked. */
    private void drawFooter(GuiGraphicsExtractor g, MineViewPayload payload) {
        String key = ClientMineView.message();
        int color = ClientMineView.messageGood() ? GOOD : BAD;
        if (key.isEmpty()) {
            color = SUBTLE;
            if (payload.exhibit()) {
                key = "gui.nerocolonies.trade.exhibit";
            } else if (!payload.view().manage()) {
                key = "gui.nerocolonies.mine.look_only";
            }
        }
        if (!key.isEmpty()) {
            cut(g, Component.translatable(key), CARD_X + 2, HEIGHT - 12, CARD_RIGHT - CARD_X - 4, color);
        }
    }

    // --- the scrolling list -------------------------------------------------

    private void drawList(GuiGraphicsExtractor g, MineViewPayload payload) {
        this.clipTop = VIEW_TOP;
        this.clipBottom = VIEW_BOTTOM;
        this.scroll = Math.max(0, Math.min(this.scroll, this.contentHeight - (VIEW_BOTTOM - VIEW_TOP)));
        int top = VIEW_TOP - this.scroll;
        g.enableScissor(this.leftPos + CARD_X, this.topPos + VIEW_TOP, this.leftPos + CARD_RIGHT,
                this.topPos + VIEW_BOTTOM);
        int end = drawMine(g, top, payload.view());
        g.disableScissor();
        this.contentHeight = end - top;
        int room = VIEW_BOTTOM - VIEW_TOP;
        if (this.contentHeight > room) {
            int x = CARD_RIGHT - 5;
            int size = Math.max(12, room * room / this.contentHeight);
            int y = VIEW_TOP + (room - size) * this.scroll / Math.max(1, this.contentHeight - room);
            fill(g, x, VIEW_TOP, x + 3, VIEW_BOTTOM, INK);
            fill(g, x, y, x + 3, y + size, PANEL_EDGE);
            this.hots.add(new Hot(CARD_RIGHT - 7, VIEW_TOP, 7, room, shift -> this.scroll =
                    (this.hoverY - VIEW_TOP) * this.contentHeight / room - room / 2));
        }
        this.clipTop = 0;
        this.clipBottom = HEIGHT;
    }

    /** One strip of a list card. Strips under each other make the card, whatever is in it. */
    private void strip(GuiGraphicsExtractor g, int y, int height) {
        fill(g, LIST_X, y, LIST_X + LIST_W, y + height, CARD);
    }

    /** The first strip of a card, with the accent edge on top. */
    private void cardTop(GuiGraphicsExtractor g, int y, int color) {
        strip(g, y, 4);
        fill(g, LIST_X, y, LIST_X + LIST_W, y + 1, color);
    }

    private int note(GuiGraphicsExtractor g, int y, String key, int color, Object... args) {
        List<String> lines = wrap(Component.translatable(key, args).getString(), IN_W, 9);
        strip(g, y, lines.size() * LINE + 6);
        for (int i = 0; i < lines.size(); i++) {
            label(g, Component.literal(lines.get(i)), IN_X, y + 4 + i * LINE, color);
        }
        return y + lines.size() * LINE + 9;
    }

    /** Text cut to a width, with the whole of it as a tip when something had to go. */
    private void cut(GuiGraphicsExtractor g, Component text, int x, int y, int width, int color) {
        clampedLabel(g, text, x, y, width, color);
        if (this.font.width(text.getString()) > width) {
            hint(x, y - 1, width, LINE, text);
        }
    }

    private void hint(int x, int y, int width, int height, Component text) {
        if (visible(this.hoverY) && within(this.hoverX, this.hoverY, x, y, width, height)) {
            this.tip = text;
        }
    }

    private boolean visible(double y) {
        return y >= this.clipTop && y < this.clipBottom;
    }

    private int buttonWidth(Component text) {
        return this.font.width(text.getString()) + 10;
    }

    /** A button that is also a click area. Outside the visible part of a list it is neither. */
    private void press(GuiGraphicsExtractor g, int x, int y, int width, Component text, boolean enabled,
            @Nullable Component help, Press press) {
        button(g, x, y, width, BUTTON_H, text, enabled);
        if (help != null) {
            hint(x, y, width, BUTTON_H, help);
        }
        int top = Math.max(y, this.clipTop);
        int bottom = Math.min(y + BUTTON_H, this.clipBottom);
        if (enabled && bottom > top) {
            this.hots.add(new Hot(x, top, width, bottom - top, press));
        }
    }

    private void icon(GuiGraphicsExtractor g, Identifier id, int x, int y) {
        ItemStack stack = stack(id);
        if (stack.isEmpty()) {
            label(g, Component.literal("?"), x + 5, y + 4, MUTED);
        } else {
            g.item(stack, this.leftPos + x, this.topPos + y);
        }
    }

    private static ItemStack stack(Identifier id) {
        return BuiltInRegistries.ITEM.containsKey(id) ? new ItemStack(BuiltInRegistries.ITEM.getValue(id))
                : ItemStack.EMPTY;
    }

    // --- the mine -----------------------------------------------------------

    private static int stateColor(MineCycle.Status state) {
        return switch (state) {
            case FRAME, SHAFT, LEVEL, DONE -> GOOD;
            case STOPPED, WAITING -> SUBTLE;
            case OFF, NO_HEAD, BLOCKED -> BAD;
            default -> WARN;
        };
    }

    private int drawMine(GuiGraphicsExtractor g, int start, MineView view) {
        int y = start;
        cardTop(g, y, stateColor(view.status()));
        y = note(g, y + 4, view.open() || !view.enabled() || view.headLevel() <= 0 ? view.status().key()
                : "gui.nerocolonies.mine.none", view.open() ? stateColor(view.status()) : SUBTLE);
        if (!view.open()) {
            cardTop(g, y, ACCENT);
            return note(g, y + 4, "gui.nerocolonies.mine.about", SUBTLE);
        }
        y = drawDepth(g, y, view);
        y = drawOre(g, y, view);
        y = drawFloors(g, y, view);
        return drawFinds(g, y, view);
    }

    private int drawDepth(GuiGraphicsExtractor g, int start, MineView view) {
        int y = start;
        cardTop(g, y, ACCENT);
        y += 4;
        strip(g, y, 31);
        int right = IN_X + IN_W;
        for (int i = STEPS.length - 1; i >= 0; i--) {
            int step = STEPS[i];
            int wanted = Math.max(16, Math.min(view.maxDepth(), view.depth() + step));
            Component text = Component.literal(step < 0 ? Integer.toString(step) : "+" + step);
            right -= 24;
            press(g, right, y, 24, text, view.manage() && wanted != view.depth(),
                    Component.translatable("gui.nerocolonies.mine.depth.tip"),
                    shift -> send(MineIntentPayload.OP_DEPTH, wanted, ""));
            right -= 3;
        }
        cut(g, Component.translatable("gui.nerocolonies.mine.depth", view.depth(), view.maxDepth()), IN_X, y + 2,
                right - 4 - IN_X, TITLE);
        cut(g, Component.translatable("gui.nerocolonies.mine.shaft", view.shaftDepth()), IN_X, y + 14, IN_W, SUBTLE);
        hGauge(g, IN_X, y + 25, IN_W, 4, frac(view.shaftDepth(), view.maxDepth()), ACCENT);
        return y + 34;
    }

    private int drawOre(GuiGraphicsExtractor g, int start, MineView view) {
        int y = start;
        cardTop(g, y, ACCENT);
        y += 4;
        strip(g, y, 30);
        MineView.Ore ore = view.ores().stream().filter(one -> one.id().toString().equals(view.ore())).findFirst()
                .orElse(null);
        Component choose = Component.translatable("gui.nerocolonies.mine.choose");
        int right = IN_X + IN_W - buttonWidth(choose);
        press(g, right, y + 2, buttonWidth(choose), choose, view.manage(),
                Component.translatable("gui.nerocolonies.mine.choose.tip"), shift -> showOres(""));
        if (ore != null) {
            Component any = Component.translatable("gui.nerocolonies.mine.any");
            right -= buttonWidth(any) + 3;
            press(g, right, y + 2, buttonWidth(any), any, view.manage(),
                    Component.translatable("gui.nerocolonies.mine.any.tip"),
                    shift -> send(MineIntentPayload.OP_ORE, 0, ""));
            icon(g, ore.icon(), IN_X, y + 3);
        }
        int textX = ore == null ? IN_X : IN_X + 22;
        cut(g, ore == null ? Component.translatable("gui.nerocolonies.mine.ore.any")
                : Component.translatable("gui.nerocolonies.mine.ore", oreName(ore)), textX, y + 4,
                right - 4 - textX, TITLE);
        cut(g, view.bonus() > 0 ? Component.translatable("gui.nerocolonies.mine.bonus", view.bonus())
                : Component.translatable("gui.nerocolonies.mine.bonus.none"), textX, y + 17, IN_X + IN_W - textX,
                view.bonus() > 0 ? GOOD : SUBTLE);
        return y + 33;
    }

    private int drawFloors(GuiGraphicsExtractor g, int start, MineView view) {
        int y = start;
        cardTop(g, y, ACCENT);
        y += 4;
        if (view.floors().isEmpty()) {
            return note(g, y, "gui.nerocolonies.mine.levels.none", SUBTLE);
        }
        for (MineView.Floor floor : view.floors()) {
            strip(g, y, 14);
            cut(g, Component.translatable("gui.nerocolonies.mine.level", floor.depth()), IN_X, y + 2, 120, TITLE);
            hGauge(g, IN_X + 126, y + 3, IN_W - 126 - 36, 6, frac(floor.percent(), 100),
                    floor.percent() >= 100 ? GOOD : ACCENT);
            labelRight(g, Component.translatable("gui.nerocolonies.value.percent", floor.percent()),
                    IN_X + IN_W - 32, 32, y + 2, SUBTLE);
            y += 14;
        }
        return y + 3;
    }

    private int drawFinds(GuiGraphicsExtractor g, int start, MineView view) {
        int y = start;
        cardTop(g, y, ACCENT);
        y += 4;
        if (view.finds().isEmpty()) {
            return note(g, y, "gui.nerocolonies.mine.finds.none", SUBTLE);
        }
        for (MineView.Seen find : view.finds()) {
            strip(g, y, 16);
            int right = IN_X + IN_W;
            if (!find.opened()) {
                Component open = Component.translatable("gui.nerocolonies.mine.find.open");
                right -= buttonWidth(open);
                press(g, right, y, buttonWidth(open), open, view.manage(),
                        Component.translatable("gui.nerocolonies.mine.find.open.tip"),
                        shift -> send(MineIntentPayload.OP_FIND, find.id(), ""));
            } else {
                Component opened = Component.translatable("gui.nerocolonies.mine.find.opened");
                int width = this.font.width(opened.getString());
                right -= width;
                label(g, opened, right, y + 2, GOOD);
            }
            cut(g, Component.translatable(find.crystal() ? "gui.nerocolonies.mine.find.crystal"
                    : "gui.nerocolonies.mine.find.cave", find.depth()), IN_X, y + 2, right - 6 - IN_X, TITLE);
            y += 16;
        }
        return y;
    }

    private static Component oreName(MineView.Ore ore) {
        if (!ore.name().isEmpty()) {
            return Component.translatable(ore.name());
        }
        ItemStack stack = stack(ore.icon());
        return stack.isEmpty() ? Component.literal(ore.id().getPath()) : stack.getHoverName();
    }

    // --- picking an ore -----------------------------------------------------

    private void pick(Found ore) {
        send(MineIntentPayload.OP_ORE, 0, ore.id);
        turnTo(Page.LIST, "");
    }

    /** The ores whose name or id has the text in it. */
    private void search(String text, List<MineView.Ore> ores) {
        this.searched = text;
        this.searchedIn = ores;
        String wanted = text.trim().toLowerCase(Locale.ROOT);
        List<Found> hits = new ArrayList<>();
        for (MineView.Ore ore : ores) {
            Component name = oreName(ore);
            if (wanted.isEmpty() || ore.id().toString().contains(wanted)
                    || name.getString().toLowerCase(Locale.ROOT).contains(wanted)) {
                hits.add(new Found(ore.id().toString(), name, stack(ore.icon())));
            }
        }
        this.found = hits;
    }

    private int gridRows() {
        return (this.found.size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
    }

    private void drawPick(GuiGraphicsExtractor g) {
        cut(g, Component.translatable("gui.nerocolonies.mine.pick"), IN_X, CARD_Y + 6, IN_W, TITLE);
        cut(g, Component.translatable("gui.nerocolonies.orders.pick.found", this.found.size(),
                this.searchedIn.size()), IN_X, CARD_Y + 17, IN_W, SUBTLE);
        this.gridRow = Math.max(0, Math.min(this.gridRow, gridRows() - GRID_ROWS));
        int x0 = IN_X + (IN_W - GRID_COLUMNS * SLOT) / 2 + 1;
        for (int i = 0; i < GRID_COLUMNS * GRID_ROWS; i++) {
            int index = this.gridRow * GRID_COLUMNS + i;
            int x = x0 + i % GRID_COLUMNS * SLOT;
            int y = GRID_Y + i / GRID_COLUMNS * SLOT;
            slotWell(g, x, y);
            if (index >= this.found.size()) {
                continue;
            }
            Found good = this.found.get(index);
            if (within(this.hoverX, this.hoverY, x - 1, y - 1, SLOT, SLOT)) {
                fill(g, x, y, x + 16, y + 16, SLOT_BEVEL);
                this.tip = good.name;
            }
            g.item(good.stack, this.leftPos + x, this.topPos + y);
            this.hots.add(new Hot(x - 1, y - 1, SLOT, SLOT, shift -> pick(good)));
        }
        int bottom = CARD_BOTTOM - BUTTON_H - 4;
        Component back = Component.translatable("gui.nerocolonies.trade.back");
        press(g, IN_X, bottom, buttonWidth(back), back, true, null, shift -> turnTo(Page.LIST, ""));
        if (gridRows() > GRID_ROWS) {
            labelRight(g, Component.translatable("gui.nerocolonies.value.ratio", this.gridRow + 1,
                    gridRows() - GRID_ROWS + 1), IN_X + 80, IN_W - 80, bottom + 2, SUBTLE);
        }
    }

    // --- tip ----------------------------------------------------------------

    private void drawTip(GuiGraphicsExtractor g) {
        if (this.tip == null) {
            return;
        }
        List<String> lines = wrap(this.tip.getString(), 170, 6);
        if (lines.isEmpty()) {
            return;
        }
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, this.font.width(line));
        }
        width += 8;
        int height = lines.size() * LINE + 5;
        int x = Math.max(2, Math.min(WIDTH - 2 - width, this.hoverX + 10));
        int y = this.hoverY - height - 4;
        if (y < 2) {
            y = Math.min(HEIGHT - 2 - height, this.hoverY + 14);
        }
        // Items are drawn on a layer of their own on some versions: a new layer keeps the tip on top.
        //? if >=1.21.6 {
        g.nextStratum();
        //?} else {
        /*g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 300.0F);
        *///?}
        fill(g, x - 1, y - 1, x + width + 1, y + height + 1, INK);
        fill(g, x, y, x + width, y + height, TIP_FILL);
        fill(g, x, y, x + width, y + 1, ACCENT);
        for (int i = 0; i < lines.size(); i++) {
            label(g, Component.literal(lines.get(i)), x + 4, y + 4 + i * LINE, TITLE);
        }
        //? if <1.21.6 {
        /*g.pose().popPose();
        *///?}
    }

    // --- input --------------------------------------------------------------

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x() - this.leftPos;
        double y = event.y() - this.topPos;
        if (event.button() == 0) {
            for (Hot hot : List.copyOf(this.hots)) {
                if (within(x, y, hot.x, hot.y, hot.width, hot.height)) {
                    hot.press.run(event.hasShiftDown());
                    return true;
                }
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
        if (this.page == Page.PICK) {
            this.gridRow += turn;
        } else if (this.page == Page.LIST) {
            this.scroll += turn * 18;
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.page != Page.LIST && this.field != null) {
            if (event.isEscape()) {
                turnTo(Page.LIST, "");
                return true;
            }
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                if (!this.found.isEmpty()) {
                    pick(this.found.get(0));
                }
                return true;
            }
            if (this.field.canConsumeInput()) {
                //? if >=1.21.9 {
                this.field.keyPressed(event);
                //?} else {
                /*this.field.keyPressed(event.key(), event.scancode(), event.modifiers());
                *///?}
                return true;
            }
        }
        return super.keyPressed(event);
    }
}
