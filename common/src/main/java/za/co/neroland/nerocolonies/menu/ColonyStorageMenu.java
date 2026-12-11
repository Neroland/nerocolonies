package za.co.neroland.nerocolonies.menu;

import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerocolonies.block.entity.ColonyDepotBlockEntity;
import za.co.neroland.nerocolonies.registry.NeroColoniesMenus;

/**
 * The menu of a Colony Depot or Storage Crate. It opens like a chest: on the slots <em>this</em> box
 * adds to the colony's storage, three rows of nine for a crate or a depot, with arrows to look into
 * the colony's other boxes, the room its capacity modules add and anything left over in locked
 * slots ({@link StorageSections}).
 *
 * <h2>One stock, many boxes</h2>
 *
 * <p>The goods are still one shared stock per colony; each box is the run of slots it adds. The
 * section shown is a set of data slots the server owns and changes only through
 * {@link #clickMenuButton}; the client's grid is a plain {@value #GRID_SLOTS}-slot stand-in the
 * server's section is synced into. Slots past the section's size are switched off.
 *
 * <h2>Locked slots</h2>
 *
 * <p>Only the colony's first {@code usableSlots} are unlocked. The overflow sections show what is
 * still sitting beyond them (after a capacity module came out): it can be taken, never put back.
 */
public class ColonyStorageMenu extends AbstractContainerMenu {

    /** The most storage slots a colony can unlock (no fixed total since 1.2.0; a wire bound). */
    public static final int MAX_SLOTS = za.co.neroland.nerocolonies.colony.ColonyStores.MAX_STORAGE_SLOTS;

    public static final int COLUMNS = 9;
    public static final int ROWS = 3;
    public static final int GRID_SLOTS = COLUMNS * ROWS;

    /** {@link #clickMenuButton} ids. */
    public static final int BUTTON_PREVIOUS = 0;
    public static final int BUTTON_NEXT = 1;
    /** Back to the box that was opened. */
    public static final int BUTTON_HOME = 2;

    /** Layout constants shared with the screen so the two cannot drift. Chest-shaped, plus a fill row. */
    public static final int GRID_X = 8;
    public static final int GRID_Y = 18;
    public static final int STATUS_Y = GRID_Y + ROWS * 18 + 3;
    public static final int INVENTORY_X = 8;
    public static final int INVENTORY_Y = STATUS_Y + 25;
    public static final int HOTBAR_Y = INVENTORY_Y + 58;

    private final ContainerData data;
    private final Container stillValidHost;

    /** Server-owned section state, synced as data slots. */
    private final DataSlot section = DataSlot.standalone();
    private final DataSlot sectionCount = DataSlot.standalone();
    private final DataSlot offset = DataSlot.standalone();
    private final DataSlot size = DataSlot.standalone();
    private final DataSlot kind = DataSlot.standalone();
    private final DataSlot number = DataSlot.standalone();
    private final DataSlot home = DataSlot.standalone();

    /** The colony's current boxes, server side only; {@code null} on the client. */
    @Nullable
    private final Supplier<StorageSections.Layout> layouts;

    /** Client-side factory: an empty stand-in the server's section is synced into. */
    public ColonyStorageMenu(int id, Inventory playerInventory) {
        this(id, playerInventory, new SimpleContainer(GRID_SLOTS),
                new SimpleContainerData(ColonyDepotBlockEntity.DATA_SIZE), null);
    }

