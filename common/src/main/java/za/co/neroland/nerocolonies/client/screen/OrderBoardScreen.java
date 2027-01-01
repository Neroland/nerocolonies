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

import za.co.neroland.nerocolonies.client.ClientOrderView;
import za.co.neroland.nerocolonies.colony.orders.OrderCycle;
import za.co.neroland.nerocolonies.colony.orders.OrderView;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.menu.OrderBoardMenu;
import za.co.neroland.nerocolonies.network.OrderIntentPayload;
import za.co.neroland.nerocolonies.network.OrderViewPayload;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * The Order Board's screen (since 1.13.0): the colony's orders, a page to pick what it shall make, and a page for how
 * many. Like the Trade Dock's screen it draws the server's last {@link OrderViewPayload}, sends what is clicked back
 * as an {@link OrderIntentPayload} and decides nothing. A control registers its click area as it is drawn.
 */
public class OrderBoardScreen extends NeroColoniesScreen<OrderBoardMenu> {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 224;
    private static final int ACCENT = 0xFFE0B060;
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
    private static final int GRID_ROWS = 6;
    private static final int[] STEPS = {1, 16, 64};

    /** What fills the card: the orders, or one of the pages that ask for something. */
    private enum Page {
        LIST, PICK, NUMBER
    }

    /** A click area drawn this frame. */
    private record Hot(int x, int y, int width, int height, Press press) {
    }

    @FunctionalInterface
    private interface Press {
        void run(boolean shift);
    }

    /** Something that can be picked, with its name for the search. */
    private record Found(OrderView.Make make, ItemStack stack) {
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
    /** The item the number page is about, and the order it changes (0 for a new one). */
    @Nullable
    private Identifier item;
    private long changing;
    @Nullable
    private String searched;
    private List<OrderView.Make> searchedIn = List.of();
    private List<Found> found = List.of();
    private int gridRow;

    /** Cancelling asks once more: which order, and for how many more ticks. */
    private long confirm;
    private int confirmTicks;

    public OrderBoardScreen(OrderBoardMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, ACCENT, WIDTH, HEIGHT);
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    /** Opens the page that lists what can be made, with a search text. */
    public void showPicker(String text) {
        turnTo(Page.PICK, text);
    }

    /** Opens the page that asks how many of an item to make. */
    public void showAmount(Identifier wanted, int count) {
        this.item = wanted;
        this.changing = 0L;
        turnTo(Page.NUMBER, Integer.toString(count));
    }

    @Nullable
    private OrderViewPayload payload() {
        return ClientOrderView.get(this.menu.containerId);
    }

    private long largest() {
        OrderViewPayload payload = payload();
        return payload == null ? 0L : payload.view().largest();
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
            this.field.setHint(Component.translatable(this.page == Page.PICK ? "gui.nerocolonies.orders.pick.hint"
                    : "gui.nerocolonies.trade.number.hint"));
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
        if (this.confirmTicks > 0 && --this.confirmTicks == 0) {
            this.confirm = 0L;
        }
        if (this.field != null) {
            this.fieldText = this.field.getValue();
        }
        OrderViewPayload payload = payload();
        if (this.page != Page.LIST && (payload == null || !payload.view().manage() && !payload.exhibit())) {
            turnTo(Page.LIST, "");
        }
        if (this.page == Page.PICK
                && (!this.fieldText.equals(this.searched) || this.searchedIn != ClientOrderView.makes())) {
            search(this.fieldText);
        }
    }

    // --- sending ------------------------------------------------------------

    private void send(int op, long order, int count, String wanted) {
        Services.NETWORK.sendToServer(new OrderIntentPayload(this.menu.containerId, op, order, count, wanted));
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
        OrderViewPayload payload = payload();
        clampedLabel(g, payload == null ? this.title
                : Component.translatable("gui.nerocolonies.orders.title_of", payload.view().name()), this.titleLabelX,
                this.titleLabelY, WIDTH - 16, TITLE);
        if (payload == null) {
            clampedCentered(g, Component.translatable("gui.nerocolonies.orders.loading"), CARD_X,
                    CARD_RIGHT - CARD_X, (CARD_Y + CARD_BOTTOM) / 2 - 4, SUBTLE);
            return;
        }
        drawBar(g, payload.view());
        switch (this.page) {
            case PICK -> drawPick(g);
            case NUMBER -> drawNumber(g, payload.view());
            default -> drawList(g, payload);
        }
        drawFooter(g, payload);
        drawTip(g);
    }

