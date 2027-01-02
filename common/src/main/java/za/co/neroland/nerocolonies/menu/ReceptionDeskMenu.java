package za.co.neroland.nerocolonies.menu;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.visitors.InnDesk;
import za.co.neroland.nerocolonies.colony.visitors.InnView;
import za.co.neroland.nerocolonies.network.InnViewPayload;
import za.co.neroland.nerocolonies.platform.Services;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerocolonies.registry.NeroColoniesMenus;

/**
 * The Reception Desk's menu (since 2.0.0): no slots. The server sends an {@link InnViewPayload} about once a second
 * while it is open and after every action; what the viewer asks for goes through {@link InnDesk}.
 */
public class ReceptionDeskMenu extends AbstractContainerMenu {

    /** Ticks between two views while nothing is clicked. */
    private static final int VIEW_TICKS = 20;
    /** Actions a player may take in one second. */
    private static final int ACTIONS_PER_SECOND = 10;

    @Nullable
    private final ServerPlayer viewer;
    @Nullable
    private final UUID colonyId;
    private final ContainerLevelAccess access;

    private int ticks;
    private int actions;
    /** The colony is gone, or the viewer may no longer look: the menu closes on the next tick. */
    private boolean over;

    /** Client side: everything shown comes from the view payload. */
    public ReceptionDeskMenu(int id, Inventory playerInventory) {
        this(id, null, null, ContainerLevelAccess.NULL);
    }

    private ReceptionDeskMenu(int id, @Nullable ServerPlayer viewer, @Nullable UUID colonyId,
            ContainerLevelAccess access) {
        super(NeroColoniesMenus.RECEPTION_DESK.get(), id);
        this.viewer = viewer;
        this.colonyId = colonyId;
        this.access = access;
    }

    /** Opens the desk at {@code pos} for a player, when it stands in a colony they may use. */
    public static void open(ServerPlayer player, BlockPos pos) {
        ServerLevel level = VersionCompat.level(player);
        Colony colony = ColonyState.get(level.getServer()).colonyAt(level.dimension(), pos);
        if (colony == null) {
            VersionCompat.systemMessage(player, Component.translatable("message.nerocolonies.needs.no_colony"));
            return;
        }
        if (!ColonyPermissions.check(player, colony, ColonyPermissions.Action.INTERACT)) {
            return;
        }
        BlockPos desk = pos.immutable();
        MenuOpener.open(player, new SimpleMenuProvider(
                (id, inventory, user) -> new ReceptionDeskMenu(id, player, colony.colonyId(),
                        ContainerLevelAccess.create(level, desk)),
                Component.translatable("gui.nerocolonies.inn.title")));
        if (player.containerMenu instanceof ReceptionDeskMenu menu) {
            menu.push("");
        }
    }

    /** The colony this desk belongs to, or null when it is gone. Server side. */
    @Nullable
    public Colony colony() {
        return this.viewer == null || this.colonyId == null ? null
                : ColonyState.get(VersionCompat.level(this.viewer).getServer()).colony(this.colonyId);
    }

    /** Whether the viewer may take one more action this second. */
    public boolean allowAction() {
        return ++this.actions <= ACTIONS_PER_SECOND;
    }

    /** Sends the viewer who is staying now, with the answer to what they just did. */
    public void push(String message) {
        Colony colony = colony();
        if (this.viewer == null || colony == null
                || !ColonyPermissions.can(this.viewer, colony, ColonyPermissions.Action.INTERACT)) {
            this.over = this.viewer != null;
            return;
        }
        this.ticks = 0;
        MinecraftServer server = VersionCompat.level(this.viewer).getServer();
        boolean exhibit = ColonyLife.isSandbox(server, colony.colonyId());
        ServerLevel level = server.getLevel(colony.dimension());
        InnView view = exhibit || level == null ? InnView.exhibit(colony.name()) : InnView.of(level, colony,
                ColonyPermissions.can(this.viewer, colony, ColonyPermissions.Action.PLAN));
        Services.NETWORK.sendToPlayer(this.viewer, new InnViewPayload(this.containerId, exhibit, message,
                InnDesk.good(message), view));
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
        return !this.over && stillValid(this.access, player, NeroColoniesBlocks.RECEPTION_DESK.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
