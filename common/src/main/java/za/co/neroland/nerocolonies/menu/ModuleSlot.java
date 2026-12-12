package za.co.neroland.nerocolonies.menu;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerolandcore.upgrade.HintedSlot;
import za.co.neroland.nerolandcore.upgrade.UpgradeHints;
import za.co.neroland.nerolandcore.upgrade.UpgradeType;

/**
 * An upgrade-module slot in a NeroColonies menu. It takes what its container's {@code canPlaceItem}
 * allows and, while empty, tells a hovering player which Neroland Core modules the block puts to use
 * (Core's {@link HintedSlot}; the client draws the lines).
 *
 * <p>The hint is fixed text built from translation keys, so it is safe on a dedicated server and
 * carries nothing about any player.
 */
public final class ModuleSlot extends Slot implements HintedSlot {

    /** Colony beacon: every module type is shared colony-wide. */
    public static final List<Component> BEACON_HINT = UpgradeHints.forTypes(
            UpgradeType.SPEED, UpgradeType.EFFICIENCY, UpgradeType.RANGE, UpgradeType.CAPACITY);
    /** Job station: craft speed and energy per craft. */
    public static final List<Component> JOB_STATION_HINT = UpgradeHints.forTypes(
            UpgradeType.SPEED, UpgradeType.EFFICIENCY);
    /** Colony oxygen generator: throughput and energy. */
    public static final List<Component> OXYGEN_GENERATOR_HINT = UpgradeHints.forTypes(
            UpgradeType.SPEED, UpgradeType.EFFICIENCY);
    /** Outpost beacon: claim reach only. */
    public static final List<Component> OUTPOST_HINT = UpgradeHints.forTypes(UpgradeType.RANGE);

    private final Container target;
    private final List<Component> hint;

    public ModuleSlot(Container container, int index, int x, int y, List<Component> hint) {
        //? if >=26.4 {
        super(container, index, x, y, Slot.Section.CONTAINER);
        //?} else {
        /*super(container, index, x, y);
        *///?}
        this.target = container;
        this.hint = hint;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return this.target.canPlaceItem(this.getContainerSlot(), stack);
    }

    @Override
    public List<Component> slotHint() {
        return this.hint;
    }
}
