package za.co.neroland.nerocolonies.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=1.21.9 {
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import za.co.neroland.nerocolonies.menu.ColonyStorageMenu;

/**
 * The screen of a Colony Depot or Storage Crate: one page of the colony's shared stock, with the slots
 * it has not unlocked greyed out, and page buttons when the stock runs to more than one page.
 *
 * <p>Greying rather than hiding is the point — a locked slot is a visible reason to build a capacity
 * module, and a storage window whose shape changed when a module was swapped would be disorienting.
 * That only works if the slots have frames in the first place, which is what the shared base class's
 * wells are for; the lock wash goes on top of them in the foreground pass.
 */
public class ColonyStorageScreen extends NeroColoniesScreen<ColonyStorageMenu> {

    private static final int ACCENT = 0xFFD9A64F; // depot amber
    private static final int WIDTH = 176;
    private static final int HEIGHT = 236;

    private static final int CONTENT_X = 8;
    private static final int CONTENT_WIDTH = WIDTH - 2 * CONTENT_X;

    /** Wash drawn over a slot the colony has not unlocked. */
    private static final int LOCKED = 0xC00E1520;

    /** The pager, right-aligned in the title band so the status row below has the full width. */
    private static final int PAGE_BUTTON_WIDTH = 12;
    private static final int PAGE_BUTTON_HEIGHT = 10;
    private static final int PAGE_LABEL_WIDTH = 34;
    private static final int NEXT_X = WIDTH - CONTENT_X - PAGE_BUTTON_WIDTH;
    private static final int PAGE_LABEL_X = NEXT_X - 2 - PAGE_LABEL_WIDTH;
    private static final int PREVIOUS_X = PAGE_LABEL_X - 2 - PAGE_BUTTON_WIDTH;
    private static final int BUTTON_Y = 3;

    /** The fill meter on the status row: a slim bar between the count and the right edge. */
    private static final int METER_GAP = 6;
    private static final int METER_HEIGHT = 4;

    /** Fill at which the meter turns amber, in percent. Full is red. */
    private static final int NEARLY_FULL_PERCENT = 90;

    public ColonyStorageScreen(ColonyStorageMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, ACCENT, WIDTH, HEIGHT);
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = ColonyStorageMenu.INVENTORY_X;
        this.inventoryLabelY = ColonyStorageMenu.INVENTORY_Y - 11;
    }

    @Override
    protected void paintTrays(GuiGraphicsExtractor g) {
        slotTray(g, ColonyStorageMenu.GRID_X, ColonyStorageMenu.GRID_Y,
                ColonyStorageMenu.COLUMNS, ColonyStorageMenu.ROWS);
        playerInventoryTray(g, ColonyStorageMenu.INVENTORY_X, ColonyStorageMenu.INVENTORY_Y,
                ColonyStorageMenu.HOTBAR_Y);
    }

    @Override
    protected int titleWidth() {
        // Leave the title band's right end to the pager when there is one.
        return this.menu.bound() && this.menu.pageCount() > 1
                ? PREVIOUS_X - 4 - this.titleLabelX
                : super.titleWidth();
    }

    @Override
    protected void extractForeground(GuiGraphicsExtractor g) {
        // The status row says one thing: off a claim, that; with no storage, how to get some;
        // otherwise how full the colony's storage is, as a count and a meter. The unlocked total and
        // how to raise it are in the hover, not squeezed onto the row.
        if (!this.menu.bound()) {
            wrappedLabel(g, Component.translatable("gui.nerocolonies.depot.unclaimed"),
                    CONTENT_X, ColonyStorageMenu.STATUS_Y, CONTENT_WIDTH, 1, BAD);
        } else if (this.menu.usableSlots() == 0) {
            clampedLabel(g, Component.translatable("gui.nerocolonies.depot.no_storage"),
                    CONTENT_X, ColonyStorageMenu.STATUS_Y, CONTENT_WIDTH, WARN);
        } else {
            drawFill(g);
        }
        if (this.menu.bound() && this.menu.pageCount() > 1) {
            int page = this.menu.page();
            int pages = this.menu.pageCount();
            button(g, PREVIOUS_X, BUTTON_Y, PAGE_BUTTON_WIDTH, PAGE_BUTTON_HEIGHT,
                    Component.literal("<"), page > 0);
            clampedCentered(g, Component.translatable("gui.nerocolonies.depot.page", page + 1, pages),
                    PAGE_LABEL_X, PAGE_LABEL_WIDTH, this.titleLabelY, SUBTLE);
            button(g, NEXT_X, BUTTON_Y, PAGE_BUTTON_WIDTH, PAGE_BUTTON_HEIGHT,
                    Component.literal(">"), page < pages - 1);
        }

        int usable = this.menu.usableSlots();
        for (int slot = 0; slot < ColonyStorageMenu.PAGE_SLOTS; slot++) {
            if (this.menu.absolute(slot) < usable) {
                continue;
            }
            int col = slot % ColonyStorageMenu.COLUMNS;
            int row = slot / ColonyStorageMenu.COLUMNS;
            int x = this.leftPos + ColonyStorageMenu.GRID_X + col * 18 - 1;
            int y = this.topPos + ColonyStorageMenu.GRID_Y + row * 18 - 1;
            g.fill(x, y, x + 18, y + 18, LOCKED);
        }
    }

    /** "143 / 270 slots used" and a meter that fills with it; the hover gives the rest. */
    private void drawFill(GuiGraphicsExtractor g) {
        int used = this.menu.usedSlots();
        int usable = this.menu.usableSlots();
        int percent = usable <= 0 ? 0 : Math.round(used * 100.0F / usable);
        int colour = used >= usable ? BAD : percent >= NEARLY_FULL_PERCENT ? WARN : this.accent;
        Component count = Component.translatable("gui.nerocolonies.depot.used", used, usable);
        String shown = clamp(count.getString(), CONTENT_WIDTH / 2);
        int countWidth = this.font.width(shown);
        label(g, Component.literal(shown), CONTENT_X, ColonyStorageMenu.STATUS_Y,
                used >= usable ? BAD : TITLE);
        int meterX = CONTENT_X + countWidth + METER_GAP;
        int meterWidth = CONTENT_X + CONTENT_WIDTH - meterX;
        int meterY = ColonyStorageMenu.STATUS_Y + 2;
        if (meterWidth > 8) {
            hGauge(g, meterX, meterY, meterWidth, METER_HEIGHT, frac(used, usable), colour);
        }
        gaugeTip(CONTENT_X, ColonyStorageMenu.STATUS_Y - 1, CONTENT_WIDTH, LINE, lines -> {
            lines.add(Component.translatable("gui.nerocolonies.depot.tip.used", used, usable, percent));
            lines.add(Component.translatable("gui.nerocolonies.depot.tip.unlocked", usable,
                    ColonyStorageMenu.SLOTS));
            lines.add(Component.translatable(usable < ColonyStorageMenu.SLOTS
                    ? "gui.nerocolonies.depot.tip.more" : "gui.nerocolonies.depot.tip.max"));
        });
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double localX = event.x() - this.leftPos;
        double localY = event.y() - this.topPos;
        if (this.menu.bound() && this.menu.pageCount() > 1 && this.minecraft != null
                && this.minecraft.gameMode != null) {
            int button = -1;
            if (within(localX, localY, PREVIOUS_X, BUTTON_Y, PAGE_BUTTON_WIDTH, PAGE_BUTTON_HEIGHT)) {
                button = ColonyStorageMenu.BUTTON_PREVIOUS;
            } else if (within(localX, localY, NEXT_X, BUTTON_Y, PAGE_BUTTON_WIDTH, PAGE_BUTTON_HEIGHT)) {
                button = ColonyStorageMenu.BUTTON_NEXT;
            }
            if (button >= 0) {
                // The server owns the page; this only asks it to turn.
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, button);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