    /** The line above the card: a new order, how many there are, and what waits at the counter. */
    private void drawBar(GuiGraphicsExtractor g, OrderView view) {
        Component text = Component.translatable("gui.nerocolonies.orders.new");
        int width = buttonWidth(text);
        press(g, CARD_X, BAR_Y, width, text, view.manage() && view.enabled() && view.orders().size() < view.limit(),
                Component.translatable("gui.nerocolonies.orders.new.tip"), shift -> showPicker(""));
        int x = CARD_X + width + 8;
        Component count = Component.translatable("gui.nerocolonies.orders.count", view.orders().size(), view.limit());
        cut(g, count, x, BAR_Y + 2, 80, SUBTLE);
        x += 86;
        int room = CARD_RIGHT - x;
        labelRight(g, Component.literal(clamp(Component.translatable(view.waiting() > 0
                ? "gui.nerocolonies.orders.waiting" : "gui.nerocolonies.orders.filled",
                view.waiting() > 0 ? view.waiting() : view.filled()).getString(), room)), x, room, BAR_Y + 2,
                view.waiting() > 0 ? GOOD : SUBTLE);
        if (view.waiting() > 0) {
            hint(x, BAR_Y, room, BUTTON_H, Component.translatable("gui.nerocolonies.orders.waiting.tip"));
        }
    }

    /** The line under the card: what the last click did, or why nothing can be clicked. */
    private void drawFooter(GuiGraphicsExtractor g, OrderViewPayload payload) {
        String key = ClientOrderView.message();
        int color = ClientOrderView.messageGood() ? GOOD : BAD;
        if (key.isEmpty()) {
            color = SUBTLE;
            if (payload.exhibit()) {
                key = "gui.nerocolonies.trade.exhibit";
            } else if (!payload.view().manage()) {
                key = "gui.nerocolonies.orders.look_only";
            } else if (!payload.view().counter()) {
                key = "gui.nerocolonies.orders.no_counter";
            }
        }
        if (!key.isEmpty()) {
            cut(g, Component.translatable(key), CARD_X + 2, HEIGHT - 12, CARD_RIGHT - CARD_X - 4, color);
        }
    }

    // --- the scrolling list -------------------------------------------------