    /**
     * Server-side menu onto a colony's storage.
     *
     * @param layouts the colony's sections as they stand now, asked again whenever the menu syncs
     */
    public ColonyStorageMenu(int id, Inventory playerInventory, Container container, ContainerData data,
            @Nullable Supplier<StorageSections.Layout> layouts) {
        super(NeroColoniesMenus.COLONY_STORAGE.get(), id);
        this.data = data;
        this.stillValidHost = container;
        this.layouts = layouts;
        Container grid = layouts != null ? new SectionView(container) : container;

        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                //? if >=26.4 {
                this.addSlot(new Slot(grid, row * COLUMNS + col,
                        GRID_X + col * 18, GRID_Y + row * 18, Slot.Section.CONTAINER) {
                //?} else {
                /*this.addSlot(new Slot(grid, row * COLUMNS + col,
                        GRID_X + col * 18, GRID_Y + row * 18) {
                *///?}
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        // The section and the unlocked count are data slots, so this answers the same
                        // on both sides. Asking the container alone would not: the client's stand-in
                        // accepts everything.
                        return this.getContainerSlot() < openSlots()
                                && grid.canPlaceItem(this.getContainerSlot(), stack);
                    }

                    @Override
                    public boolean isActive() {
                        return this.getContainerSlot() < sectionSize();
                    }
                });
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                //? if >=26.4 {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9,
                        INVENTORY_X + col * 18, INVENTORY_Y + row * 18, Slot.Section.INVENTORY));
                //?} else {
                /*this.addSlot(new Slot(playerInventory, col + row * 9 + 9,
                        INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
                *///?}
            }
        }
        for (int col = 0; col < 9; col++) {
            //? if >=26.4 {
            this.addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, HOTBAR_Y, Slot.Section.HOTBAR));
            //?} else {
            /*this.addSlot(new Slot(playerInventory, col, INVENTORY_X + col * 18, HOTBAR_Y));
            *///?}
        }
        this.addDataSlots(data);
        this.addDataSlot(this.section);
        this.addDataSlot(this.sectionCount);
        this.addDataSlot(this.offset);
        this.addDataSlot(this.size);
        this.addDataSlot(this.kind);
        this.addDataSlot(this.number);
        this.addDataSlot(this.home);
        if (layouts != null) {
            StorageSections.Layout layout = layouts.get();
            this.section.set(layout.home());
            apply(layout);
        }
    }

    /** Re-reads the colony's boxes (one may have been placed or broken) and keeps the section in range. */
    private void apply(StorageSections.Layout layout) {
        int count = layout.sections().size();
        int index = Math.max(0, Math.min(this.section.get(), count - 1));
        StorageSections.Section shown = layout.get(index);
        this.section.set(index);
        this.sectionCount.set(count);
        this.offset.set(shown.offset());
        this.size.set(shown.size());
        this.kind.set(shown.kind());
        this.number.set(shown.number());
        this.home.set(layout.home());
    }

    /** The colony-storage index a grid slot shows. */
    public int absolute(int gridSlot) {
        return Math.max(0, this.offset.get()) + gridSlot;
    }

    /** The section shown, 0-based. */
    public int section() {
        return Math.max(0, Math.min(this.section.get(), sectionCount() - 1));
    }

    /** How many sections there are, at least one. */
    public int sectionCount() {
        return Math.max(1, this.sectionCount.get());
    }

    /** Slots the section shows (the rest of the grid is switched off). */
    public int sectionSize() {
        return Math.max(0, Math.min(this.size.get(), GRID_SLOTS));
    }

    /** {@link StorageSections} kind of the section shown. */
    public int kind() {
        return this.kind.get();
    }

    /** The section's number among sections of its kind, from 1. */
    public int number() {
        return Math.max(1, this.number.get());
    }

    /** Whether the section shown is the box that was opened. */
    public boolean atHome() {
        return section() == this.home.get()
                && (kind() == StorageSections.KIND_CRATE || kind() == StorageSections.KIND_DEPOT);
    }

    /** Grid slots that take items: the section's unlocked part (none in an overflow section). */
    public int openSlots() {
        if (kind() == StorageSections.KIND_OVERFLOW) {
            return 0;
        }
        return Math.max(0, Math.min(sectionSize(), usableSlots() - absolute(0)));
    }

    /** How many of the storage slots this colony has unlocked. */
    public int usableSlots() {
        return Math.max(0, Math.min(this.data.get(ColonyDepotBlockEntity.DATA_USABLE_SLOTS), MAX_SLOTS));
    }

    /** How many of the unlocked slots hold something. */
    public int usedSlots() {
        return Math.max(0, Math.min(this.data.get(ColonyDepotBlockEntity.DATA_USED_SLOTS), usableSlots()));
    }

    /** Whether the box stands inside a colony (or outpost) claim at all. */
    public boolean bound() {
        return this.data.get(ColonyDepotBlockEntity.DATA_BOUND) != 0;
    }

    // --- vanilla plumbing ---------------------------------------------------

    @Override
    public void broadcastChanges() {
        if (this.layouts != null) {
            apply(this.layouts.get());
        }
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (this.layouts == null) {
            return false;
        }
        StorageSections.Layout layout = this.layouts.get();
        int current = Math.max(0, Math.min(this.section.get(), layout.sections().size() - 1));
        int last = layout.sections().size() - 1;
        int next = switch (id) {
            case BUTTON_PREVIOUS -> Math.max(0, current - 1);
            case BUTTON_NEXT -> Math.min(last, current + 1);
            case BUTTON_HOME -> layout.home();
            default -> current;
        };
        if (next == current) {
            return false;
        }
        this.section.set(next);
        apply(layout);
        this.broadcastChanges();
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.stillValidHost.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            int invStart = GRID_SLOTS;
            int invEnd = invStart + 36;
            if (index < invStart) {
                if (!this.moveItemStackTo(stack, invStart, invEnd, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(stack, 0, openSlots(), false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    /** The section of the colony-storage window being shown. Server side only. */
    private final class SectionView implements Container {

        private final Container backing;

        SectionView(Container backing) {
            this.backing = backing;
        }

        private int map(int slot) {
            return absolute(slot);
        }

        private boolean valid(int slot) {
            return slot >= 0 && slot < sectionSize() && map(slot) < this.backing.getContainerSize();
        }

        @Override
        public int getContainerSize() {
            return GRID_SLOTS;
        }

        @Override
        public boolean isEmpty() {
            for (int slot = 0; slot < GRID_SLOTS; slot++) {
                if (!getItem(slot).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            return valid(slot) ? this.backing.getItem(map(slot)) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            return valid(slot) ? this.backing.removeItem(map(slot), amount) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return valid(slot) ? this.backing.removeItemNoUpdate(map(slot)) : ItemStack.EMPTY;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (valid(slot)) {
                this.backing.setItem(map(slot), stack);
            }
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return valid(slot) && this.backing.canPlaceItem(map(slot), stack);
        }

        @Override
        public void setChanged() {
            this.backing.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return this.backing.stillValid(player);
        }

        @Override
        public void clearContent() {
            // Never: the goods are the colony's.
        }
    }
}
