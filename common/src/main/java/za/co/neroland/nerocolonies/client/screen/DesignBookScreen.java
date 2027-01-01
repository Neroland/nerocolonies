package za.co.neroland.nerocolonies.client.screen;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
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

import za.co.neroland.nerocolonies.client.ClientDesignView;
import za.co.neroland.nerocolonies.colony.designs.Design;
import za.co.neroland.nerocolonies.colony.designs.DesignView;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.menu.DesignBookMenu;
import za.co.neroland.nerocolonies.network.DesignIntentPayload;
import za.co.neroland.nerocolonies.network.DesignViewPayload;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * The Design Book's screen (since 1.16.0): the colony's own designs, a page to make a new one from the marked box, a
 * page with what one takes, and lists to pick a trade or a file from. Like the Order Board's screen it draws the
 * server's last {@link DesignViewPayload}, sends what is clicked back as a {@link DesignIntentPayload} and decides
 * nothing. A control registers its click area as it is drawn.
 */
public class DesignBookScreen extends NeroColoniesScreen<DesignBookMenu> {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 224;
    private static final int ACCENT = 0xFF6FB6E8;
    private static final int CARD = 0xFF182230;
    private static final int TIP_FILL = 0xFF0E151F;

    private static final int BAR_Y = 18;
    private static final int CARD_X = 6;
    private static final int CARD_Y = 35;
    private static final int CARD_RIGHT = WIDTH - 6;
    private static final int CARD_BOTTOM = HEIGHT - 17;
    private static final int VIEW_BOTTOM = CARD_BOTTOM - 3;
    private static final int LIST_X = CARD_X + 3;
    /** Rows end here; the scroll bar has the rest. */
    private static final int LIST_W = CARD_RIGHT - 10 - LIST_X;
    /** Text and controls inside a row. */
    private static final int IN_X = LIST_X + 5;
    private static final int IN_W = LIST_W - 10;
    private static final int BUTTON_H = 12;

    /** The name field of a new design, and where the list under it starts. */
    private static final int FIELD_X = IN_X + 34;
    private static final int FIELD_Y = CARD_Y + 4;
    private static final int NEW_TOP = CARD_Y + 54;
    private static final int LIST_TOP = CARD_Y + 3;

    /** What fills the card. */
    public enum Page {
        LIST, NEW, BILL, TRADES, FILES
    }

    /** A click area drawn this frame. */
    private record Hot(int x, int y, int width, int height, Press press) {
    }

    @FunctionalInterface
    private interface Press {
        void run(boolean shift);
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
    private String typed = "";
    /** The name the server has last been told, and how long ago the field changed. */
    private String sent = "";
    private boolean named;

    /** Deleting asks once more: which design, and for how many more ticks. */
    private long confirm;
    private int confirmTicks;

    public DesignBookScreen(DesignBookMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, ACCENT, WIDTH, HEIGHT);
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    /** Turns to a page; the book's own buttons do the same. */
    public void turnTo(Page next) {
        this.page = next;
        this.scroll = 0;
        updateField();
    }

    /** Types a name for the next design, as the player would. */
    public void typeName(String name) {
        this.typed = name;
        if (this.field != null) {
            this.field.setValue(name);
        }
    }

    @Nullable
    private DesignViewPayload payload() {
        return ClientDesignView.get(this.menu.containerId);
    }

    // --- life cycle ---------------------------------------------------------

    @Override
    protected void init() {
        super.init();
        this.field = new EditBox(this.font, this.leftPos + FIELD_X, this.topPos + FIELD_Y, 150, 14,
                Component.translatable("gui.nerocolonies.design.name"));
        this.field.setMaxLength(32);
        this.field.setBordered(true);
        this.field.setValue(this.typed);
        this.field.setHint(Component.translatable("gui.nerocolonies.design.name.hint"));
        this.addRenderableWidget(this.field);
        updateField();
    }

    /** Whether the next design gets a name of its own; a next level takes its building's. */
    private boolean asksName() {
        DesignViewPayload payload = payload();
        return this.page == Page.NEW && payload != null && payload.view().setup().after() == 0L;
    }