    private void drawList(GuiGraphicsExtractor g, OrderViewPayload payload) {
        this.clipTop = VIEW_TOP;
        this.clipBottom = VIEW_BOTTOM;
        this.scroll = Math.max(0, Math.min(this.scroll, this.contentHeight - (VIEW_BOTTOM - VIEW_TOP)));
        int top = VIEW_TOP - this.scroll;
        g.enableScissor(this.leftPos + CARD_X, this.topPos + VIEW_TOP, this.leftPos + CARD_RIGHT,
                this.topPos + VIEW_BOTTOM);
        int end = drawOrders(g, top, payload.view());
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
        List<String> lines = wrap(Component.translatable(key, args).getString(), IN_W, 5);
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

    private static Component itemName(Identifier id) {
        ItemStack stack = stack(id);
        return stack.isEmpty() ? Component.literal(id.toString()) : stack.getHoverName();
    }

    // --- orders -------------------------------------------------------------

    private static int stateColor(OrderCycle.State state) {
        return switch (state) {
            case MAKING, STOCKED -> GOOD;
            case WAITING -> SUBTLE;
            case UNKNOWN -> BAD;
            default -> WARN;
        };
    }

    private int drawOrders(GuiGraphicsExtractor g, int start, OrderView view) {
        int y = start;
        if (!view.enabled()) {
            y = note(g, y, "gui.nerocolonies.orders.off", WARN);
        } else if (ClientOrderView.makes().isEmpty()) {
            y = note(g, y, "gui.nerocolonies.orders.no_makes", WARN);
        }
        if (view.orders().isEmpty()) {
            return note(g, y, "gui.nerocolonies.orders.none", SUBTLE);
        }
        for (int i = 0; i < view.orders().size(); i++) {
            y = drawOrder(g, y, view, view.orders().get(i), i);
        }
        return y;
    }

    private int drawOrder(GuiGraphicsExtractor g, int start, OrderView view, OrderView.Row order, int index) {
        int y = start;
        boolean manage = view.manage();
        cardTop(g, y, stateColor(order.state()));
        y += 4;
        strip(g, y, 30);
        icon(g, order.item(), IN_X, y + 3);

        int right = IN_X + IN_W - BUTTON_H;
        boolean asking = this.confirm == order.id();
        int cancelWidth = asking ? buttonWidth(Component.translatable("gui.nerocolonies.trade.sure")) : BUTTON_H;
        right -= cancelWidth - BUTTON_H;
        press(g, right, y, cancelWidth, asking ? Component.translatable("gui.nerocolonies.trade.sure")
                : Component.literal("x"), manage, Component.translatable("gui.nerocolonies.orders.cancel.tip"),
                shift -> cancel(order.id()));
        right -= BUTTON_H + 3;
        press(g, right, y, BUTTON_H, Component.literal("\u25BC"), manage && index < view.orders().size() - 1,
                Component.translatable("gui.nerocolonies.orders.down.tip"),
                shift -> send(OrderIntentPayload.OP_DOWN, order.id(), 0, ""));
        right -= BUTTON_H + 3;
        press(g, right, y, BUTTON_H, Component.literal("\u25B2"), manage && index > 0,
                Component.translatable("gui.nerocolonies.orders.up.tip"),
                shift -> send(OrderIntentPayload.OP_UP, order.id(), 0, ""));
        Component change = Component.translatable("gui.nerocolonies.orders.change");
        right -= buttonWidth(change) + 3;
        press(g, right, y, buttonWidth(change), change, manage,
                Component.translatable("gui.nerocolonies.orders.change.tip"), shift -> {
                    this.item = order.item();
                    this.changing = order.id();
                    turnTo(Page.NUMBER, Integer.toString(order.count()));
                });

        int textX = IN_X + 22;
        cut(g, Component.translatable(order.keep() ? "gui.nerocolonies.orders.row.keep"
                : "gui.nerocolonies.orders.row.once", order.count(), itemName(order.item())), textX, y + 2,
                right - 6 - textX, TITLE);
        int textWidth = IN_W - 22;
        Component amount = Component.translatable("gui.nerocolonies.value.ratio", order.have(), order.count());
        int amountWidth = Math.min(80, this.font.width(amount.getString()));
        labelRight(g, amount, IN_X + IN_W - amountWidth, amountWidth, y + 14,
                order.have() >= order.count() ? GOOD : TITLE);
        cut(g, Component.translatable(OrderView.key(order.state())), textX, y + 14, textWidth - amountWidth - 6,
                stateColor(order.state()));
        hGauge(g, textX, y + 25, textWidth, 4, frac(order.have(), order.count()),
                order.have() >= order.count() ? GOOD : ACCENT);
        y += 30;
        if (!order.lacks().isEmpty()) {
            List<String> lines = wrap(Component.translatable("gui.nerocolonies.orders.lacks", lacks(order.lacks()))
                    .getString(), textWidth, 3);
            strip(g, y, lines.size() * LINE + 2);
            for (String line : lines) {
                label(g, Component.literal(line), textX, y + 2, WARN);
                y += LINE;
            }
            y += 2;
        }
        strip(g, y, 3);
        return y + 6;
    }

    private static String lacks(List<OrderView.Lack> lacks) {
        List<String> parts = new ArrayList<>();
        for (OrderView.Lack lack : lacks) {
            Component name = itemName(lack.item());
            parts.add(Component.translatable("gui.nerocolonies.orders.amount", lack.count(),
                    lack.like() ? Component.translatable("gui.nerocolonies.orders.or_like", name) : name).getString());
        }
        return String.join(", ", parts);
    }

    /** The first click asks, the second within three seconds cancels. */
    private void cancel(long order) {
        if (this.confirm == order) {
            this.confirm = 0L;
            send(OrderIntentPayload.OP_CANCEL, order, 0, "");
        } else {
            this.confirm = order;
            this.confirmTicks = 60;
        }
    }

    // --- pages --------------------------------------------------------------

    private void back(GuiGraphicsExtractor g, int y, Page to) {
        Component text = Component.translatable("gui.nerocolonies.trade.back");
        press(g, IN_X, y, buttonWidth(text), text, true, null, shift -> turnTo(to, ""));
    }

    /** The typed number, kept inside the question's bounds; anything but digits is passed over. */
    private long typed() {
        long max = largest();
        long value = 0L;
        for (int i = 0; i < this.fieldText.length(); i++) {
            int digit = Character.digit(this.fieldText.charAt(i), 10);
            if (digit >= 0) {
                value = Math.min(max, value * 10L + digit);
            }
        }
        return value;
    }

    private void type(long value) {
        long max = largest();
        this.fieldText = Long.toString(Math.max(0L, Math.min(max, value)));
        if (this.field != null) {
            this.field.setValue(this.fieldText);
        }
    }

    private void drawNumber(GuiGraphicsExtractor g, OrderView view) {
        if (this.item == null) {
            return;
        }
        icon(g, this.item, IN_X, CARD_Y + 7);
        cut(g, itemName(this.item), IN_X + 20, CARD_Y + 5, IN_W - 20, ACCENT);
        cut(g, Component.translatable("gui.nerocolonies.orders.number.heading", view.largest()), IN_X + 20,
                CARD_Y + 16, IN_W - 20, TITLE);
        int count = STEPS.length;
        int width = (IN_W - (2 * count - 1) * 3) / (2 * count);
        for (int i = 0; i < 2 * count; i++) {
            int step = i < count ? -STEPS[count - 1 - i] : STEPS[i - count];
            press(g, IN_X + i * (width + 3), GRID_Y, width,
                    Component.literal(step < 0 ? Integer.toString(step) : "+" + step), true, null,
                    shift -> type(typed() + step));
        }
        int y = CARD_BOTTOM - BUTTON_H - 6;
        boolean ready = typed() > 0L && view.manage();
        if (this.changing != 0L) {
            back(g, y, Page.LIST);
            Component save = Component.translatable("gui.nerocolonies.trade.save");
            int saveWidth = buttonWidth(save);
            press(g, IN_X + IN_W - saveWidth, y, saveWidth, save, ready, null, shift -> submit());
            return;
        }
        int next = drawWay(g, GRID_Y + 24, "once", ready, OrderIntentPayload.OP_ONCE);
        drawWay(g, next, "keep", ready, OrderIntentPayload.OP_KEEP);
        back(g, y, Page.PICK);
    }

    /** One of the two kinds of order: its button, and beside it what it does. */
    private int drawWay(GuiGraphicsExtractor g, int y, String way, boolean ready, int op) {
        String key = "gui.nerocolonies.orders." + way;
        press(g, IN_X, y, 84, Component.translatable(key), ready, null, shift -> place(op));
        List<String> lines = wrap(Component.translatable(key + ".tip").getString(), IN_W - 92, 3);
        for (int i = 0; i < lines.size(); i++) {
            label(g, Component.literal(lines.get(i)), IN_X + 92, y + 2 + i * LINE, SUBTLE);
        }
        return y + Math.max(BUTTON_H, lines.size() * LINE) + 8;
    }

    private void place(int op) {
        if (this.item != null) {
            send(op, 0L, (int) typed(), this.item.toString());
            this.scroll = Integer.MAX_VALUE;
            turnTo(Page.LIST, "");
        }
    }

    /** Enter, or the page's own button. */
    private void submit() {
        if (this.field != null) {
            this.fieldText = this.field.getValue();
        }
        if (this.page == Page.NUMBER && typed() > 0L) {
            if (this.changing != 0L) {
                send(OrderIntentPayload.OP_CHANGE, this.changing, (int) typed(), "");
                turnTo(Page.LIST, "");
            } else {
                place(OrderIntentPayload.OP_ONCE);
            }
        } else if (this.page == Page.PICK && !this.found.isEmpty()) {
            pick(this.found.get(0));
        }
    }

    private void pick(Found good) {
        showAmount(good.make.item(), 16);
    }

    /** What this colony can make, as far as its name or id has the text in it. */
    private void search(String text) {
        this.searched = text;
        this.searchedIn = ClientOrderView.makes();
        String wanted = text.trim().toLowerCase(Locale.ROOT);
        List<Found> hits = new ArrayList<>();
        for (OrderView.Make make : this.searchedIn) {
            ItemStack stack = stack(make.item());
            if (!stack.isEmpty() && (wanted.isEmpty() || make.item().toString().contains(wanted)
                    || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(wanted))) {
                hits.add(new Found(make, stack));
            }
        }
        this.found = hits;
    }

    private int gridRows() {
        return (this.found.size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
    }

    private void drawPick(GuiGraphicsExtractor g) {
        cut(g, Component.translatable("gui.nerocolonies.orders.pick.heading"), IN_X, CARD_Y + 6, IN_W, TITLE);
        cut(g, Component.translatable("gui.nerocolonies.orders.pick.found", this.found.size(),
                ClientOrderView.makes().size()), IN_X, CARD_Y + 17, IN_W, SUBTLE);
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
                this.tip = Component.translatable("gui.nerocolonies.orders.pick.tip", good.stack.getHoverName(),
                        good.make.stock(), Component.translatable(ProfessionDefinition.nameKey(good.make.trade())));
            }
            g.item(good.stack, this.leftPos + x, this.topPos + y);
            this.hots.add(new Hot(x - 1, y - 1, SLOT, SLOT, shift -> pick(good)));
        }
        int bottom = CARD_BOTTOM - BUTTON_H - 4;
        back(g, bottom, Page.LIST);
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
                submit();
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
