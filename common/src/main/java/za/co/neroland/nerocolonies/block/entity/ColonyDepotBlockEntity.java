package za.co.neroland.nerocolonies.block.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.machine.AbstractMachineBlockEntity;
import za.co.neroland.nerolandcore.sideconfig.Channel;
import za.co.neroland.nerolandcore.sideconfig.RelativeFace;
import za.co.neroland.nerolandcore.sideconfig.SideConfig;
import za.co.neroland.nerolandcore.sideconfig.SideMode;
import za.co.neroland.nerolandcore.sideconfig.SidePreset;
import za.co.neroland.nerolandcore.sideconfig.SlotGroup;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyContainer;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.ColonyStorage;
import za.co.neroland.nerocolonies.colony.ColonyStorageBlocks;
import za.co.neroland.nerocolonies.colony.ColonyStores;
import za.co.neroland.nerocolonies.colony.Outpost;
import za.co.neroland.nerocolonies.colony.SlotRanges;
import za.co.neroland.nerocolonies.item.ColonyUpgradeItem;
import za.co.neroland.nerocolonies.menu.ColonyStorageMenu;
import za.co.neroland.nerocolonies.menu.StorageSections;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlockEntities;

/**
 * A colony depot: a door onto the colony's shared storage.
 *
 * <h2>One stock, kept in boxes</h2>
 *
 * <p>Every depot (and every Storage Crate, which is this block entity with more room) in a claim
 * shows the <b>same goods</b> — there is one stock per colony, in {@link ColonyStores}, and this block
 * entity is a window onto it rather than an inventory of its own. What each box adds is
 * <em>capacity</em>: a depot holds {@value ColonyStorageBlocks#DEPOT_SLOTS} slots, a crate
 * {@value ColonyStorageBlocks#CRATE_SLOTS}, recorded in {@link ColonyStorageBlocks}.
 *
 * <p>Breaking one packs the colony's goods into the boxes that remain and drops only what no longer
 * fits (everything, when it was the last box); see {@code ColonyDepotBlock#playerWillDestroy} and
 * {@link ColonyStorageBlocks#prune}. A box saves nothing of its own: its binding is derived from the
 * claim.
 *
 * <h2>Automation</h2>
 *
 * <p>Because the window is an ordinary {@code Container}, the loader capability registrations already
 * wrap it: pipes, hoppers, AE2 and Create insert and extract through the standard item capability
 * with no NeroColonies-specific API. A depot is the natural place to plumb a colony into a wider
 * logistics network.
 */
