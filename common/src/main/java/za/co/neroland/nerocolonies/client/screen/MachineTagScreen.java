package za.co.neroland.nerocolonies.client.screen;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
//? if >=1.21.9 {
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.client.ClientMachineView;
import za.co.neroland.nerocolonies.client.ClientNeedsHud;
import za.co.neroland.nerocolonies.colony.machines.MachineRules;
import za.co.neroland.nerocolonies.colony.machines.MachineView;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachine;
import za.co.neroland.nerocolonies.content.MachinePresetRules;
import za.co.neroland.nerocolonies.content.TendingRules;
import za.co.neroland.nerocolonies.menu.MachineTagMenu;
import za.co.neroland.nerocolonies.network.MachineIntentPayload;
import za.co.neroland.nerocolonies.network.MachineViewPayload;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * The settings of a tagged machine (since 1.14.0): how it is doing, what the colony keeps in it, the sides its
 * goods go in and out, and whether the colony takes its products and gives it power. Everything shown comes from
 * {@link ClientMachineView}; every click is a {@link MachineIntentPayload} the server checks again.
 */
public class MachineTagScreen extends NeroColoniesScreen<MachineTagMenu> {

    private static final int WIDTH = 256;
    private static final int HEIGHT = 222;
    private static final int ACCENT = 0xFF58C7C0;
    private static final int CARD = 0xFF182230;
    private static final int TIP_FILL = 0xFF0E151F;
    private static final int CARD_X = 6;
    private static final int CARD_Y = 50;
    private static final int CARD_RIGHT = WIDTH - 6;
    private static final int CARD_BOTTOM = HEIGHT - 17;
    private static final int LIST_TOP = CARD_Y + 17;
    private static final int LIST_BOTTOM = 148;
    private static final int ROW_H = 24;
    private static final int IN_X = CARD_X + 5;
    private static final int IN_W = CARD_RIGHT - CARD_X - 10;
    private static final int BUTTON_H = 12;
    private static final int FIELD_Y = CARD_Y + 30;
    private static final int GRID_Y = FIELD_Y + 20;
    private static final int GRID_COLUMNS = 12;
    private static final int GRID_ROWS = 4;
    private static final int MAX_FOUND = 500;
    private static final int[] STEPS = {1, 16, 64};
    private static final String[] FACES = {TendingRules.ANY, TendingRules.UP, TendingRules.SIDE, TendingRules.DOWN};

    private enum Page {
        LIST, PICK, NUMBER
    }

    /** What a typed number means. */
    private enum Asking {
        KEEP, RESERVE
    }

    /** A click area drawn this frame. */
    private record Hot(int x, int y, int width, int height, Press press) {
    }

    @FunctionalInterface
    private interface Press {
        void run(boolean shift);
    }

    private final Inventory carried;
    private final List<Hot> hots = new ArrayList<>();

    private Page page = Page.LIST;
    private int scroll;
    private int clipTop;
    private int clipBottom = HEIGHT;
    @Nullable
    private Component tip;

    @Nullable
    private EditBox field;
    private String fieldText = "";
    private Asking asking = Asking.KEEP;
    private String target = "";
    private boolean fuel;
    private int keep;
    private int reserve;
    @Nullable
    private String searched;
    private List<ItemStack> found = List.of();
    private int gridRow;
    private int confirmTicks;

