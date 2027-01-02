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

import za.co.neroland.nerocolonies.client.ClientSchoolView;
import za.co.neroland.nerocolonies.colony.school.SchoolView;
import za.co.neroland.nerocolonies.menu.SchoolBoardMenu;
import za.co.neroland.nerocolonies.network.SchoolIntentPayload;
import za.co.neroland.nerocolonies.network.SchoolViewPayload;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * The School Board's screen (since 2.0.0): everybody in the colony with their trade, talent and what they learn, and
 * a page to pick the trade somebody shall learn. It draws the server's last {@link SchoolViewPayload}, sends what is
 * clicked back as a {@link SchoolIntentPayload} and decides nothing. A control registers its click area as it is drawn.
 */
public class SchoolBoardScreen extends NeroColoniesScreen<SchoolBoardMenu> {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 224;
    private static final int ACCENT = 0xFF6FBF8F;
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
    private static final int GRID_COLUMNS = 2;
    private static final int GRID_ROWS = 5;
    private static final int CELL_H = 19;
    private static final int GOLD = 0xFFFFD36B;

    /** What fills the card: everybody, or the page that asks for a trade. */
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

    /** A trade that can be picked, with its name for the search. {@code id} is empty for none. */
    private record Found(String id, Component name, Identifier icon, int free) {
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
    private List<SchoolView.Trade> searchedIn = List.of();
    private List<Found> found = List.of();
    private int gridRow;

    /** Who the trade is picked for. */
    private int chosen = -1;

    public SchoolBoardScreen(SchoolBoardMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, ACCENT, WIDTH, HEIGHT);
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    /** Opens the page that lists the trades for one Neran. */
    public void showTrades(int neran) {
        this.chosen = neran;
        turnTo(Page.PICK, "");
    }

    /** Scrolls the list so that the row with this number is on top. */
    public void scrollTo(int row) {
        this.scroll = HEAD_H + row * ROW_H;
    }

    @Nullable
    private SchoolViewPayload payload() {
        return ClientSchoolView.get(this.menu.containerId);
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
        if (this.field != null) {
            this.fieldText = this.field.getValue();
        }
        SchoolViewPayload payload = payload();
        if (this.page != Page.LIST && (payload == null || !payload.view().manage() && !payload.exhibit())) {
            turnTo(Page.LIST, "");
        }
        if (this.page == Page.PICK && payload != null
                && (!this.fieldText.equals(this.searched) || this.searchedIn != payload.view().trades())) {
            search(this.fieldText, payload.view().trades());
        }
    }

    // --- sending ------------------------------------------------------------

    private void send(int neran, String trade) {
        Services.NETWORK.sendToServer(new SchoolIntentPayload(this.menu.containerId, neran, trade));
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
        SchoolViewPayload payload = payload();
        clampedLabel(g, payload == null ? this.title
                : Component.translatable("gui.nerocolonies.school.title_of", payload.view().name()), this.titleLabelX,
                this.titleLabelY, WIDTH - 16, TITLE);
        if (payload == null) {
            clampedCentered(g, Component.translatable("gui.nerocolonies.orders.loading"), CARD_X,
                    CARD_RIGHT - CARD_X, (CARD_Y + CARD_BOTTOM) / 2 - 4, SUBTLE);
            return;
        }
        drawBar(g, payload.view());
        switch (this.page) {
            case PICK -> drawPick(g, payload.view());
            default -> drawList(g, payload);
        }
        drawFooter(g, payload);
        drawTip(g);
    }

    /** The line above the card: the School, its teacher and its chairs. */
    private void drawBar(GuiGraphicsExtractor g, SchoolView view) {
        Component left = view.level() == 0 ? Component.translatable("gui.nerocolonies.school.none")
                : Component.translatable("gui.nerocolonies.school.level", view.level());
        clampedLabel(g, left, CARD_X + 2, BAR_Y + 2, 90, view.level() == 0 ? WARN : TITLE);
        Component right = !view.enabled() ? Component.translatable("gui.nerocolonies.school.off")
                : view.level() == 0 ? Component.empty()
                : Component.translatable(view.teacher() ? "gui.nerocolonies.school.teacher"
                        : "gui.nerocolonies.school.no_teacher", view.seats());
        int x = CARD_X + 96;
        labelRight(g, Component.literal(clamp(right.getString(), CARD_RIGHT - x)), x, CARD_RIGHT - 2 - x, BAR_Y + 2,
                view.enabled() && view.teacher() ? GOOD : WARN);
    }

