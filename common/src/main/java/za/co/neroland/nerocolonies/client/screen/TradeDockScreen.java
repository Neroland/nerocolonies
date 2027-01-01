package za.co.neroland.nerocolonies.client.screen;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongConsumer;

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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.client.ClientTradeView;
import za.co.neroland.nerocolonies.client.TradeText;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.trade.ExpeditionKind;
import za.co.neroland.nerocolonies.colony.trade.ExpeditionRules;
import za.co.neroland.nerocolonies.colony.trade.TradeLane;
import za.co.neroland.nerocolonies.colony.trade.TradeRules;
import za.co.neroland.nerocolonies.colony.trade.TradeView;
import za.co.neroland.nerocolonies.menu.TradeDockMenu;
import za.co.neroland.nerocolonies.network.TradeIntentPayload;
import za.co.neroland.nerocolonies.network.TradeViewPayload;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * The Trade Dock's screen (since 1.10.0): lanes and their goods, the colonies this one is linked with,
 * and expeditions. It draws the server's last {@link TradeViewPayload} and sends what is clicked back
 * as a {@link TradeIntentPayload}; it decides nothing.
 *
 * <p>Each tab is a list that scrolls. Rows are laid out from top to bottom every frame, and a control
 * registers its click area as it is drawn, so what can be clicked is always what can be seen. Asking
 * for a name, an item or an amount takes over the whole card as a page of its own.
 */
public class TradeDockScreen extends NeroColoniesScreen<TradeDockMenu> {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 224;
    private static final int ACCENT = 0xFFE0A04A;
    private static final int CARD = 0xFF182230;
    private static final int TIP_FILL = 0xFF0E151F;

    private static final int TAB_LANES = 0;
    private static final int TAB_COLONIES = 1;
    private static final int TAB_EXPEDITIONS = 2;
    private static final String[] TAB_KEYS = {
            "gui.nerocolonies.trade.tab.lanes",
            "gui.nerocolonies.trade.tab.colonies",
            "gui.nerocolonies.trade.tab.expeditions"
    };

    private static final int TAB_Y = 21;
    private static final int TAB_H = 14;
    private static final int CARD_X = 6;
    private static final int CARD_Y = TAB_Y + TAB_H;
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
    private static final int MAX_FOUND = 500;

    /** What fills the card: a tab, or one of the pages that ask for something. */
    private enum Page {
        LIST, PICK, NUMBER, ASK
    }

    /** A click area drawn this frame. */
    private record Hot(int x, int y, int width, int height, Press press) {
    }

    @FunctionalInterface
    private interface Press {
        void run(boolean shift);
    }

    /** The question a number page asks. */
    private record Question(Component heading, Component hint, @Nullable Identifier item, long max, int[] steps,
            LongConsumer answer) {
    }

    private static final int[] ITEM_STEPS = {1, 16, 64};
    private static final int[] CREDIT_STEPS = {1, 10, 100};

    /** The tab a fresh screen opens on; the last one looked at. */
    private static int lastTab;

    private final Inventory carried;
    private final List<Hot> hots = new ArrayList<>();

    private int tab = lastTab;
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
    private Question question;
    private long pickLane;
    private String pickName = "";
    @Nullable
    private String searched;
    private List<ItemStack> found = List.of();
    private int gridRow;
    private int party = ExpeditionRules.MIN_PARTY;

    /** A button that ends something asks once more: which one, and for how many more ticks. */
    private String confirm = "";
    private int confirmTicks;

    public TradeDockScreen(TradeDockMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, ACCENT, WIDTH, HEIGHT);
        this.carried = playerInventory;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    /** Shows one of the tabs: 0 lanes, 1 colonies, 2 expeditions. Used by the gallery's pictures too. */
    public void showTab(int index) {
        this.tab = Math.max(0, Math.min(TAB_KEYS.length - 1, index));
        lastTab = this.tab;
        this.scroll = 0;
        turnTo(Page.LIST, "");
    }