    public MachineTagScreen(MachineTagMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, ACCENT, WIDTH, HEIGHT);
        this.carried = playerInventory;
        this.titleLabelX = 8;
        this.titleLabelY = 4;
    }

    @Nullable
    private MachineViewPayload payload() {
        return ClientMachineView.get(this.menu.containerId);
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
            this.field.setHint(Component.translatable(this.page == Page.PICK ? "gui.nerocolonies.trade.pick.hint"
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
        if (this.confirmTicks > 0) {
            this.confirmTicks--;
        }
        if (this.field != null) {
            this.fieldText = this.field.getValue();
        }
        MachineViewPayload payload = payload();
        if (this.page != Page.LIST && (payload == null || !payload.view().manage())) {
            turnTo(Page.LIST, "");
        }
        if (this.page == Page.PICK && !this.fieldText.equals(this.searched)) {
            search(this.fieldText);
        }
    }

    // --- sending ------------------------------------------------------------

    private void send(int op, String text, boolean flag, int number, int kept) {
        Services.NETWORK.sendToServer(new MachineIntentPayload(this.menu.containerId, op, text, flag, number, kept));
    }

    private void sendLine(String item, boolean isFuel, int amount, int kept) {
        send(MachineIntentPayload.OP_LINE, item, isFuel, amount, kept);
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
        fill(g, CARD_X, CARD_Y, CARD_RIGHT, CARD_BOTTOM, CARD);
        fill(g, CARD_X, CARD_Y, CARD_RIGHT, CARD_Y + 1, ACCENT);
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
        MachineViewPayload payload = payload();
        if (payload == null) {
            clampedLabel(g, this.title, this.titleLabelX, this.titleLabelY, WIDTH - 16, TITLE);
            clampedCentered(g, Component.translatable("gui.nerocolonies.trade.loading"), CARD_X,
                    CARD_RIGHT - CARD_X, (CARD_Y + CARD_BOTTOM) / 2 - 4, SUBTLE);
            return;
        }
        MachineView view = payload.view();
        drawHead(g, view);
        switch (this.page) {
            case PICK -> drawPick(g);
            case NUMBER -> drawNumber(g);
            default -> {
                drawLines(g, view);
                drawSwitches(g, view);
            }
        }
        drawFooter(g, view);
        drawTip(g);
    }

    /** The machine, a light and one sentence on how it is doing. */
    private void drawHead(GuiGraphicsExtractor g, MachineView view) {
        ItemStack block = stack(view.block());
        Component count = Component.translatable("gui.nerocolonies.machine.count", view.count(), view.cap());
        int width = this.font.width(count.getString());
        label(g, count, WIDTH - 8 - width, this.titleLabelY, SUBTLE);
        cut(g, block.isEmpty() ? Component.literal(view.block().toString()) : block.getHoverName(),
                this.titleLabelX, this.titleLabelY, WIDTH - 24 - width, TITLE);
        fill(g, CARD_X - 1, 21, CARD_RIGHT + 1, 46, INK);
        fill(g, CARD_X, 22, CARD_RIGHT, 45, TROUGH);
        slotWell(g, CARD_X + 4, 25);
        if (!block.isEmpty()) {
            g.item(block, this.leftPos + CARD_X + 4, this.topPos + 25);
        }
        int light = light(view.status());
        fill(g, CARD_X + 27, 30, CARD_X + 34, 37, INK);
        fill(g, CARD_X + 28, 31, CARD_X + 33, 36, light);
        String key = "gui.nerocolonies.machine.status." + view.status();
        List<String> lines = wrap((view.waiting().isEmpty() ? Component.translatable(key)
                : Component.translatable(key, name(view.waiting()))).getString(), CARD_RIGHT - CARD_X - 44, 2);
        int y = lines.size() > 1 ? 24 : 29;
        for (String line : lines) {
            label(g, Component.literal(line), CARD_X + 39, y, TITLE);
            y += LINE;
        }
    }

    private static int light(String status) {
        for (MachineRules.Status known : MachineRules.Status.values()) {
            if (known.key().equals(status)) {
                return switch (known.light()) {
                    case GREEN -> GOOD;
                    case AMBER -> WARN;
                    case OFF -> MUTED;
                };
            }
        }
        return MUTED;
    }

    private void drawLines(GuiGraphicsExtractor g, MachineView view) {
        label(g, Component.translatable("gui.nerocolonies.machine.keeps"), IN_X, CARD_Y + 5, ACCENT);
        boolean more = view.manage() && view.container() && view.lines().size() < MachinePresetRules.MAX_LINES;
        Component addFuel = Component.translatable("gui.nerocolonies.machine.add_fuel");
        Component addInput = Component.translatable("gui.nerocolonies.machine.add_input");
        int x = CARD_RIGHT - 4 - buttonWidth(addFuel);
        press(g, x, CARD_Y + 3, buttonWidth(addFuel), addFuel, more,
                Component.translatable("gui.nerocolonies.machine.add_fuel.tip"), shift -> choose(true));
        x -= buttonWidth(addInput) + 3;
        press(g, x, CARD_Y + 3, buttonWidth(addInput), addInput, more,
                Component.translatable("gui.nerocolonies.machine.add_input.tip"), shift -> choose(false));

        fill(g, CARD_X + 2, LIST_TOP, CARD_RIGHT - 2, LIST_BOTTOM, TROUGH);
        if (view.lines().isEmpty()) {
            wrappedLabel(g, Component.translatable(view.container() ? "gui.nerocolonies.machine.no_lines"
                    : "gui.nerocolonies.machine.no_container"), IN_X + 2, LIST_TOP + 6, IN_W - 4, 6, SUBTLE);
            return;
        }
        int height = LIST_BOTTOM - LIST_TOP;
        int content = view.lines().size() * ROW_H;
        this.scroll = Math.max(0, Math.min(this.scroll, content - height));
        this.clipTop = LIST_TOP;
        this.clipBottom = LIST_BOTTOM;
        g.enableScissor(this.leftPos + CARD_X + 2, this.topPos + LIST_TOP, this.leftPos + CARD_RIGHT - 2,
                this.topPos + LIST_BOTTOM);
        int y = LIST_TOP - this.scroll;
        for (MachineView.Line line : view.lines()) {
            drawLine(g, y, view, line, content > height);
            y += ROW_H;
        }
        g.disableScissor();
        this.clipTop = 0;
        this.clipBottom = HEIGHT;
        if (content > height) {
            int bar = Math.max(10, height * height / content);
            int top = LIST_TOP + (height - bar) * this.scroll / (content - height);
            fill(g, CARD_RIGHT - 5, LIST_TOP, CARD_RIGHT - 2, LIST_BOTTOM, INK);
            fill(g, CARD_RIGHT - 5, top, CARD_RIGHT - 2, top + bar, ACCENT);
        }
    }

    private void drawLine(GuiGraphicsExtractor g, int y, MachineView view, MachineView.Line line, boolean bar) {
        int right = CARD_RIGHT - (bar ? 8 : 5);
        fill(g, CARD_X + 2, y + ROW_H - 1, right + 3, y + ROW_H, DIVIDER);
        slotWell(g, IN_X + 1, y + 3);
        icon(g, line.target(), IN_X + 1, y + 3);
        int x = IN_X + 23;
        if (view.manage()) {
            press(g, right - 13, y + 5, 13, Component.literal("x"), true,
                    Component.translatable("gui.nerocolonies.machine.remove_line"),
                    shift -> sendLine(line.target(), line.fuel(), 0, 0));
            press(g, right - 28, y + 5, 13, Component.literal("+"), line.keep() < TendingRules.MAX_KEEP,
                    Component.translatable("gui.nerocolonies.machine.more"), shift -> sendLine(line.target(),
                            line.fuel(), line.keep() + (shift ? 16 : 1), line.reserve()));
            press(g, right - 43, y + 5, 13, Component.literal("-"), line.keep() > 1,
                    Component.translatable("gui.nerocolonies.machine.less"), shift -> sendLine(line.target(),
                            line.fuel(), Math.max(1, line.keep() - (shift ? 16 : 1)), line.reserve()));
            right -= 46;
        }
        Component amount = Component.translatable("gui.nerocolonies.value.ratio", line.inside(), line.keep());
        int width = this.font.width(amount.getString());
        label(g, amount, right - width, y + 4, line.inside() >= line.keep() ? GOOD
                : line.stored() > line.reserve() ? TITLE : WARN);
        hint(right - width, y + 3, width, LINE, Component.translatable("gui.nerocolonies.machine.keep.tip"));
        ask(right - width, y + 3, width, view, line, Asking.KEEP);
        cut(g, name(line.target()), x, y + 4, right - width - 4 - x, TITLE);
        Component below = Component.translatable(line.fuel() ? "gui.nerocolonies.machine.line.fuel"
                : "gui.nerocolonies.machine.line.input", line.reserve(), line.stored());
        cut(g, below, x, y + 13, right - x, SUBTLE);
        ask(x, y + 13, right - x, view, line, Asking.RESERVE);
    }

    /** A number in a line that opens its page on a click. */
    private void ask(int x, int y, int width, MachineView view, MachineView.Line line, Asking what) {
        int top = Math.max(y, this.clipTop);
        int bottom = Math.min(y + LINE, this.clipBottom);
        if (view.manage() && bottom > top) {
            if (what == Asking.RESERVE) {
                hint(x, top, width, bottom - top, Component.translatable("gui.nerocolonies.machine.reserve.tip"));
            }
            this.hots.add(new Hot(x, top, width, bottom - top, shift -> {
                this.target = line.target();
                this.fuel = line.fuel();
                this.keep = line.keep();
                this.reserve = line.reserve();
                this.asking = what;
                turnTo(Page.NUMBER, Integer.toString(what == Asking.KEEP ? line.keep() : line.reserve()));
            }));
        }
    }

    private void choose(boolean isFuel) {
        this.fuel = isFuel;
        turnTo(Page.PICK, "");
    }

    /** The three sides, and what the colony does besides filling the machine. */
    private void drawSwitches(GuiGraphicsExtractor g, MachineView view) {
        boolean manage = view.manage();
        int y = LIST_BOTTOM + 5;
        int width = (IN_W - 6) / 3;
        side(g, IN_X, y, width, "gui.nerocolonies.machine.side.input", TaggedMachine.Role.INPUT, view.inputFace(),
                manage && view.container());
        side(g, IN_X + width + 3, y, width, "gui.nerocolonies.machine.side.fuel", TaggedMachine.Role.FUEL,
                view.fuelFace(), manage && view.container());
        side(g, IN_X + 2 * (width + 3), y, width, "gui.nerocolonies.machine.side.output", TaggedMachine.Role.OUTPUT,
                view.outputFace(), manage && view.container() && view.output());
        y += BUTTON_H + 4;
        int half = (IN_W - 3) / 2;
        press(g, IN_X, y, half, Component.translatable(view.output() ? "gui.nerocolonies.machine.output.on"
                : "gui.nerocolonies.machine.output.off"), manage && view.container(),
                Component.translatable("gui.nerocolonies.machine.output.tip"),
                shift -> send(MachineIntentPayload.OP_OUTPUT, "", !view.output(), 0, 0));
        press(g, IN_X + half + 3, y, half, Component.translatable(!view.energy()
                ? "gui.nerocolonies.machine.power.none" : view.power() ? "gui.nerocolonies.machine.power.on"
                        : "gui.nerocolonies.machine.power.off"), manage && view.energy(),
                Component.translatable("gui.nerocolonies.machine.power.tip"),
                shift -> send(MachineIntentPayload.OP_POWER, "", !view.power(), 0, 0));
        y += BUTTON_H + 7;
        Component suggest = Component.translatable("gui.nerocolonies.machine.suggest");
        press(g, IN_X, y, half, suggest, manage && view.preset(),
                Component.translatable("gui.nerocolonies.machine.suggest.tip"),
                shift -> send(MachineIntentPayload.OP_SUGGEST, "", false, 0, 0));
        boolean sure = this.confirmTicks > 0;
        press(g, IN_X + half + 3, y, half, Component.translatable(sure ? "gui.nerocolonies.trade.sure"
                : "gui.nerocolonies.machine.untag"), manage,
                Component.translatable("gui.nerocolonies.machine.untag.tip"), shift -> {
                    if (this.confirmTicks > 0) {
                        send(MachineIntentPayload.OP_UNTAG, "", false, 0, 0);
                    } else {
                        this.confirmTicks = 60;
                    }
                });
    }

    private void side(GuiGraphicsExtractor g, int x, int y, int width, String key, TaggedMachine.Role role,
            String face, boolean enabled) {
        press(g, x, y, width, Component.translatable(key,
                Component.translatable("gui.nerocolonies.machine.face." + face)), enabled,
                Component.translatable("gui.nerocolonies.machine.side.tip"), shift -> {
                    int at = 0;
                    for (int i = 0; i < FACES.length; i++) {
                        at = FACES[i].equals(face) ? i : at;
                    }
                    send(MachineIntentPayload.OP_FACE,
                            FACES[(at + (shift ? FACES.length - 1 : 1)) % FACES.length], false, role.ordinal(), 0);
                });
    }

    private void drawFooter(GuiGraphicsExtractor g, MachineView view) {
        String message = ClientMachineView.message();
        if (!message.isEmpty()) {
            cut(g, Component.translatable(message), CARD_X + 2, CARD_BOTTOM + 5, CARD_RIGHT - CARD_X - 4,
                    ClientMachineView.messageGood() ? GOOD : BAD);
        } else if (!view.manage()) {
            cut(g, Component.translatable("gui.nerocolonies.machine.read_only"), CARD_X + 2, CARD_BOTTOM + 5,
                    CARD_RIGHT - CARD_X - 4, SUBTLE);
        }
    }

    // --- shared drawing -----------------------------------------------------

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

    private void icon(GuiGraphicsExtractor g, String target, int x, int y) {
        ItemStack stack = shown(target);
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

    /** The item a line is drawn with; a tag shows its items in turn. */
    private static ItemStack shown(String target) {
        if (!target.startsWith("#")) {
            Identifier id = Identifier.tryParse(target);
            return id == null ? ItemStack.EMPTY : stack(id);
        }
        Identifier id = Identifier.tryParse(target.substring(1));
        if (id == null) {
            return ItemStack.EMPTY;
        }
        TagKey<Item> tag = TagKey.create(Registries.ITEM, id);
        List<Item> items = new ArrayList<>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            items.add(holder.value());
        }
        return items.isEmpty() ? ItemStack.EMPTY
                : new ItemStack(items.get((int) (gaugeTick() / 30L % items.size())));
    }

    private static Component name(String target) {
        if (target.startsWith("#")) {
            return ClientNeedsHud.tagName(target);
        }
        ItemStack stack = shown(target);
        return stack.isEmpty() ? Component.literal(target) : stack.getHoverName();
    }

    // --- pages --------------------------------------------------------------

    private void back(GuiGraphicsExtractor g, int y) {
        Component text = Component.translatable("gui.nerocolonies.trade.back");
        press(g, IN_X, y, buttonWidth(text), text, true, null, shift -> turnTo(Page.LIST, ""));
    }

    private void drawNumber(GuiGraphicsExtractor g) {
        icon(g, this.target, IN_X, CARD_Y + 7);
        cut(g, name(this.target), IN_X + 20, CARD_Y + 5, IN_W - 20, ACCENT);
        cut(g, Component.translatable(this.asking == Asking.KEEP ? "gui.nerocolonies.machine.keep.ask"
                : "gui.nerocolonies.machine.reserve.ask"), IN_X + 20, CARD_Y + 16, IN_W - 20, TITLE);
        int count = STEPS.length;
        int width = (IN_W - (2 * count - 1) * 3) / (2 * count);
        for (int i = 0; i < 2 * count; i++) {
            int step = i < count ? -STEPS[count - 1 - i] : STEPS[i - count];
            press(g, IN_X + i * (width + 3), GRID_Y, width,
                    Component.literal(step < 0 ? Integer.toString(step) : "+" + step), true, null,
                    shift -> type(typed() + step));
        }
        wrappedLabel(g, Component.translatable(this.asking == Asking.KEEP ? "gui.nerocolonies.machine.keep.tip"
                : "gui.nerocolonies.machine.reserve.tip"), IN_X, GRID_Y + 20, IN_W, 5, SUBTLE);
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
        if (this.page == Page.NUMBER) {
            int value = (int) typed();
            if (this.asking == Asking.KEEP) {
                sendLine(this.target, this.fuel, value, this.reserve);
            } else {
                sendLine(this.target, this.fuel, this.keep, value);
            }
            turnTo(Page.LIST, "");
        } else if (this.page == Page.PICK && !this.found.isEmpty()) {
            pick(this.found.get(0));
        }
    }

    private void pick(ItemStack stack) {
        this.target = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        this.keep = 16;
        this.reserve = 0;
        this.asking = Asking.KEEP;
        turnTo(Page.NUMBER, "16");
    }

    /** The typed number, kept inside the question's bounds; anything but digits is passed over. */
    private long typed() {
        long max = this.asking == Asking.RESERVE ? TendingRules.MAX_RESERVE : TendingRules.MAX_KEEP;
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
        long max = this.asking == Asking.RESERVE ? TendingRules.MAX_RESERVE : TendingRules.MAX_KEEP;
        this.fieldText = Long.toString(Math.max(0L, Math.min(max, value)));
        if (this.field != null) {
            this.field.setValue(this.fieldText);
        }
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
        cut(g, Component.translatable(this.fuel ? "gui.nerocolonies.machine.pick.fuel"
                : "gui.nerocolonies.machine.pick.input"), IN_X, CARD_Y + 6, IN_W,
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
            this.scroll += turn * ROW_H;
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
