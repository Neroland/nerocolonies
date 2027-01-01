package za.co.neroland.nerocolonies.client.screen;

import java.util.ArrayList;
import java.util.List;


import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=1.21.9 {
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.client.ClientInnView;
import za.co.neroland.nerocolonies.colony.visitors.InnView;
import za.co.neroland.nerocolonies.menu.ReceptionDeskMenu;
import za.co.neroland.nerocolonies.network.InnIntentPayload;
import za.co.neroland.nerocolonies.network.InnIntents;
import za.co.neroland.nerocolonies.network.InnViewPayload;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * The Reception Desk's screen (since 2.0.0): the guests of the Inn, and a page with what the colony has to offer them.
 * It draws the server's last {@link InnViewPayload}, sends what is clicked back as an {@link InnIntentPayload} and
 * decides nothing. A control registers its click area as it is drawn.
 */
public class InnScreen extends NeroColoniesScreen<ReceptionDeskMenu> {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 224;
    private static final int ACCENT = 0xFFE0A25A;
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

    private static final int GOLD = 0xFFFFD36B;

    /** What fills the card. */
    private enum Page {
        GUESTS, SIGHTS
    }

    /** A click area drawn this frame. */
    private record Hot(int x, int y, int width, int height, Press press) {
    }

    @FunctionalInterface
    private interface Press {
        void run(boolean shift);
    }

    private final List<Hot> hots = new ArrayList<>();

    private Page page = Page.GUESTS;
    private int scroll;
    private int contentHeight;
    private int clipTop;
    private int clipBottom = HEIGHT;
    @Nullable
    private Component tip;

    public InnScreen(ReceptionDeskMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, ACCENT, WIDTH, HEIGHT);
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    /** Shows what there is to see and do in the colony, or the guests again. */
    public void showSights(boolean sights) {
        this.page = sights ? Page.SIGHTS : Page.GUESTS;
        this.scroll = 0;
    }

    @Nullable
    private InnViewPayload payload() {
        return ClientInnView.get(this.menu.containerId);
    }

    private void send(int action, int guest) {
        Services.NETWORK.sendToServer(new InnIntentPayload(this.menu.containerId, action, guest));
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

    /** The card is painted under the widgets, like a tray. */
    @Override
    protected void paintTrays(GuiGraphicsExtractor g) {
        fill(g, CARD_X - 1, CARD_Y - 1, CARD_RIGHT + 1, CARD_BOTTOM + 1, INK);
        fill(g, CARD_X, CARD_Y, CARD_RIGHT, CARD_BOTTOM, TROUGH);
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
        InnViewPayload payload = payload();
        clampedLabel(g, payload == null ? this.title
                : Component.translatable("gui.nerocolonies.inn.title_of", payload.view().name()), this.titleLabelX,
                this.titleLabelY, WIDTH - 16, TITLE);
        if (payload == null) {
            clampedCentered(g, Component.translatable("gui.nerocolonies.orders.loading"), CARD_X,
                    CARD_RIGHT - CARD_X, (CARD_Y + CARD_BOTTOM) / 2 - 4, SUBTLE);
            return;
        }
        drawBar(g, payload.view());
        drawList(g, payload);
        drawFooter(g, payload);
        drawTip(g);
    }

    private static final Identifier BOOK = Identifier.withDefaultNamespace("writable_book");

    /** The line above the card: the Inn, its fame, its takings and the two pages. */
    private void drawBar(GuiGraphicsExtractor g, InnView view) {
        Component left = view.level() == 0 ? Component.translatable("gui.nerocolonies.inn.none")
                : Component.translatable("gui.nerocolonies.inn.level", view.level(), view.guests().size(), view.room());
        cut(g, left, CARD_X + 2, BAR_Y + 2, 84, view.level() == 0 ? WARN : TITLE);
        Component fame = !view.enabled() ? Component.translatable("gui.nerocolonies.inn.off")
                : Component.translatable("gui.nerocolonies.inn.fame", view.fame());
        cut(g, fame, CARD_X + 90, BAR_Y + 2, 54, view.enabled() ? GOLD : WARN);
        if (view.enabled()) {
            hint(CARD_X + 90, BAR_Y, 54, 12, Component.translatable("gui.nerocolonies.inn.fame.tip"));
        }
        int right = CARD_RIGHT;
        for (Page page : new Page[] {Page.SIGHTS, Page.GUESTS}) {
            Component text = Component.translatable(page == Page.SIGHTS ? "gui.nerocolonies.inn.sights"
                    : "gui.nerocolonies.inn.guests");
            right -= buttonWidth(text);
            press(g, right, BAR_Y, buttonWidth(text), text, this.page != page, null,
                    shift -> showSights(page == Page.SIGHTS));
            if (this.page == page) {
                fill(g, right, BAR_Y + 12, right + buttonWidth(text), BAR_Y + 13, GOLD); // you are here
            }
            right -= 3;
        }
    }

    /** The line under the card: what the last click did, or why nothing can be clicked. */
    private void drawFooter(GuiGraphicsExtractor g, InnViewPayload payload) {
        String key = ClientInnView.message();
        int color = ClientInnView.messageGood() ? GOOD : BAD;
        if (key.isEmpty()) {
            color = SUBTLE;
            if (payload.exhibit()) {
                key = "gui.nerocolonies.trade.exhibit";
            } else if (!payload.view().manage()) {
                key = "gui.nerocolonies.inn.look_only";
            }
        }
        if (!key.isEmpty()) {
            cut(g, Component.translatable(key), CARD_X + 2, HEIGHT - 12, CARD_RIGHT - CARD_X - 4, color);
        }
    }

    // --- the scrolling list -------------------------------------------------

    private void drawList(GuiGraphicsExtractor g, InnViewPayload payload) {
        this.clipTop = VIEW_TOP;
        this.clipBottom = VIEW_BOTTOM;
        this.scroll = Math.max(0, Math.min(this.scroll, this.contentHeight - (VIEW_BOTTOM - VIEW_TOP)));
        int top = VIEW_TOP - this.scroll;
        g.enableScissor(this.leftPos + CARD_X, this.topPos + VIEW_TOP, this.leftPos + CARD_RIGHT,
                this.topPos + VIEW_BOTTOM);
        int end = this.page == Page.GUESTS ? drawGuests(g, top, payload.view()) : drawSights(g, top, payload.view());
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

    // --- the guests ---------------------------------------------------------

    private static final int ROW_H = 45;
    private static final int SIGHT_H = 24;

    private int drawGuests(GuiGraphicsExtractor g, int start, InnView view) {
        int y = drawHouse(g, start, view);
        if (view.guests().isEmpty()) {
            cardTop(g, y, ACCENT);
            return note(g, y + 4, view.level() == 0 ? "gui.nerocolonies.inn.build"
                    : "gui.nerocolonies.inn.nobody", SUBTLE);
        }
        for (InnView.Row one : view.guests()) {
            if (y + ROW_H > VIEW_TOP && y < VIEW_BOTTOM) {
                drawGuest(g, y, view, one);
            }
            y += ROW_H;
        }
        return y;
    }

    /** The card about the Inn itself: who may move in and what the visitors left. */
    private int drawHouse(GuiGraphicsExtractor g, int top, InnView view) {
        cardTop(g, top, GOLD);
        strip(g, top + 4, 27);
        int y = top + 5;
        int right = IN_X + IN_W;
        Component policy = Component.translatable(view.policy().key());
        right -= buttonWidth(policy);
        press(g, right, y - 1, buttonWidth(policy), policy, view.manage(),
                Component.translatable(view.policy().key() + ".tip"), shift -> send(InnIntents.POLICY, 0));
        cut(g, Component.translatable("gui.nerocolonies.inn.policy"), IN_X, y + 1, right - 4 - IN_X, SUBTLE);
        y += 13;
        Component took = view.money() ? Component.translatable("gui.nerocolonies.inn.coins", view.coins(), view.till())
                : Component.translatable("gui.nerocolonies.inn.goods", view.parcels());
        cut(g, took, IN_X, y + 1, IN_W - 104, SUBTLE);
        Component host = Component.translatable(view.host() ? "gui.nerocolonies.inn.host"
                : "gui.nerocolonies.inn.no_host");
        labelRight(g, Component.literal(clamp(host.getString(), 100)), IN_X + IN_W - 100, 100, y + 1,
                view.host() ? GOOD : MUTED);
        hint(IN_X + IN_W - 100, y, 100, LINE, Component.translatable(view.host() ? "gui.nerocolonies.inn.host.tip"
                : "gui.nerocolonies.inn.no_host.tip"));
        return top + 34;
    }

    private void drawGuest(GuiGraphicsExtractor g, int top, InnView view, InnView.Row one) {
        boolean asks = !one.asks().isEmpty();
        cardTop(g, top, asks ? GOLD : PANEL_EDGE);
        strip(g, top + 4, ROW_H - 7);
        int y = top + 5;
        icon(g, asks ? one.icon() : BOOK, IN_X - 1, y);
        int right = IN_X + IN_W;
        if (asks) {
            Component no = Component.translatable("gui.nerocolonies.inn.decline");
            right -= buttonWidth(no);
            press(g, right, y, buttonWidth(no), no, view.manage(), null,
                    shift -> send(InnIntents.DECLINE, one.guest()));
            Component yes = Component.translatable("gui.nerocolonies.inn.welcome");
            right -= buttonWidth(yes) + 3;
            press(g, right, y, buttonWidth(yes), yes, view.manage() && view.bed(),
                    Component.translatable(view.bed() ? "gui.nerocolonies.inn.welcome.tip"
                            : "message.nerocolonies.inn.no_bed"), shift -> send(InnIntents.WELCOME, one.guest()));
        }
        int x = IN_X + 20;
        cut(g, Component.translatable(one.name()), x, y, 56, asks ? GOLD : TITLE);
        cut(g, Component.translatable(one.kind().key()), x + 60, y, right - 4 - x - 60, SUBTLE);
        y += 11;
        Component second = asks ? Component.translatable("gui.nerocolonies.inn.asks",
                Component.translatable(one.asks()), one.skill())
                : Component.translatable(one.way().key());
        cut(g, second, x, y + (asks ? 2 : 0), IN_X + IN_W - x, asks ? GOOD : SUBTLE);
        y += 11;
        Component days = one.hours() < 24 ? Component.translatable("gui.nerocolonies.inn.hours", one.hours())
                : Component.translatable("gui.nerocolonies.inn.days", (one.hours() + 23) / 24);
        int width = Math.min(90, this.font.width(days.getString()));
        cut(g, days, IN_X + IN_W - width, y, width, ACCENT);
        cut(g, one.doing().isEmpty() ? Component.translatable("gui.nerocolonies.inn.joy", one.joy())
                : Component.translatable("visitor.nerocolonies.does." + one.doing()), x, y,
                IN_X + IN_W - width - 6 - x, SUBTLE);
        hGauge(g, x, y + 11, IN_X + IN_W - x, 3, frac(one.joy(), 100),
                one.joy() >= 70 ? GOOD : one.joy() >= 40 ? ACCENT : WARN);
        hint(x, y + 10, IN_X + IN_W - x, 5, Component.translatable("gui.nerocolonies.inn.joy", one.joy()));
    }

    // --- what there is to see -------------------------------------------------

    private int drawSights(GuiGraphicsExtractor g, int start, InnView view) {
        cardTop(g, start, ACCENT);
        int y = note(g, start + 4, view.sights().isEmpty() ? "gui.nerocolonies.inn.no_sights"
                : "gui.nerocolonies.inn.sights.about", SUBTLE);
        for (InnView.Sight one : view.sights()) {
            if (y + SIGHT_H > VIEW_TOP && y < VIEW_BOTTOM) {
                cardTop(g, y, PANEL_EDGE);
                strip(g, y + 4, SIGHT_H - 7);
                cut(g, Component.translatable(one.name()), IN_X, y + 3, 150, TITLE);
                cut(g, Component.translatable(one.does().key()), IN_X, y + 12, 150, SUBTLE);
                Component joy = Component.translatable("gui.nerocolonies.inn.sight.joy", one.joy());
                labelRight(g, joy, IN_X + 154, IN_W - 154, y + 3, GOOD);
                if (one.coins() > 0) {
                    labelRight(g, Component.translatable("gui.nerocolonies.inn.sight.coins", one.coins()), IN_X + 154,
                            IN_W - 154, y + 12, GOLD);
                }
            }
            y += SIGHT_H;
        }
        return y;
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
        this.scroll += turn * 18;
        return true;
    }
}