    @Nullable
    private TradeViewPayload payload() {
        return ClientTradeView.get(this.menu.containerId);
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
            this.field.setHint(Component.translatable(switch (this.page) {
                case PICK -> "gui.nerocolonies.trade.pick.hint";
                case ASK -> "gui.nerocolonies.trade.ask.hint";
                default -> "gui.nerocolonies.trade.number.hint";
            }));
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
            this.field.setMaxLength(next == Page.ASK ? Colony.MAX_NAME_LENGTH : 64);
            this.field.setValue(text);
        }
        updateField();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.confirmTicks > 0 && --this.confirmTicks == 0) {
            this.confirm = "";
        }
        if (this.field != null) {
            this.fieldText = this.field.getValue();
        }
        TradeViewPayload payload = payload();
        if (this.page != Page.LIST && (payload == null || !payload.view().manage())) {
            turnTo(Page.LIST, "");
        }
        if (this.page == Page.PICK && !this.fieldText.equals(this.searched)) {
            search(this.fieldText);
        }
    }

    // --- sending ------------------------------------------------------------

    private void send(int op, UUID other, long lane, long number, String text) {
        Services.NETWORK.sendToServer(new TradeIntentPayload(this.menu.containerId, op, other, lane, number, text));
    }

    private void sendLane(int op, long lane, long number, String text) {
        send(op, TradeIntentPayload.NOBODY, lane, number, text);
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
        // The title is drawn with the rest of the band; there is no inventory to name.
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
        TradeViewPayload payload = payload();
        drawBand(g, payload);
        drawTabs(g, payload);
        if (payload == null) {
            clampedCentered(g, Component.translatable("gui.nerocolonies.trade.loading"), CARD_X,
                    CARD_RIGHT - CARD_X, (CARD_Y + CARD_BOTTOM) / 2 - 4, SUBTLE);
            return;
        }
        switch (this.page) {
            case PICK -> drawPick(g);
            case NUMBER -> drawNumber(g);
            case ASK -> drawAsk(g);
            default -> drawList(g, payload);
        }
        drawFooter(g, payload);
        drawTip(g);
    }

    private void drawBand(GuiGraphicsExtractor g, @Nullable TradeViewPayload payload) {
        int right = WIDTH - 8;
        if (payload != null && payload.view().dockLevel() > 0) {
            Component level = Component.translatable("gui.nerocolonies.trade.level", payload.view().dockLevel());
            int width = this.font.width(level.getString());
            right -= width;
            label(g, level, right, this.titleLabelY, ACCENT);
            right -= 8;
        }
        Component name = payload == null ? this.title
                : Component.translatable("gui.nerocolonies.trade.title_of", payload.view().name());
        clampedLabel(g, name, this.titleLabelX, this.titleLabelY, right - this.titleLabelX, TITLE);
    }

    private void drawTabs(GuiGraphicsExtractor g, @Nullable TradeViewPayload payload) {
        int width = (CARD_RIGHT - CARD_X - 2 * 2) / TAB_KEYS.length;
        for (int i = 0; i < TAB_KEYS.length; i++) {
            int index = i;
            int x = CARD_X + i * (width + 2);
            boolean selected = i == this.tab;
            boolean hovered = within(this.hoverX, this.hoverY, x, TAB_Y, width, TAB_H - 1);
            fill(g, x - 1, TAB_Y - 1, x + width + 1, CARD_Y - 1, INK);
            fill(g, x, TAB_Y, x + width, CARD_Y - 1, selected ? CARD : hovered ? DIVIDER : TROUGH);
            fill(g, x, TAB_Y, x + width, TAB_Y + (selected ? 2 : 1), selected ? ACCENT : PANEL_EDGE);
            clampedCentered(g, Component.translatable(TAB_KEYS[i]), x + 8, width - 16, TAB_Y + 4,
                    selected || hovered ? TITLE : SUBTLE);
            int pip = payload == null ? 0 : pip(i, payload.view());
            if (pip != 0) {
                fill(g, x + width - 7, TAB_Y + 5, x + width - 3, TAB_Y + 9, pip);
            }
            this.hots.add(new Hot(x, TAB_Y, width, TAB_H - 1, shift -> showTab(index)));
        }
    }

    /** The colour of a tab's attention mark, or 0: a request to answer, or a lane that is stuck. */
    private static int pip(int index, TradeView view) {
        if (index == TAB_COLONIES && view.sisters().stream().anyMatch(s -> s.tie() == TradeView.Tie.ASKS)) {
            return GOOD;
        }
        if (index == TAB_LANES && view.lanes().stream().anyMatch(lane -> statusColor(lane.status()) == BAD)) {
            return BAD;
        }
        return 0;
    }

    /** The line under the card: what the last click did, or why nothing can be clicked. */
    private void drawFooter(GuiGraphicsExtractor g, TradeViewPayload payload) {
        String key = ClientTradeView.message();
        int color = ClientTradeView.messageGood() ? GOOD : BAD;
        if (key.isEmpty() && !payload.view().manage()) {
            key = payload.exhibit() ? "gui.nerocolonies.trade.exhibit" : "gui.nerocolonies.trade.look_only";
            color = SUBTLE;
        }
        if (!key.isEmpty()) {
            cut(g, Component.translatable(key), CARD_X + 2, HEIGHT - 12, CARD_RIGHT - CARD_X - 4, color);
        }
    }

    // --- the scrolling list -------------------------------------------------

    private void drawList(GuiGraphicsExtractor g, TradeViewPayload payload) {
        this.clipTop = VIEW_TOP;
        this.clipBottom = VIEW_BOTTOM;
        this.scroll = Math.max(0, Math.min(this.scroll, this.contentHeight - (VIEW_BOTTOM - VIEW_TOP)));
        int top = VIEW_TOP - this.scroll;
        g.enableScissor(this.leftPos + CARD_X, this.topPos + VIEW_TOP, this.leftPos + CARD_RIGHT,
                this.topPos + VIEW_BOTTOM);
        int end = switch (this.tab) {
            case TAB_COLONIES -> drawColonies(g, top, payload.view());
            case TAB_EXPEDITIONS -> drawExpeditions(g, top, payload);
            default -> drawLanes(g, top, payload.view());
        };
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

    private int heading(GuiGraphicsExtractor g, int y, Component text) {
        String shown = clamp(text.getString(), LIST_W - 20);
        label(g, Component.literal(shown), LIST_X + 1, y + 3, ACCENT);
        fill(g, LIST_X + this.font.width(shown) + 5, y + 7, LIST_X + LIST_W, y + 8, DIVIDER);
        return y + 14;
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

    /** One button of a {@link #flow}. */
    private record Choice(Component text, boolean enabled, @Nullable Component help, Press press) {
    }

    /** Buttons side by side, on as many lines as they need. */
    private int flow(GuiGraphicsExtractor g, int y, List<Choice> choices) {
        if (choices.isEmpty()) {
            return y;
        }
        int x = IN_X;
        strip(g, y, BUTTON_H + 5);
        for (Choice choice : choices) {
            int width = Math.min(IN_W, buttonWidth(choice.text));
            if (x > IN_X && x + width > IN_X + IN_W) {
                x = IN_X;
                y += BUTTON_H + 3;
                strip(g, y, BUTTON_H + 5);
            }
            press(g, x, y + 2, width, choice.text, choice.enabled, choice.help, choice.press);
            x += width + 4;
        }
        return y + BUTTON_H + 5;
    }

    /** A button that ends something: the first click asks, the second within three seconds does it. */
    private Choice ending(String id, String key, boolean enabled, @Nullable Component help, Runnable end) {
        boolean asking = this.confirm.equals(id);
        return new Choice(Component.translatable(asking ? "gui.nerocolonies.trade.sure" : key), enabled, help,
                shift -> {
                    if (this.confirm.equals(id)) {
                        this.confirm = "";
                        end.run();
                    } else {
                        this.confirm = id;
                        this.confirmTicks = 60;
                    }
                });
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

    // --- lanes --------------------------------------------------------------

    private static int statusColor(TradeLane.Status status) {
        return switch (status) {
            case LOADING, UNDER_WAY -> GOOD;
            case IDLE -> SUBTLE;
            case NO_DOCK, NO_ROUTE -> BAD;
            default -> WARN;
        };
    }

    private int drawLanes(GuiGraphicsExtractor g, int start, TradeView view) {
        int y = start;
        if (view.dockLevel() <= 0) {
            y = note(g, y, "gui.nerocolonies.trade.no_dock", WARN);
        } else {
            strip(g, y, 26);
            cut(g, Component.translatable("gui.nerocolonies.trade.summary", view.lanes().size(), view.laneLimit(),
                    view.loadStacks()), IN_X, y + 4, IN_W, SUBTLE);
            cut(g, Component.translatable("gui.nerocolonies.trade.totals", view.sent(), view.received()), IN_X,
                    y + 14, IN_W, SUBTLE);
            y += 26;
            if (view.onDock() > 0) {
                strip(g, y, 12);
                cut(g, view.owed() > 0L
                        ? Component.translatable("gui.nerocolonies.trade.on_dock_owed", view.onDock(), view.owed())
                        : Component.translatable("gui.nerocolonies.trade.on_dock", view.onDock()), IN_X, y, IN_W,
                        WARN);
                y += 12;
            }
            y += 3;
        }

        y = heading(g, y, Component.translatable("gui.nerocolonies.trade.outgoing"));
        if (view.lanes().isEmpty()) {
            y = note(g, y, "gui.nerocolonies.trade.no_lanes", SUBTLE);
        }
        for (TradeView.Lane lane : view.lanes()) {
            y = drawLane(g, y, view, lane, false);
        }
        if (!view.moving().isEmpty()) {
            y = heading(g, y, Component.translatable("gui.nerocolonies.trade.moving"));
            for (TradeView.Moving load : view.moving()) {
                y = drawLoad(g, y, load);
            }
        }
        if (!view.incoming().isEmpty()) {
            y = heading(g, y, Component.translatable("gui.nerocolonies.trade.incoming"));
            for (TradeView.Lane lane : view.incoming()) {
                y = drawLane(g, y, view, lane, true);
            }
        }
        return y;
    }

    private int drawLane(GuiGraphicsExtractor g, int start, TradeView view, TradeView.Lane lane,
            boolean incoming) {
        int y = start;
        boolean manage = view.manage();
        cardTop(g, y, statusColor(lane.status()));
        y += 4;
        strip(g, y, 22);
        int nameWidth = IN_W;
        if (!lane.carrier().isEmpty()) {
            Component carrier = Component.translatable("gui.nerocolonies.trade.by",
                    Component.translatable(lane.carrier()));
            int width = Math.min(IN_W / 2, this.font.width(carrier.getString()));
            cut(g, carrier, IN_X + IN_W - width, y, width, SUBTLE);
            nameWidth -= width + 6;
        }
        cut(g, Component.translatable(incoming ? "gui.nerocolonies.trade.from" : "gui.nerocolonies.trade.to",
                lane.name()), IN_X, y, nameWidth, TITLE);
        cut(g, Component.translatable(lane.status().key()), IN_X, y + LINE, IN_W, statusColor(lane.status()));
        y += 22;

        for (TradeView.Order order : lane.orders()) {
            y = drawOrder(g, y, lane, order, manage && !incoming, incoming);
        }
        if (lane.orders().isEmpty()) {
            strip(g, y, 12);
            cut(g, Component.translatable("gui.nerocolonies.trade.no_orders"), IN_X, y + 1, IN_W, MUTED);
            y += 12;
        }

        List<Choice> choices = new ArrayList<>();
        if (incoming) {
            if (view.money()) {
                strip(g, y, 12);
                cut(g, Component.translatable("gui.nerocolonies.trade.they_ask", lane.ask()), IN_X, y + 2, IN_W,
                        lane.ask() > lane.bid() ? WARN : SUBTLE);
                y += 12;
                choices.add(new Choice(Component.translatable("gui.nerocolonies.trade.we_pay", lane.bid()), manage,
                        Component.translatable("gui.nerocolonies.trade.we_pay.tip"),
                        shift -> ask(new Question(
                                Component.translatable("gui.nerocolonies.trade.we_pay.ask", lane.name()),
                                Component.translatable("gui.nerocolonies.trade.we_pay.tip"), null,
                                TradeRules.MAX_PRICE, CREDIT_STEPS,
                                number -> sendLane(TradeIntentPayload.OP_PAY, lane.id(), number, "")),
                                lane.bid())));
            }
        } else {
            if (lane.orders().size() < TradeRules.MAX_ORDERS) {
                choices.add(new Choice(Component.translatable("gui.nerocolonies.trade.add"), manage,
                        Component.translatable("gui.nerocolonies.trade.add.tip"), shift -> {
                            this.pickLane = lane.id();
                            this.pickName = lane.name();
                            turnTo(Page.PICK, "");
                        }));
            }
            choices.add(new Choice(Component.translatable("gui.nerocolonies.trade.reserve", lane.reserve()), manage,
                    Component.translatable("gui.nerocolonies.trade.reserve.tip"),
                    shift -> ask(new Question(Component.translatable("gui.nerocolonies.trade.reserve.ask"),
                            Component.translatable("gui.nerocolonies.trade.reserve.tip"), null,
                            TradeRules.MAX_KEEP, ITEM_STEPS,
                            number -> sendLane(TradeIntentPayload.OP_RESERVE, lane.id(), number, "")),
                            lane.reserve())));
            if (view.money()) {
                choices.add(new Choice(Component.translatable("gui.nerocolonies.trade.price", lane.ask()), manage,
                        Component.translatable("gui.nerocolonies.trade.price.tip"),
                        shift -> ask(new Question(
                                Component.translatable("gui.nerocolonies.trade.price.ask", lane.name()),
                                Component.translatable("gui.nerocolonies.trade.price.tip"), null,
                                TradeRules.MAX_PRICE, CREDIT_STEPS,
                                number -> sendLane(TradeIntentPayload.OP_PRICE, lane.id(), number, "")),
                                lane.ask())));
            }
            choices.add(new Choice(Component.translatable(lane.paused() ? "gui.nerocolonies.trade.resume"
                    : "gui.nerocolonies.trade.pause"), manage, null,
                    shift -> sendLane(TradeIntentPayload.OP_PAUSE, lane.id(), lane.paused() ? 0L : 1L, "")));
            choices.add(ending("lane" + lane.id(), "gui.nerocolonies.trade.close", manage,
                    Component.translatable("gui.nerocolonies.trade.close.tip"),
                    () -> sendLane(TradeIntentPayload.OP_LANE_CLOSE, lane.id(), 0L, "")));
        }
        y = flow(g, y, choices);
        strip(g, y, 2);
        return y + 5;
    }

    private int drawOrder(GuiGraphicsExtractor g, int y, TradeView.Lane lane, TradeView.Order order,
            boolean manage, boolean incoming) {
        strip(g, y, 21);
        icon(g, order.item(), IN_X, y + 1);
        int right = IN_X + IN_W;
        if (!incoming) {
            String item = order.item().toString();
            right -= BUTTON_H;
            press(g, right, y + 3, BUTTON_H, Component.literal("x"), manage,
                    Component.translatable("gui.nerocolonies.trade.order.remove"),
                    shift -> sendLane(TradeIntentPayload.OP_ORDER, lane.id(), 0L, item));
            right -= BUTTON_H + 3;
            press(g, right, y + 3, BUTTON_H, Component.literal("+"), manage && order.keep() < TradeRules.MAX_KEEP,
                    Component.translatable("gui.nerocolonies.trade.order.more"),
                    shift -> sendLane(TradeIntentPayload.OP_ORDER, lane.id(),
                            Math.min(TradeRules.MAX_KEEP, order.keep() + (shift ? 64 : 16)), item));
            right -= BUTTON_H + 3;
            press(g, right, y + 3, BUTTON_H, Component.literal("-"), manage && order.keep() > 1,
                    Component.translatable("gui.nerocolonies.trade.order.fewer"),
                    shift -> sendLane(TradeIntentPayload.OP_ORDER, lane.id(),
                            Math.max(1, order.keep() - (shift ? 64 : 16)), item));
            right -= 5;
        }
        // The amounts keep their width and the name gives way.
        String amount = Component.translatable("gui.nerocolonies.value.ratio", order.there(), order.keep())
                .getString();
        String loaded = order.loaded() <= 0 ? ""
                : Component.translatable("gui.nerocolonies.trade.loaded", order.loaded()).getString();
        int amountWidth = Math.min(100, Math.max(this.font.width(amount), this.font.width(loaded)));
        int amountX = right - amountWidth;
        labelRight(g, Component.literal(amount), amountX, amountWidth, y + (loaded.isEmpty() ? 6 : 1),
                order.there() >= order.keep() ? GOOD : TITLE);
        if (!loaded.isEmpty()) {
            labelRight(g, Component.literal(loaded), amountX, amountWidth, y + 11, SUBTLE);
        }
        int nameX = IN_X + 20;
        int nameWidth = amountX - 6 - nameX;
        cut(g, itemName(order.item()), nameX, y + 1, nameWidth, TITLE);
        hGauge(g, nameX, y + 13, nameWidth, 4, frac(order.there(), order.keep()),
                order.there() >= order.keep() ? GOOD : ACCENT);
        hint(amountX, y, amountWidth, 20, Component.translatable("gui.nerocolonies.trade.order.tip", order.there(),
                order.keep(), order.loaded()));
        if (manage) {
            int top = Math.max(y, this.clipTop);
            int bottom = Math.min(y + 20, this.clipBottom);
            if (bottom > top) {
                this.hots.add(new Hot(amountX, top, amountWidth, bottom - top,
                        shift -> askAmount(lane.id(), lane.name(), order.item(), order.keep())));
            }
        }
        return y + 21;
    }

    private int drawLoad(GuiGraphicsExtractor g, int y, TradeView.Moving load) {
        cardTop(g, y, PANEL_EDGE);
        strip(g, y + 4, 24);
        String name = load.name().isEmpty() ? Component.translatable("gui.nerocolonies.trade.gone").getString()
                : load.name();
        long left = load.left() < 0L ? -1L : Math.max(0L, load.left() - ClientTradeView.age());
        boolean timed = load.total() > 0L;
        Component when = timed && left > 0L ? TradeText.time(left)
                : Component.translatable(left >= 0L ? "gui.nerocolonies.trade.arriving"
                        : "gui.nerocolonies.trade.no_time");
        int whenWidth = Math.min(IN_W / 2, this.font.width(when.getString()));
        labelRight(g, when, IN_X + IN_W - whenWidth, whenWidth, y + 4, timed ? TITLE : SUBTLE);
        cut(g, Component.translatable(load.incoming() ? "gui.nerocolonies.trade.from" : "gui.nerocolonies.trade.to",
                name), IN_X, y + 4, IN_W - whenWidth - 6, load.incoming() ? GOOD : TITLE);
        Component what = Component.translatable("gui.nerocolonies.trade.items", load.items());
        if (!load.carrier().isEmpty()) {
            what = Component.translatable("gui.nerocolonies.trade.items_by", load.items(),
                    Component.translatable(load.carrier()));
        }
        int barWidth = timed ? 90 : 0;
        cut(g, what, IN_X, y + 15, IN_W - barWidth - 6, SUBTLE);
        if (timed) {
            hGauge(g, IN_X + IN_W - barWidth, y + 16, barWidth, BAR_H,
                    1.0F - Math.min(1.0F, left / (float) load.total()), ACCENT);
        }
        return y + 31;
    }

    // --- colonies -----------------------------------------------------------

    private int drawColonies(GuiGraphicsExtractor g, int start, TradeView view) {
        int y = note(g, start, "gui.nerocolonies.trade.colonies.about", SUBTLE);
        y = flow(g, y - 3, List.of(new Choice(Component.translatable("gui.nerocolonies.trade.ask.button"),
                view.manage(), Component.translatable("gui.nerocolonies.trade.ask.tip"),
                shift -> turnTo(Page.ASK, "")))) + 3;
        if (view.sisters().isEmpty()) {
            return note(g, y, "gui.nerocolonies.trade.colonies.none", MUTED);
        }
        TradeView.Tie last = null;
        for (TradeView.Sister sister : view.sisters()) {
            if (sister.tie() != last) {
                last = sister.tie();
                y = heading(g, y, Component.translatable(last.key()));
            }
            y = drawSister(g, y, view, sister);
        }
        return y;
    }

    private int drawSister(GuiGraphicsExtractor g, int start, TradeView view, TradeView.Sister sister) {
        int y = start;
        boolean manage = view.manage();
        cardTop(g, y, sister.tie() == TradeView.Tie.ASKS ? GOOD : PANEL_EDGE);
        y += 4;
        strip(g, y, 12);
        Component dock = Component.translatable(sister.dock() ? "gui.nerocolonies.trade.has_dock"
                : "gui.nerocolonies.trade.has_no_dock");
        int dockWidth = Math.min(IN_W / 2, this.font.width(dock.getString()));
        labelRight(g, dock, IN_X + IN_W - dockWidth, dockWidth, y, sister.dock() ? SUBTLE : WARN);
        cut(g, Component.literal(sister.name()), IN_X, y, IN_W - dockWidth - 6, TITLE);
        y += 12;
        List<Choice> choices = new ArrayList<>();
        UUID id = sister.id();
        switch (sister.tie()) {
            case LINKED -> {
                boolean open = view.lanes().stream().anyMatch(lane -> lane.other().equals(id));
                choices.add(new Choice(Component.translatable(open ? "gui.nerocolonies.trade.lane_is_open"
                        : "gui.nerocolonies.trade.open_lane"), manage && !open,
                        Component.translatable("gui.nerocolonies.trade.open_lane.tip"),
                        shift -> send(TradeIntentPayload.OP_LANE_OPEN, id, 0L, 0L, "")));
                choices.add(ending("link" + id, "gui.nerocolonies.trade.unlink", manage,
                        Component.translatable("gui.nerocolonies.trade.unlink.tip"),
                        () -> send(TradeIntentPayload.OP_UNLINK, id, 0L, 0L, "")));
            }
            case ASKS -> {
                choices.add(new Choice(Component.translatable("gui.nerocolonies.trade.accept"), manage, null,
                        shift -> send(TradeIntentPayload.OP_LINK, id, 0L, 0L, "")));
                choices.add(new Choice(Component.translatable("gui.nerocolonies.trade.decline"), manage, null,
                        shift -> send(TradeIntentPayload.OP_UNLINK, id, 0L, 0L, "")));
            }
            case ASKED -> choices.add(new Choice(Component.translatable("gui.nerocolonies.trade.take_back"), manage,
                    null, shift -> send(TradeIntentPayload.OP_UNLINK, id, 0L, 0L, "")));
            case OWN -> choices.add(new Choice(Component.translatable("gui.nerocolonies.trade.link"), manage,
                    Component.translatable("gui.nerocolonies.trade.link.tip"),
                    shift -> send(TradeIntentPayload.OP_LINK, id, 0L, 0L, "")));
        }
        y = flow(g, y, choices);
        return y + 3;
    }

    // --- expeditions --------------------------------------------------------

    private static ItemStack toolIcon(ExpeditionKind kind) {
        Item item = switch (kind) {
            case FORAGE -> Items.IRON_AXE;
            case PROSPECT -> Items.IRON_PICKAXE;
            case SURVEY -> Items.COMPASS;
            case RELICS -> Items.LANTERN;
        };
        return new ItemStack(item);
    }

    private int drawExpeditions(GuiGraphicsExtractor g, int start, TradeViewPayload payload) {
        TradeView view = payload.view();
        TradeView.Away away = view.away();
        int y = start;
        if (!away.enabled()) {
            y = note(g, y, "gui.nerocolonies.expedition.off", WARN);
        } else if (view.dockLevel() <= 0) {
            y = note(g, y, "gui.nerocolonies.trade.no_dock", WARN);
        }
        boolean out = away.kind() != null;
        int largest = Math.max(0, away.largest());
        int size = Math.max(ExpeditionRules.MIN_PARTY, Math.min(largest, this.party));
        if (out) {
            long left = Math.max(0L, away.left() - ClientTradeView.age());
            cardTop(g, y, GOOD);
            strip(g, y + 4, 36);
            Component when = left > 0L ? TradeText.time(left)
                    : Component.translatable("gui.nerocolonies.expedition.soon");
            int whenWidth = Math.min(IN_W / 2, this.font.width(when.getString()));
            labelRight(g, when, IN_X + IN_W - whenWidth, whenWidth, y + 5, TITLE);
            cut(g, Component.translatable(away.kind().key()), IN_X, y + 5, IN_W - whenWidth - 6, GOOD);
            cut(g, Component.translatable("gui.nerocolonies.expedition.away", away.party()), IN_X, y + 16, IN_W,
                    SUBTLE);
            hGauge(g, IN_X + 1, y + 29, IN_W - 2, BAR_H,
                    1.0F - Math.min(1.0F, left / (float) Math.max(1L, away.total())), GOOD);
            y += 43;
        } else if (away.enabled() && view.dockLevel() > 0) {
            strip(g, y, 32);
            cut(g, largest >= ExpeditionRules.MIN_PARTY
                    ? Component.translatable("gui.nerocolonies.expedition.party", size, largest)
                    : Component.translatable("gui.nerocolonies.expedition.too_few"), IN_X, y + 4,
                    IN_W - 34, largest >= ExpeditionRules.MIN_PARTY ? TITLE : WARN);
            press(g, IN_X + IN_W - 27, y + 2, BUTTON_H, Component.literal("-"),
                    view.manage() && size > ExpeditionRules.MIN_PARTY, null, shift -> this.party = size - 1);
            press(g, IN_X + IN_W - BUTTON_H, y + 2, BUTTON_H, Component.literal("+"),
                    view.manage() && size < largest, null, shift -> this.party = size + 1);
            cut(g, Component.translatable("gui.nerocolonies.expedition.stores", away.food(), away.trips()), IN_X,
                    y + 18, IN_W, SUBTLE);
            y += 35;
        }
        for (ExpeditionKind kind : ExpeditionKind.dockKinds()) {
            y = drawKind(g, y, payload, kind, size, out);
        }
        return y;
    }

    private int drawKind(GuiGraphicsExtractor g, int start, TradeViewPayload payload, ExpeditionKind kind, int size,
            boolean out) {
        TradeView view = payload.view();
        TradeView.Away away = view.away();
        int index = kind.ordinal();
        boolean tool = index < away.tools().size() && away.tools().get(index);
        int food = kind.foodPerNeran() * size;
        long length = index < payload.lengths().size() ? payload.lengths().get(index) : kind.ticks();
        int y = start;
        cardTop(g, y, ACCENT);
        y += 4;
        int textX = IN_X + 20;
        int textWidth = IN_W - 20;
        List<String> about = wrap(Component.translatable(kind.key() + ".desc").getString(), textWidth, 3);
        strip(g, y, 12 + about.size() * LINE);
        g.item(toolIcon(kind), this.leftPos + IN_X, this.topPos + y);
        Component time = TradeText.time(length);
        int timeWidth = Math.min(textWidth / 2, this.font.width(time.getString()));
        labelRight(g, time, IN_X + IN_W - timeWidth, timeWidth, y, SUBTLE);
        cut(g, Component.translatable(kind.key()), textX, y, textWidth - timeWidth - 6, TITLE);
        y += 11;
        for (String line : about) {
            label(g, Component.literal(line), textX, y, SUBTLE);
            y += LINE;
        }
        strip(g, y, 2 * LINE + 2);
        cut(g, Component.translatable("gui.nerocolonies.expedition.food", kind.foodPerNeran(), food), textX, y,
                textWidth, away.food() >= food ? GOOD : WARN);
        cut(g, Component.translatable(tool ? "gui.nerocolonies.expedition.tool_ready"
                : "gui.nerocolonies.expedition.tool_missing", Component.translatable(kind.key() + ".tool")), textX,
                y + LINE, textWidth, tool ? GOOD : WARN);
        y += 2 * LINE + 1;
        boolean ready = view.manage() && away.enabled() && !out && tool && away.food() >= food
                && away.largest() >= ExpeditionRules.MIN_PARTY;
        y = flow(g, y, List.of(new Choice(Component.translatable("gui.nerocolonies.expedition.send", size), ready,
                null, shift -> sendLane(TradeIntentPayload.OP_EXPEDITION, 0L, size, kind.id()))));
        return y + 3;
    }

    // --- pages --------------------------------------------------------------

    private void back(GuiGraphicsExtractor g, int y) {
        Component text = Component.translatable("gui.nerocolonies.trade.back");
        press(g, IN_X, y, buttonWidth(text), text, true, null, shift -> turnTo(Page.LIST, ""));
    }

    private void drawAsk(GuiGraphicsExtractor g) {
        cut(g, Component.translatable("gui.nerocolonies.trade.ask.heading"), IN_X, CARD_Y + 10, IN_W, TITLE);
        wrappedLabel(g, Component.translatable("gui.nerocolonies.trade.ask.tip"), IN_X, GRID_Y + 2, IN_W, 5,
                SUBTLE);
        Component text = Component.translatable("gui.nerocolonies.trade.ask.send");
        int width = buttonWidth(text);
        int y = CARD_BOTTOM - BUTTON_H - 6;
        press(g, IN_X + IN_W - width, y, width, text, !this.fieldText.isBlank(), null, shift -> submit());
        back(g, y);
    }

    private void ask(Question next, long value) {
        this.question = next;
        turnTo(Page.NUMBER, Long.toString(value));
    }

    private void askAmount(long lane, String name, Identifier item, long value) {
        ask(new Question(Component.translatable("gui.nerocolonies.trade.amount.ask", name),
                Component.translatable("gui.nerocolonies.trade.amount.tip"), item, TradeRules.MAX_KEEP, ITEM_STEPS,
                number -> sendLane(TradeIntentPayload.OP_ORDER, lane, number, item.toString())), value);
    }

    /** The typed number, kept inside the question's bounds; anything but digits is passed over. */
    private long typed() {
        long max = this.question == null ? 0L : this.question.max;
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
        long max = this.question == null ? 0L : this.question.max;
        this.fieldText = Long.toString(Math.max(0L, Math.min(max, value)));
        if (this.field != null) {
            this.field.setValue(this.fieldText);
        }
    }

    private void drawNumber(GuiGraphicsExtractor g) {
        Question asked = this.question;
        if (asked == null) {
            return;
        }
        int x = IN_X;
        if (asked.item != null) {
            icon(g, asked.item, IN_X, CARD_Y + 7);
            x += 20;
            cut(g, itemName(asked.item), x, CARD_Y + 5, IN_W - 20, ACCENT);
            cut(g, asked.heading, x, CARD_Y + 16, IN_W - 20, TITLE);
        } else {
            cut(g, asked.heading, x, CARD_Y + 10, IN_W, TITLE);
        }
        int count = asked.steps.length;
        int width = (IN_W - (2 * count - 1) * 3) / (2 * count);
        for (int i = 0; i < 2 * count; i++) {
            int step = i < count ? -asked.steps[count - 1 - i] : asked.steps[i - count];
            press(g, IN_X + i * (width + 3), GRID_Y, width,
                    Component.literal(step < 0 ? Integer.toString(step) : "+" + step), true, null,
                    shift -> type(typed() + step));
        }
        wrappedLabel(g, asked.hint, IN_X, GRID_Y + 20, IN_W, 5, SUBTLE);
        Component text = Component.translatable("gui.nerocolonies.trade.save");
        int save = buttonWidth(text);
        int y = CARD_BOTTOM - BUTTON_H - 6;
        press(g, IN_X + IN_W - save, y, save, text, true, null, shift -> submit());
        back(g, y);
    }

    /** Enter, or the page's own button. */
    private void submit() {
        if (this.field != null) {
            this.fieldText = this.field.getValue();
        }
        if (this.page == Page.ASK && !this.fieldText.isBlank()) {
            send(TradeIntentPayload.OP_LINK_NAME, TradeIntentPayload.NOBODY, 0L, 0L, this.fieldText.trim());
            turnTo(Page.LIST, "");
        } else if (this.page == Page.NUMBER && this.question != null) {
            this.question.answer.accept(typed());
            turnTo(Page.LIST, "");
        } else if (this.page == Page.PICK && !this.found.isEmpty()) {
            pick(this.found.get(0));
        }
    }

    private void pick(ItemStack stack) {
        askAmount(this.pickLane, this.pickName, BuiltInRegistries.ITEM.getKey(stack.getItem()), 64L);
    }

    /** Nothing typed: what the player carries. Otherwise every item whose name or id has the text in it. */
    private void search(String text) {
        this.searched = text;
        this.gridRow = 0;
        String wanted = text.trim().toLowerCase(Locale.ROOT);
        Set<Item> items = new LinkedHashSet<>();
        if (wanted.isEmpty()) {
            for (int slot = 0; slot < this.carried.getContainerSize(); slot++) {
                ItemStack stack = this.carried.getItem(slot);
                if (!stack.isEmpty()) {
                    items.add(stack.getItem());
                }
            }
        } else {
            for (Item item : BuiltInRegistries.ITEM) {
                if (items.size() >= MAX_FOUND) {
                    break;
                }
                if (item != Items.AIR && (BuiltInRegistries.ITEM.getKey(item).toString().contains(wanted)
                        || new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT)
                                .contains(wanted))) {
                    items.add(item);
                }
            }
        }
        List<ItemStack> stacks = new ArrayList<>(items.size());
        for (Item item : items) {
            stacks.add(new ItemStack(item));
        }
        this.found = stacks;
    }

    private int gridRows() {
        return (this.found.size() + GRID_COLUMNS - 1) / GRID_COLUMNS;
    }

    private void drawPick(GuiGraphicsExtractor g) {
        cut(g, Component.translatable("gui.nerocolonies.trade.pick.heading", this.pickName), IN_X, CARD_Y + 6, IN_W,
                TITLE);
        cut(g, Component.translatable(this.fieldText.isBlank() ? "gui.nerocolonies.trade.pick.carried"
                : "gui.nerocolonies.trade.pick.found", this.found.size()), IN_X, CARD_Y + 17, IN_W, SUBTLE);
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
            ItemStack stack = this.found.get(index);
            if (within(this.hoverX, this.hoverY, x - 1, y - 1, SLOT, SLOT)) {
                fill(g, x, y, x + 16, y + 16, SLOT_BEVEL);
                this.tip = stack.getHoverName();
            }
            g.item(stack, this.leftPos + x, this.topPos + y);
            this.hots.add(new Hot(x - 1, y - 1, SLOT, SLOT, shift -> pick(stack)));
        }
        int bottom = CARD_BOTTOM - BUTTON_H - 4;
        back(g, bottom);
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
