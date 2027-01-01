package za.co.neroland.nerocolonies.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.machines.MachineDesk;
import za.co.neroland.nerocolonies.colony.machines.MachineView;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachine;
import za.co.neroland.nerocolonies.network.MachineViewPayload;
import za.co.neroland.nerocolonies.platform.Services;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.registry.NeroColoniesMenus;

/**
 * The settings of a tagged machine (since 1.14.0). It has no slots: it only says what the colony does with the
 * machine. The server sends the viewer a {@link MachineViewPayload} once a second and after every change.
 */
public class MachineTagMenu extends AbstractContainerMenu {

    private static final int VIEW_TICKS = 20;
    private static final int ACTIONS_PER_SECOND = 10;
    private static final double REACH = 8.0D;

    @Nullable
    private final ServerPlayer viewer;
    @Nullable
    private final ServerLevel level;
    @Nullable
    private final BlockPos pos;

    private int ticks;
    private int actions;
    private boolean over;

    /** Client side: everything shown comes from the view payload. */
    public MachineTagMenu(int id, Inventory playerInventory) {
        this(id, null, null, null);
    }

    private MachineTagMenu(int id, @Nullable ServerPlayer viewer, @Nullable ServerLevel level,
            @Nullable BlockPos pos) {
        super(NeroColoniesMenus.MACHINE_TAG.get(), id);
        this.viewer = viewer;
        this.level = level;
        this.pos = pos;
    }

    /** Opens the settings of the tagged machine at {@code pos}. {@link MachineDesk} has checked the player. */
    public static void open(ServerPlayer player, BlockPos pos, String message) {
        ServerLevel level = VersionCompat.level(player);
        BlockPos at = pos.immutable();
        MenuOpener.open(player, new SimpleMenuProvider(
                (id, inventory, user) -> new MachineTagMenu(id, player, level, at),
                Component.translatable("gui.nerocolonies.machine.title")));
        if (player.containerMenu instanceof MachineTagMenu menu) {
            menu.push(message);
        }
    }

    @Nullable
    public BlockPos pos() {
        return this.pos;
    }

    /** Whether the viewer may take one more action this second. */
    public boolean allowAction() {
        return ++this.actions <= ACTIONS_PER_SECOND;
    }

    /** Sends the viewer the machine as it is now, with the answer to what they just did. */
    public void push(String message) {
        if (this.viewer == null || this.level == null || this.pos == null) {
            return;
        }
        this.ticks = 0;
        Colony colony = ColonyState.get(this.level.getServer()).colonyAt(this.level.dimension(), this.pos);
        TaggedMachine machine = MachineDesk.tagAt(this.level, this.pos);
        if (colony == null || machine == null
                || !ColonyPermissions.can(this.viewer, colony, ColonyPermissions.Action.INTERACT)) {
            this.over = true;
            return;
        }
        Services.NETWORK.sendToPlayer(this.viewer, new MachineViewPayload(this.containerId, message,
                MachineDesk.good(message), MachineView.of(this.level, colony, machine,
                        ColonyPermissions.can(this.viewer, colony, ColonyPermissions.Action.PLAN))));
    }

    /** Once a tick on the server while the menu is open. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (this.viewer != null && ++this.ticks >= VIEW_TICKS) {
            push("");
        }
        if (this.viewer != null && this.viewer.tickCount % 20 == 0) {
            this.actions = 0;
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return this.pos == null || !this.over && VersionCompat.level(this.viewer) == this.level
                && player.distanceToSqr(this.pos.getX() + 0.5D, this.pos.getY() + 0.5D, this.pos.getZ() + 0.5D)
                        <= REACH * REACH;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
