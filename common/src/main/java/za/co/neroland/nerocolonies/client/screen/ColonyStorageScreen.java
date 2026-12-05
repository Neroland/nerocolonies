package za.co.neroland.nerocolonies.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=1.21.9 {
import net.minecraft.client.input.MouseButtonEvent;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import za.co.neroland.nerocolonies.menu.ColonyStorageMenu;
import za.co.neroland.nerocolonies.menu.StorageSections;

/**
 * The screen of a Colony Depot or Storage Crate. It looks and opens like a chest: the slots of the box
 * you opened, three rows of nine for a crate or a depot, with arrows in the title band to look into
 * the colony's other boxes, the room its capacity modules add, and anything left over in locked slots.
 * Clicking the "2 / 6" label goes back to the box you opened. The row under the slots shows how full
 * the colony's storage is as a whole.
 */
public class ColonyStorageScreen extends NeroColoniesScreen<ColonyStorageMenu> {

    private static final int ACCENT = 0xFFD9A64F; // depot amber
    private static final int WIDTH = 176;
    private static final int HEIGHT = ColonyStorageMenu.HOTBAR_Y + 24;

    private static final int CONTENT_X = 8;
    private static final int CONTENT_WIDTH = WIDTH - 2 * CONTENT_X;

    /** Wash drawn over a slot that takes nothing: locked, or over capacity. */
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
        // Only the rows this section has: a crate or depot is three, a module or overflow page may be fewer.
        int size = this.menu.sectionSize();
        int rows = Math.max(1, Math.min(ColonyStorageMenu.ROWS,
                (size + ColonyStorageMenu.COLUMNS - 1) / ColonyStorageMenu.COLUMNS));
        int columns = rows == 1 ? Math.max(1, size) : ColonyStorageMenu.COLUMNS;
        slotTray(g, ColonyStorageMenu.GRID_X, ColonyStorageMenu.GRID_Y, columns, rows);
        playerInventoryTray(g, ColonyStorageMenu.INVENTORY_X, ColonyStorageMenu.INVENTORY_Y,
                ColonyStorageMenu.HOTBAR_Y);
    }

    @Override
    protected int titleWidth() {
        // Leave the title band's right end to the pager when there is one.
        return pager() ? PREVIOUS_X - 4 - this.titleLabelX : super.titleWidth();
    }

    private boolean pager() {
        return this.menu.bound() && this.menu.sectionCount() > 1;
    }

    /** "Storage Crate 2", "Colony Depot 1 (this one)", "Beacon modules 1", "Over capacity 1". */
    @Override
    protected Component titleText() {
        if (!this.menu.bound() || this.menu.usableSlots() == 0 && this.menu.kind() != StorageSections.KIND_OVERFLOW) {
            return this.title;
        }
        String key = switch (this.menu.kind()) {
            case StorageSections.KIND_DEPOT -> "gui.nerocolonies.depot.section.depot";
            case StorageSections.KIND_MODULES -> "gui.nerocolonies.depot.section.modules";
            case StorageSections.KIND_OVERFLOW -> "gui.nerocolonies.depot.section.overflow";
            default -> "gui.nerocolonies.depot.section.crate";
        };
        Component name = Component.translatable(key, this.menu.number());
        return this.menu.atHome() ? Component.translatable("gui.nerocolonies.depot.section.this", name) : name;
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
        if (pager()) {
            int page = this.menu.section();
            int pages = this.menu.sectionCount();
            button(g, PREVIOUS_X, BUTTON_Y, PAGE_BUTTON_WIDTH, PAGE_BUTTON_HEIGHT,
                    Component.literal("<"), page > 0);
            boolean away = !this.menu.atHome();
            boolean overLabel = within(this.hoverX, this.hoverY, PAGE_LABEL_X, BUTTON_Y, PAGE_LABEL_WIDTH,
                    PAGE_BUTTON_HEIGHT);
            clampedCentered(g, Component.translatable("gui.nerocolonies.depot.page", page + 1, pages),
                    PAGE_LABEL_X, PAGE_LABEL_WIDTH, this.titleLabelY, away && overLabel ? this.accent : SUBTLE);
            button(g, NEXT_X, BUTTON_Y, PAGE_BUTTON_WIDTH, PAGE_BUTTON_HEIGHT,
                    Component.literal(">"), page < pages - 1);
            gaugeTip(PAGE_LABEL_X, BUTTON_Y, PAGE_LABEL_WIDTH, PAGE_BUTTON_HEIGHT, lines -> lines.add(
                    Component.translatable(away ? "gui.nerocolonies.depot.section.home_tip"
                            : "gui.nerocolonies.depot.section.pager_tip")));
        }

        int open = this.menu.openSlots();
        for (int slot = open; slot < this.menu.sectionSize(); slot++) {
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
        if (pager() && this.minecraft != null && this.minecraft.gameMode != null) {
            int button = -1;
            if (within(localX, localY, PREVIOUS_X, BUTTON_Y, PAGE_BUTTON_WIDTH, PAGE_BUTTON_HEIGHT)) {
                button = ColonyStorageMenu.BUTTON_PREVIOUS;
            } else if (within(localX, localY, NEXT_X, BUTTON_Y, PAGE_BUTTON_WIDTH, PAGE_BUTTON_HEIGHT)) {
                button = ColonyStorageMenu.BUTTON_NEXT;
            } else if (!this.menu.atHome()
                    && within(localX, localY, PAGE_LABEL_X, BUTTON_Y, PAGE_LABEL_WIDTH, PAGE_BUTTON_HEIGHT)) {
                button = ColonyStorageMenu.BUTTON_HOME;
            }
            if (button >= 0) {
                // The server owns the section; this only asks it to turn.
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, button);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