    /** The line under the card: what the last click did, or why nothing can be clicked. */
    private void drawFooter(GuiGraphicsExtractor g, SchoolViewPayload payload) {
        String key = ClientSchoolView.message();
        int color = ClientSchoolView.messageGood() ? GOOD : BAD;
        if (key.isEmpty()) {
            color = SUBTLE;
            if (payload.exhibit()) {
                key = "gui.nerocolonies.trade.exhibit";
            } else if (!payload.view().manage()) {
                key = "gui.nerocolonies.school.look_only";
            }
        }
        if (!key.isEmpty()) {
            cut(g, Component.translatable(key), CARD_X + 2, HEIGHT - 12, CARD_RIGHT - CARD_X - 4, color);
        }
    }

    // --- the scrolling list -------------------------------------------------

    private void drawList(GuiGraphicsExtractor g, SchoolViewPayload payload) {
        this.clipTop = VIEW_TOP;
        this.clipBottom = VIEW_BOTTOM;
        this.scroll = Math.max(0, Math.min(this.scroll, this.contentHeight - (VIEW_BOTTOM - VIEW_TOP)));
        int top = VIEW_TOP - this.scroll;
        g.enableScissor(this.leftPos + CARD_X, this.topPos + VIEW_TOP, this.leftPos + CARD_RIGHT,
                this.topPos + VIEW_BOTTOM);
        int end = drawPeople(g, top, payload.view());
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

    // --- everybody ----------------------------------------------------------

    private static final int HEAD_H = 0;
    private static final int ROW_H = 45;

    private int drawPeople(GuiGraphicsExtractor g, int start, SchoolView view) {
        int y = start;
        if (view.people().isEmpty()) {
            cardTop(g, y, ACCENT);
            return note(g, y + 4, "gui.nerocolonies.school.nobody", SUBTLE);
        }
        for (SchoolView.Person one : view.people()) {
            if (y + ROW_H > VIEW_TOP && y < VIEW_BOTTOM) {
                drawPerson(g, y, view, one);
            }
            y += ROW_H;
        }
        return y;
    }

    private void drawPerson(GuiGraphicsExtractor g, int top, SchoolView view, SchoolView.Person one) {
        cardTop(g, top, one.master() ? GOLD : one.child() ? ACCENT : PANEL_EDGE);
        strip(g, top + 4, ROW_H - 7);
        int y = top + 5;
        icon(g, one.icon(), IN_X - 1, y);
        int right = IN_X + IN_W;
        if (one.entity() >= 0) {
            Component teach = Component.translatable("gui.nerocolonies.school.teach");
            right -= buttonWidth(teach);
            press(g, right, y, buttonWidth(teach), teach, view.manage() && view.enabled() && view.level() > 0,
                    Component.translatable("gui.nerocolonies.school.teach.tip"), shift -> showTrades(one.entity()));
        }
        int x = IN_X + 20;
        Component name = personName(one);
        cut(g, name, x, y, 82, one.master() ? GOLD : TITLE);
        Component work = one.child() ? Component.translatable("gui.nerocolonies.school.child")
                : one.trade().isEmpty() ? Component.translatable("gui.nerocolonies.school.no_trade")
                : Component.translatable(one.master() ? "gui.nerocolonies.school.master"
                        : "gui.nerocolonies.school.trade", Component.translatable(one.trade()), one.level());
        cut(g, work, x + 86, y, right - 4 - x - 86, one.master() ? GOLD : SUBTLE);
        y += 11;
        Component talent = one.talent().isEmpty() ? Component.translatable(one.child()
                ? "gui.nerocolonies.school.leans.not" : "gui.nerocolonies.school.talent.none")
                : Component.translatable(one.child() ? "gui.nerocolonies.school.leans"
                        : "gui.nerocolonies.school.talent", Component.translatable(one.talent()));
        cut(g, talent, x, y, right - 4 - x, one.talent().isEmpty() ? MUTED : SUBTLE);
        y += 11;
        Component now;
        int color = SUBTLE;
        if (!one.wish().isEmpty()) {
            now = Component.translatable("gui.nerocolonies.school.learns", Component.translatable(one.wish()));
            color = WARN;
        } else if (!one.mentor().isEmpty()) {
            now = Component.translatable("gui.nerocolonies.school.beside", Component.translatable(one.mentor()));
            color = GOOD;
        } else {
            now = Component.empty();
        }
        Component state = one.state() == SchoolView.State.NONE ? Component.empty()
                : Component.translatable(one.state().key());
        int width = Math.min(110, this.font.width(state.getString()));
        int edge = IN_X + IN_W;
        cut(g, state, edge - width, y, width, ACCENT);
        cut(g, now, x, y, edge - width - 6 - x, color);
        if (!one.child() && !one.trade().isEmpty() && one.entity() >= 0) {
            hGauge(g, x, y + 11, IN_X + IN_W - x, 3, frac(one.percent(), 100),
                    one.master() ? GOLD : one.wish().isEmpty() ? GOOD : WARN);
            hint(x, y + 10, IN_X + IN_W - x, 5, Component.translatable(!one.wish().isEmpty()
                    ? "gui.nerocolonies.school.percent.learns" : one.master() ? "gui.nerocolonies.school.percent.master"
                    : "gui.nerocolonies.school.percent.level", one.percent()));
        }
    }

    /** The generated name, or what the Neran in the world is called, which never went over the wire for this. */
    private Component personName(SchoolView.Person one) {
        if (!one.name().isEmpty()) {
            return Component.translatable(one.name());
        }
        net.minecraft.world.level.Level level = this.minecraft == null ? null : this.minecraft.level;
        net.minecraft.world.entity.Entity found = level == null || one.entity() < 0 ? null
                : level.getEntity(one.entity());
        return found instanceof za.co.neroland.nerocolonies.entity.ColonistEntity ? found.getName()
                : Component.translatable("gui.nerocolonies.school.unnamed");
    }

    // --- picking a trade ----------------------------------------------------

    private void pick(Found trade) {
        send(this.chosen, trade.id);
        turnTo(Page.LIST, "");
    }

    /** The trades whose name or id has the text in it; with no text, also none at all. */
    private void search(String text, List<SchoolView.Trade> trades) {
        this.searched = text;
        this.searchedIn = trades;
        String wanted = text.trim().toLowerCase(Locale.ROOT);
        List<Found> hits = new ArrayList<>();
        if (wanted.isEmpty()) {
            hits.add(new Found("", Component.translatable("gui.nerocolonies.school.pick.none"),
                    Identifier.withDefaultNamespace("barrier"), 0));
        }
        for (SchoolView.Trade trade : trades) {
            Component name = Component.translatable(trade.name());
            if (wanted.isEmpty() || trade.id().toString().contains(wanted)
                    || name.getString().toLowerCase(Locale.ROOT).contains(wanted)) {
                hits.add(new Found(trade.id().toString(), name, trade.icon(), trade.free()));
            }
        }
        this.found = hits;
    }

    private int gridRows() {
        return (this.found.size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
    }

    private void drawPick(GuiGraphicsExtractor g, SchoolView view) {
        Component who = view.people().stream().filter(one -> one.entity() == this.chosen).findFirst()
                .map(this::personName).orElse(Component.translatable("gui.nerocolonies.school.unnamed"));
        cut(g, Component.translatable("gui.nerocolonies.school.pick", who), IN_X, CARD_Y + 6, IN_W, TITLE);
        cut(g, Component.translatable("gui.nerocolonies.school.pick.about"), IN_X, CARD_Y + 17, IN_W, SUBTLE);
        this.gridRow = Math.max(0, Math.min(this.gridRow, gridRows() - GRID_ROWS));
        int width = (IN_W - 4) / GRID_COLUMNS;
        for (int i = 0; i < GRID_COLUMNS * GRID_ROWS; i++) {
            int index = this.gridRow * GRID_COLUMNS + i;
            if (index >= this.found.size()) {
                break;
            }
            int x = IN_X + i % GRID_COLUMNS * (width + 4);
            int y = GRID_Y + i / GRID_COLUMNS * CELL_H;
            Found trade = this.found.get(index);
            boolean over = within(this.hoverX, this.hoverY, x, y, width, CELL_H - 1);
            fill(g, x, y, x + width, y + CELL_H - 1, over ? SLOT_BEVEL : SLOT_FILL);
            icon(g, trade.icon, x + 1, y + 1);
            cut(g, trade.name, x + 21, y + 5, width - 21 - 20, TITLE);
            if (trade.free > 0) {
                labelRight(g, Component.literal("+" + trade.free), x + width - 20, 18, y + 5, GOOD);
                hint(x + width - 20, y, 20, CELL_H - 1,
                        Component.translatable("gui.nerocolonies.school.pick.free", trade.free));
            }
            this.hots.add(new Hot(x, y, width, CELL_H - 1, shift -> pick(trade)));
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