    private void updateField() {
        if (this.field == null) {
            return;
        }
        boolean show = asksName();
        //? if >=26.4 {
        this.field.setVisible(show);
        //?} else {
        /*this.field.visible = show;
        *///?}
        this.field.active = show;
        if (!show) {
            this.field.setFocused(false);
            if (getFocused() == this.field) {
                setFocused(null);
            }
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.confirmTicks > 0 && --this.confirmTicks == 0) {
            this.confirm = 0L;
        }
        if (this.field != null) {
            this.typed = this.field.getValue();
        }
        String code = ClientDesignView.takeCode();
        if (!code.isEmpty()) {
            Minecraft.getInstance().keyboardHandler.setClipboard(code);
        }
        DesignViewPayload payload = payload();
        if (payload == null) {
            return;
        }
        String known = payload.view().setup().name();
        if (!this.named || !known.equals(this.sent) && this.typed.equals(this.sent)) {
            // The server filled it in from a code or a file, or the design was added.
            this.named = true;
            this.sent = known;
            typeName(known);
        }
        updateField();
    }

    // --- sending ------------------------------------------------------------

    private void send(int op, long number, int level, String text) {
        Services.NETWORK.sendToServer(new DesignIntentPayload(this.menu.containerId, op, number, level, text, ""));
    }

    private void setup(Design.Purpose purpose, String trade, long after) {
        this.sent = this.typed;
        Services.NETWORK.sendToServer(new DesignIntentPayload(this.menu.containerId, DesignIntentPayload.OP_SETUP,
                after, purpose.ordinal(), this.typed, trade));
    }