public class ColonyDepotBlockEntity extends AbstractMachineBlockEntity
        implements WorldlyContainer, MenuProvider {

    /** A depot has no modules of its own and burns no power; both are colony-wide concerns. */
    public static final int UPGRADE_SLOTS = 0;

    /**
     * The side config's stand-in for the whole storage window. Colony storage has no fixed size
     * (since 1.2.0), so the item groups name only this slot and the face methods below widen a face
     * that exposes it to every current slot.
     */
    private static final int WINDOW_SLOT = 0;

    /** How often the depot re-resolves which claim it stands in, in ticks. */
    private static final int COLONY_LOOKUP_INTERVAL_TICKS = 200;

    public static final int DATA_USABLE_SLOTS = 0;
    public static final int DATA_BOUND = 1;
    /**
     * Unlocked slots that hold something (since 1.0.0; at most {@link ColonyStores#MAX_STORAGE_SLOTS},
     * so it fits a 16-bit slot).
     */
    public static final int DATA_USED_SLOTS = 2;
    public static final int DATA_SIZE = 3;

    @Nullable
    private UUID colonyId;

    private int lookupCountdown;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case DATA_USABLE_SLOTS -> ColonyDepotBlockEntity.this.usableSlots();
                case DATA_BOUND -> ColonyDepotBlockEntity.this.colonyId == null ? 0 : 1;
                case DATA_USED_SLOTS -> ColonyDepotBlockEntity.this.usedSlots();
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // Server-authoritative.
        }

        @Override
        public int getCount() {
            return DATA_SIZE;
        }
    };

    public ColonyDepotBlockEntity(BlockPos pos, BlockState state) {
        this(NeroColoniesBlockEntities.COLONY_DEPOT.get(), pos, state);
    }

    @SuppressWarnings("this-escape") // idiomatic Minecraft block-entity wiring
    protected ColonyDepotBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 0, 0, UPGRADE_SLOTS, ColonyUpgradeItem.CLASSIFIER);
        installSideConfig(buildSideConfig()).withItems(() -> this);
    }

    /** Whether this box is a Storage Crate (more room) rather than a depot. */
    public boolean isCrate() {
        return false;
    }

    /** Items in and out on every face: a depot is a logistics port, and gating it would be a trap. */
    private static SideConfig buildSideConfig() {
        SideConfig config = SideConfig.builder()
                .channel(Channel.ITEM, SlotGroup.of(SlotGroup.INPUT, WINDOW_SLOT),
                        SlotGroup.of(SlotGroup.OUTPUT, WINDOW_SLOT))
                // An energy channel with every face disabled. A depot burns nothing, but the machine
                // base pre-wires an energy view into the side config, and a channel that is declared
                // and switched off is a clearer answer to "may I connect a cable here?" than one that
                // was never declared at all.
                .channel(Channel.ENERGY)
                .defaultPreset(SidePreset.STORAGE)
                .build();
        for (RelativeFace face : RelativeFace.VALUES) {
            config.setMode(Channel.ITEM, face, SideMode.IO);
            config.setMode(Channel.ENERGY, face, SideMode.DISABLED);
        }
        return config;
    }

    // --- colony binding -----------------------------------------------------

    @Nullable
    public UUID colonyId() {
        return this.colonyId;
    }

    public ContainerData containerData() {
        return this.data;
    }

    /** How many of the backing slots this colony has unlocked (0 while unbound or with no box). */
    public int usableSlots() {
        ColonyContainer view = view();
        return view == null ? 0 : view.usableSlots();
    }

    /** How many of the unlocked slots hold something (0 while unbound). */
    public int usedSlots() {
        ColonyContainer view = view();
        if (view == null) {
            return 0;
        }
        int usable = view.usableSlots();
        // Read the list once: the menu asks for this every tick and storage can be thousands of slots.
        List<ItemStack> items = ColonyStores.get(this.level.getServer()).store(this.colonyId).storage();
        int used = 0;
        for (int slot = 0; slot < usable && slot < items.size(); slot++) {
            if (!items.get(slot).isEmpty()) {
                used++;
            }
        }
        return used;
    }

    /** The colony-storage window, or {@code null} while the depot stands on unclaimed ground. */
    @Nullable
    private ColonyContainer view() {
        if (this.colonyId == null || this.level == null || this.level.getServer() == null) {
            return null;
        }
        UUID id = this.colonyId;
        return ColonyStorage.container(this.level.getServer(), id, () -> capacityModulesOf(id));
    }

    /** The capacity-module count of this colony's beacon, read live so an upgrade applies at once. */
    private int capacityModulesOf(UUID id) {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return 0;
        }
        Colony colony = ColonyState.get(serverLevel.getServer()).colony(id);
        if (colony == null) {
            return 0;
        }
        ServerLevel home = serverLevel.getServer().getLevel(colony.dimension());
        return home != null && home.isLoaded(colony.beaconPos())
                && home.getBlockEntity(colony.beaconPos()) instanceof ColonyBeaconBlockEntity beacon
                ? beacon.capacityModules()
                : 0;
    }

    // --- tick ---------------------------------------------------------------

    @Override
    protected void serverTick(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (--this.lookupCountdown <= 0) {
            this.lookupCountdown = COLONY_LOOKUP_INTERVAL_TICKS;
            ColonyState colonies = ColonyState.get(serverLevel.getServer());
            Colony colony = colonies.colonyAt(serverLevel.dimension(), pos);
            if (colony != null) {
                this.colonyId = colony.colonyId();
            } else {
                Outpost outpost = colonies.outpostAt(serverLevel.dimension(), pos);
                this.colonyId = outpost != null && colonies.colony(outpost.parentColonyId()) != null
                        ? outpost.parentColonyId()
                        : null;
            }
            // Keep the colony's record of where its goods are kept in step with the claim.
            ColonyStorageBlocks boxes = ColonyStorageBlocks.get(serverLevel.getServer());
            if (this.colonyId != null) {
                boxes.register(this.colonyId, serverLevel.dimension(), pos, isCrate());
            } else {
                boxes.unregister(serverLevel.dimension(), pos);
            }
        }
    }

    // --- removal ------------------------------------------------------------

    //? if >=1.21.5 {
    /**
     * Drops nothing. Since 1.21.5 vanilla's default drops a container block entity's contents when the
     * block goes, and this box's "contents" are the whole colony stock seen through it, so that default
     * emptied every crate and depot onto the floor. The goods are already handled: a player break packs
     * them into the boxes that remain and drops only the overflow ({@code ColonyDepotBlock
     * #playerWillDestroy}); any other removal is settled the same way by {@link ColonyStorageBlocks#prune}.
     * Deliberately no {@code super} call: the default does nothing else.
     */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
    }
    //?}

    // --- menu ---------------------------------------------------------------

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.nerocolonies.colony_depot");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ColonyStorageMenu(containerId, playerInventory, this, this.data, this::sections);
    }

    /**
     * The colony's storage cut into its boxes, with this one marked, so the menu opens on this box
     * like a chest and can page through the others.
     */
    private StorageSections.Layout sections() {
        ColonyContainer view = view();
        if (view == null || this.level == null || this.level.getServer() == null) {
            return StorageSections.plan(List.of(), -1, 0, 0, 0);
        }
        List<ColonyStorageBlocks.Box> boxes = ColonyStorageBlocks.get(this.level.getServer()).boxes(this.colonyId);
        List<Boolean> crates = new ArrayList<>(boxes.size());
        int here = -1;
        for (int i = 0; i < boxes.size(); i++) {
            ColonyStorageBlocks.Box box = boxes.get(i);
            crates.add(box.crate());
            if (box.dimension().equals(this.level.dimension()) && box.pos().equals(this.worldPosition)) {
                here = i;
            }
        }
        int occupied = 0;
        for (int slot = view.getContainerSize() - 1; slot >= 0; slot--) {
            if (!view.getItem(slot).isEmpty()) {
                occupied = slot + 1;
                break;
            }
        }
        return StorageSections.plan(crates, here, view.usableSlots(), occupied, view.getContainerSize());
    }

    // --- container (a window onto colony storage) ---------------------------

    /** The colony's whole storage window (0 while unbound); it grows as the colony places boxes. */
    @Override
    public int getContainerSize() {
        ColonyContainer view = view();
        return view == null ? 0 : view.getContainerSize();
    }

    @Override
    public boolean isEmpty() {
        ColonyContainer view = view();
        return view == null || view.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        ColonyContainer view = view();
        return view == null ? ItemStack.EMPTY : view.getItem(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ColonyContainer view = view();
        return view == null ? ItemStack.EMPTY : view.removeItem(slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ColonyContainer view = view();
        return view == null ? ItemStack.EMPTY : view.removeItemNoUpdate(slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        ColonyContainer view = view();
        if (view != null) {
            view.setItem(slot, stack);
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        ColonyContainer view = view();
        return view != null && view.canPlaceItem(slot, stack);
    }

    @Override
    public boolean stillValid(Player player) {
        return net.minecraft.world.Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        // Deliberately a no-op: the goods are the colony's, not this block's, and vanilla calls this
        // on block removal. A depot must never be able to empty a colony by being broken.
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        if (this.sideConfig == null || this.sideConfig.itemSlotsForFace(side).length == 0) {
            return new int[0];
        }
        return SlotRanges.of(0, getContainerSize());
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return side != null && this.sideConfig != null
                && this.sideConfig.canInsertItem(WINDOW_SLOT, side) && canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return this.sideConfig != null && slot >= 0 && slot < getContainerSize()
                && this.sideConfig.canExtractItem(WINDOW_SLOT, side);
    }

    // --- persistence --------------------------------------------------------

    //? if >=1.21.6 {
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
    //?} else {
    /*@Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ValueInput input = ValueInput.of(tag, registries);
    *///?}
        // Binding is derived from the claim, never stored.
        this.colonyId = null;
        this.lookupCountdown = 0;
    }
}