    /** Tells the server the name before something that uses it. */
    private void sendName(DesignView view) {
        if (!this.typed.equals(view.setup().name())) {
            setup(view.setup().purpose(), view.setup().trade(), view.setup().after());
        }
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

    /** The card is painted under the widgets, so the name field shows on top of it. */
    @Override
    protected void paintTrays(GuiGraphicsExtractor g) {
        fill(g, CARD_X - 1, CARD_Y - 1, CARD_RIGHT + 1, CARD_BOTTOM + 1, INK);
        fill(g, CARD_X, CARD_Y, CARD_RIGHT, CARD_BOTTOM, TROUGH);
        if (this.page == Page.NEW) {
            fill(g, CARD_X, CARD_Y, CARD_RIGHT, NEW_TOP - 2, CARD);
        }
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
        DesignViewPayload payload = payload();
        clampedLabel(g, payload == null ? this.title
                : Component.translatable("gui.nerocolonies.design.title_of", payload.view().name()), this.titleLabelX,
                this.titleLabelY, WIDTH - 16, TITLE);
        if (payload == null) {
            clampedCentered(g, Component.translatable("gui.nerocolonies.design.loading"), CARD_X,
                    CARD_RIGHT - CARD_X, (CARD_Y + CARD_BOTTOM) / 2 - 4, SUBTLE);
            return;
        }
        DesignView view = payload.view();
        drawBar(g, view);
        if (this.page == Page.NEW) {
            drawHead(g, view);
        }
        drawList(g, view);
        drawFooter(g, payload);
        drawTip(g);
    }

    /** The line above the card: which page is open, and how many designs there are. */
    private void drawBar(GuiGraphicsExtractor g, DesignView view) {
        int x = tab(g, CARD_X, "list", Page.LIST);
        x = tab(g, x, "new", Page.NEW);
        x = tab(g, x, "files", Page.FILES);
        Component count = Component.translatable("gui.nerocolonies.design.count", view.designs().size(), view.limit());
        labelRight(g, Component.literal(clamp(count.getString(), CARD_RIGHT - x - 4)), x + 4, CARD_RIGHT - x - 4,
                BAR_Y + 2, view.designs().size() >= view.limit() ? WARN : SUBTLE);
    }

    private int tab(GuiGraphicsExtractor g, int x, String key, Page to) {
        Component text = Component.translatable("gui.nerocolonies.design.tab." + key);
        int width = buttonWidth(text);
        boolean open = this.page == to || to == Page.NEW && this.page == Page.TRADES
                || to == Page.LIST && this.page == Page.BILL;
        press(g, x, BAR_Y, width, text, true, Component.translatable("gui.nerocolonies.design.tab." + key + ".tip"),
                shift -> turnTo(to));
        if (open) {
            fill(g, x, BAR_Y + BUTTON_H, x + width, BAR_Y + BUTTON_H + 2, ACCENT);
        }
        return x + width + 4;
    }

    /** The line under the card: what the last click did, or why nothing can be added. */
    private void drawFooter(GuiGraphicsExtractor g, DesignViewPayload payload) {
        String key = ClientDesignView.message();
        int color = ClientDesignView.messageGood() ? GOOD : BAD;
        if (key.isEmpty() && !payload.view().enabled()) {
            key = "message.nerocolonies.design.off";
            color = WARN;
        }
        if (!key.isEmpty()) {
            cut(g, Component.translatable(key), CARD_X + 2, HEIGHT - 12, CARD_RIGHT - CARD_X - 4, color);
        }
    }

    // --- the scrolling list -------------------------------------------------

    private void drawList(GuiGraphicsExtractor g, DesignView view) {
        int viewTop = this.page == Page.NEW ? NEW_TOP : LIST_TOP;
        this.clipTop = viewTop;
        this.clipBottom = VIEW_BOTTOM;
        this.scroll = Math.max(0, Math.min(this.scroll, this.contentHeight - (VIEW_BOTTOM - viewTop)));
        int top = viewTop - this.scroll;
        g.enableScissor(this.leftPos + CARD_X, this.topPos + viewTop, this.leftPos + CARD_RIGHT,
                this.topPos + VIEW_BOTTOM);
        int end = switch (this.page) {
            case NEW -> drawNew(g, top, view);
            case BILL -> drawBill(g, drawBillHead(g, top, view), view);
            case TRADES -> drawTrades(g, top, view);
            case FILES -> drawFiles(g, top, view);
            default -> drawDesigns(g, top, view);
        };
        g.disableScissor();
        this.contentHeight = end - top;
        int room = VIEW_BOTTOM - viewTop;
        if (this.contentHeight > room) {
            int x = CARD_RIGHT - 5;
            int size = Math.max(12, room * room / this.contentHeight);
            int y = viewTop + (room - size) * this.scroll / Math.max(1, this.contentHeight - room);
            fill(g, x, viewTop, x + 3, VIEW_BOTTOM, INK);
            fill(g, x, y, x + 3, y + size, PANEL_EDGE);
            this.hots.add(new Hot(CARD_RIGHT - 7, viewTop, 7, room, shift -> this.scroll =
                    (this.hoverY - viewTop) * this.contentHeight / room - room / 2));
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

    // --- the catalogue ------------------------------------------------------

    private static Component purpose(Design.Purpose purpose, String trade) {
        Identifier id = purpose == Design.Purpose.WORK ? Identifier.tryParse(trade) : null;
        return id == null || trade.isEmpty()
                ? Component.translatable("gui.nerocolonies.design.purpose." + purpose.id())
                : Component.translatable("gui.nerocolonies.design.purpose.work_of",
                        Component.translatable(ProfessionDefinition.nameKey(id)));
    }

    private static Component size(DesignView.Size size) {
        return Component.translatable("gui.nerocolonies.design.size", size.width(), size.depth(), size.height(),
                size.blocks());
    }

    private int drawDesigns(GuiGraphicsExtractor g, int start, DesignView view) {
        int y = start;
        if (view.designs().isEmpty()) {
            return note(g, y, "gui.nerocolonies.design.none", SUBTLE);
        }
        for (DesignView.Row row : view.designs()) {
            y = drawDesign(g, y, view, row);
        }
        return y;
    }

    private int drawDesign(GuiGraphicsExtractor g, int start, DesignView view, DesignView.Row row) {
        int y = start;
        cardTop(g, y, row.standing() > 0 ? GOOD : ACCENT);
        y += 4;
        strip(g, y, 13);
        Component standing = Component.translatable(row.standing() > 0 ? "gui.nerocolonies.design.standing"
                : "gui.nerocolonies.design.not_standing", row.standing());
        int width = Math.min(110, this.font.width(standing.getString()));
        labelRight(g, standing, IN_X + IN_W - width, width, y + 2, row.standing() > 0 ? GOOD : SUBTLE);
        cut(g, Component.literal(row.name()), IN_X, y + 2, IN_W - width - 6, TITLE);
        y += 13;
        strip(g, y, LINE + 1);
        cut(g, purpose(row.purpose(), row.trade()), IN_X, y, IN_W, ACCENT);
        y += LINE + 1;
        for (int i = 0; i < row.levels().size(); i++) {
            int level = i + 1;
            strip(g, y, BUTTON_H + 2);
            int right = IN_X + IN_W;
            right = act(g, right, y, "copy", view.manage(), shift -> send(DesignIntentPayload.OP_COPY, row.number(),
                    level, ""));
            right = act(g, right, y, "bill", true, shift -> {
                send(DesignIntentPayload.OP_CHOOSE, row.number(), level, "");
                turnTo(Page.BILL);
            });
            cut(g, Component.translatable("gui.nerocolonies.design.level", roman(level), size(row.levels().get(i))),
                    IN_X, y + 2, right - 4 - IN_X, SUBTLE);
            y += BUTTON_H + 2;
        }
        strip(g, y, BUTTON_H + 4);
        int right = IN_X + IN_W;
        boolean asking = this.confirm == row.number();
        right = act(g, right, y + 1, asking ? "sure" : "delete", view.manage(), shift -> delete(row.number()));
        if (row.levels().size() > 1) {
            right = act(g, right, y + 1, "remove_level", view.manage(),
                    shift -> send(DesignIntentPayload.OP_REMOVE_LEVEL, row.number(), 0, ""));
        }
        right = act(g, right, y + 1, "save", view.manage(),
                shift -> send(DesignIntentPayload.OP_SAVE, row.number(), 0, ""));
        if (row.levels().size() < Design.MAX_LEVELS) {
            act(g, right, y + 1, "next", view.manage() && view.enabled(), shift -> {
                setup(row.purpose(), row.trade(), row.number());
                turnTo(Page.NEW);
            });
        }
        return y + BUTTON_H + 7;
    }

    private static String roman(int level) {
        return "I".repeat(Math.max(1, level));
    }

    /** A button that ends at {@code right}. Returns where the next one to its left ends. */
    private int act(GuiGraphicsExtractor g, int right, int y, String key, boolean enabled, Press press) {
        Component text = Component.translatable("gui.nerocolonies.design." + key);
        int width = buttonWidth(text);
        press(g, right - width, y, width, text, enabled,
                Component.translatable("gui.nerocolonies.design." + key + ".tip"), press);
        return right - width - 3;
    }

    /** The first click asks, the second within three seconds deletes. */
    private void delete(long number) {
        if (this.confirm == number) {
            this.confirm = 0L;
            send(DesignIntentPayload.OP_DELETE, number, 0, "");
        } else {
            this.confirm = number;
            this.confirmTicks = 60;
        }
    }

    // --- a new design -------------------------------------------------------

    /** The part of the page that does not scroll: the name and what the building is for. */
    private void drawHead(GuiGraphicsExtractor g, DesignView view) {
        DesignView.Setup setup = view.setup();
        int y = FIELD_Y + 3;
        if (setup.after() != 0L) {
            String name = view.designs().stream().filter(row -> row.number() == setup.after())
                    .map(DesignView.Row::name).findFirst().orElse("");
            int right = act(g, IN_X + IN_W, FIELD_Y + 1, "new_instead", true,
                    shift -> setup(setup.purpose(), setup.trade(), 0L));
            cut(g, Component.translatable("gui.nerocolonies.design.next_of", name), IN_X, y, right - 4 - IN_X, TITLE);
            cut(g, purpose(setup.purpose(), setup.trade()), IN_X, y + 17, IN_W, ACCENT);
            return;
        }
        label(g, Component.translatable("gui.nerocolonies.design.name"), IN_X, y, SUBTLE);
        y = FIELD_Y + 18;
        label(g, Component.translatable("gui.nerocolonies.design.use"), IN_X, y + 2, SUBTLE);
        int x = FIELD_X;
        for (Design.Purpose purpose : Design.Purpose.values()) {
            Component text = Component.translatable("gui.nerocolonies.design.purpose." + purpose.id());
            int width = buttonWidth(text);
            press(g, x, y, width, text, true,
                    Component.translatable("gui.nerocolonies.design.purpose." + purpose.id() + ".tip"), shift -> {
                        setup(purpose, setup.trade(), 0L);
                        if (purpose == Design.Purpose.WORK) {
                            turnTo(Page.TRADES);
                        }
                    });
            if (purpose == setup.purpose()) {
                fill(g, x, y + BUTTON_H, x + width, y + BUTTON_H + 2, ACCENT);
            }
            x += width + 4;
        }
        if (setup.purpose() == Design.Purpose.WORK) {
            cut(g, setup.trade().isEmpty() ? Component.translatable("gui.nerocolonies.design.no_trade")
                    : purpose(setup.purpose(), setup.trade()), IN_X, y + 17, IN_W,
                    setup.trade().isEmpty() ? WARN : ACCENT);
        } else {
            cut(g, Component.translatable("gui.nerocolonies.design.purpose." + setup.purpose().id() + ".tip"), IN_X,
                    y + 17, IN_W, SUBTLE);
        }
    }

    private int drawNew(GuiGraphicsExtractor g, int start, DesignView view) {
        int y = start;
        DesignView.Marks marks = view.marks();
        cardTop(g, y, marks == null ? WARN : ACCENT);
        y += 4;
        strip(g, y, BUTTON_H + 4);
        boolean ready = marks != null && marks.front() >= 0 && view.manage() && view.enabled();
        int right = act(g, IN_X + IN_W, y, "paste", view.manage() && view.enabled(),
                shift -> send(DesignIntentPayload.OP_PASTE, 0L, 0,
                        Minecraft.getInstance().keyboardHandler.getClipboard().trim()));
        if (marks != null) {
            right = act(g, right, y, "clear", true, shift -> send(DesignIntentPayload.OP_CLEAR, 0L, 0, ""));
        }
        act(g, right, y, "read", ready, shift -> {
            sendName(view);
            send(DesignIntentPayload.OP_READ, 0L, 0, "");
        });
        y += BUTTON_H + 4;
        Component marked = marks == null ? Component.translatable("gui.nerocolonies.design.unmarked")
                : marks.front() < 0 ? Component.translatable("gui.nerocolonies.design.marked_no_front", marks.width(),
                        marks.depth(), marks.height())
                : Component.translatable("gui.nerocolonies.design.marked", marks.width(), marks.depth(),
                        marks.height());
        y = lines(g, y, marked, marks == null || marks.front() < 0 ? WARN : SUBTLE);
        y = lines(g, y, Component.translatable("gui.nerocolonies.design.limits", view.largest(), view.highest()),
                MUTED);
        y += 3;
        DesignView.Draft draft = view.draft();
        if (draft == null) {
            return y;
        }
        boolean fine = draft.problems().isEmpty();
        cardTop(g, y, fine ? GOOD : BAD);
        y += 4;
        strip(g, y, BUTTON_H + 2);
        right = act(g, IN_X + IN_W, y, "add", fine && view.manage() && view.enabled(), shift -> {
            sendName(view);
            send(DesignIntentPayload.OP_ADD, 0L, 0, "");
            turnTo(Page.LIST);
        });
        cut(g, Component.translatable(fine ? "gui.nerocolonies.design.fine" : "gui.nerocolonies.design.not_fine"),
                IN_X, y + 2, right - 4 - IN_X, fine ? GOOD : BAD);
        y += BUTTON_H + 2;
        for (int i = 0; i < draft.levels().size(); i++) {
            y = lines(g, y, draft.levels().size() > 1 ? Component.translatable("gui.nerocolonies.design.level",
                    roman(i + 1), size(draft.levels().get(i))) : size(draft.levels().get(i)), SUBTLE);
        }
        if (draft.leftOut() > 0) {
            y = lines(g, y, Component.translatable("gui.nerocolonies.design.left_out", draft.leftOut()), WARN);
        }
        for (DesignView.Problem problem : draft.problems()) {
            Component text = Component.translatable(problem.problem().langKey(), problem.count());
            y = lines(g, y, draft.levels().size() > 1 ? Component.translatable("gui.nerocolonies.design.level",
                    roman(problem.level()), text) : text, BAD);
        }
        y += 3;
        if (view.chosen() == 0L) {
            y = drawBill(g, y, view);
        }
        return y;
    }

    /** A paragraph of a card. */
    private int lines(GuiGraphicsExtractor g, int start, Component text, int color) {
        int y = start;
        for (String line : wrap(text.getString(), IN_W, 4)) {
            strip(g, y, LINE);
            label(g, Component.literal(line), IN_X, y + 1, color);
            y += LINE;
        }
        strip(g, y, 2);
        return y + 2;
    }

    // --- materials ----------------------------------------------------------

    private int drawBillHead(GuiGraphicsExtractor g, int start, DesignView view) {
        String name = view.designs().stream().filter(row -> row.number() == view.chosen())
                .map(DesignView.Row::name).findFirst().orElse("");
        cardTop(g, start, ACCENT);
        strip(g, start + 4, BUTTON_H + 2);
        Component back = Component.translatable("gui.nerocolonies.trade.back");
        int width = buttonWidth(back);
        press(g, IN_X + IN_W - width, start + 4, width, back, true, null, shift -> turnTo(Page.LIST));
        cut(g, Component.translatable("gui.nerocolonies.design.bill_of", name, roman(view.level())), IN_X, start + 6,
                IN_W - width - 6, TITLE);
        return start + BUTTON_H + 9;
    }

    private int drawBill(GuiGraphicsExtractor g, int start, DesignView view) {
        int y = start;
        if (view.bill().isEmpty()) {
            return note(g, y, "gui.nerocolonies.design.bill_empty", SUBTLE);
        }
        for (DesignView.Material material : view.bill()) {
            strip(g, y, 18);
            icon(g, material.item(), IN_X, y + 1);
            boolean enough = material.have() >= material.count();
            Component amount = Component.translatable("gui.nerocolonies.value.ratio", material.have(),
                    material.count());
            int width = Math.min(90, this.font.width(amount.getString()));
            labelRight(g, amount, IN_X + IN_W - width, width, y + 5, enough ? GOOD : WARN);
            cut(g, itemName(material.item()), IN_X + 22, y + 5, IN_W - 28 - width, enough ? SUBTLE : TITLE);
            y += 19;
        }
        return y;
    }

    // --- lists to pick from -------------------------------------------------

    private int drawTrades(GuiGraphicsExtractor g, int start, DesignView view) {
        int y = note(g, start, "gui.nerocolonies.design.trades", TITLE);
        for (Identifier trade : view.trades()) {
            boolean chosen = trade.toString().equals(view.setup().trade());
            y = choice(g, y, Component.translatable(ProfessionDefinition.nameKey(trade)), chosen, shift -> {
                setup(Design.Purpose.WORK, trade.toString(), 0L);
                turnTo(Page.NEW);
            });
        }
        return y;
    }

    private int drawFiles(GuiGraphicsExtractor g, int start, DesignView view) {
        int y = note(g, start, view.files().isEmpty() ? "gui.nerocolonies.design.no_files"
                : "gui.nerocolonies.design.files", view.files().isEmpty() ? SUBTLE : TITLE);
        for (String file : view.files()) {
            y = choice(g, y, Component.literal(file), false, shift -> {
                this.sent = this.typed;
                send(DesignIntentPayload.OP_LOAD, 0L, 0, file);
                turnTo(Page.NEW);
            });
        }
        return y;
    }

    private int choice(GuiGraphicsExtractor g, int y, Component text, boolean chosen, Press press) {
        strip(g, y, 14);
        boolean over = visible(this.hoverY) && within(this.hoverX, this.hoverY, LIST_X, y, LIST_W, 14);
        if (over) {
            fill(g, LIST_X, y, LIST_X + LIST_W, y + 14, PANEL_EDGE);
        }
        cut(g, text, IN_X, y + 3, IN_W, chosen ? ACCENT : over ? TITLE : SUBTLE);
        int top = Math.max(y, this.clipTop);
        int bottom = Math.min(y + 14, this.clipBottom);
        if (bottom > top) {
            this.hots.add(new Hot(LIST_X, top, LIST_W, bottom - top, press));
        }
        return y + 15;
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

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (this.page != Page.LIST && event.isEscape()) {
            turnTo(this.page == Page.TRADES ? Page.NEW : Page.LIST);
            return true;
        }
        if (this.field != null && this.field.isFocused()) {
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                this.field.setFocused(false);
                setFocused(null);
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
