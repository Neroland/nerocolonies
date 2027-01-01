package za.co.neroland.nerocolonies.menu;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.tour.TourDesk;
import za.co.neroland.nerocolonies.colony.tour.TourRules;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.network.TourChoicesPayload;
import za.co.neroland.nerocolonies.platform.Services;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlocks;
import za.co.neroland.nerocolonies.registry.NeroColoniesMenus;

/**
 * Asking for a tour at the Colony Beacon (since 2.0.0). It has no slots; the server sends it the choices once and again
 * with every answer.
 */
public class TourMenu extends AbstractContainerMenu {

    private static final int MAX_ACTIONS = 40;

    @Nullable
    private final ServerPlayer viewer;
    @Nullable
    private final UUID colonyId;
    private final ContainerLevelAccess access;
    private int actions;

    /** Client side. */
    public TourMenu(int id, Inventory playerInventory) {
        this(id, null, null, ContainerLevelAccess.NULL);
    }

    private TourMenu(int id, @Nullable ServerPlayer viewer, @Nullable UUID colonyId, ContainerLevelAccess access) {
        super(NeroColoniesMenus.TOUR.get(), id);
        this.viewer = viewer;
        this.colonyId = colonyId;
        this.access = access;
    }

    /** Whether the beacon offers this player the tour screen. */
    public static boolean offered(ServerPlayer player, @Nullable Colony colony) {
        return colony != null && TourDesk.may(player, colony);
    }

    /** Opens it at a beacon, or tells the player why not. */
    public static void open(ServerPlayer player, BlockPos pos) {
        ServerLevel level = VersionCompat.level(player);
        Colony colony = ColonyState.get(level.getServer()).colonyAt(level.dimension(), pos);
        if (colony == null || !ColonyPermissions.check(player, colony, ColonyPermissions.Action.TOUR)) {
            return;
        }
        if (!TourDesk.may(player, colony)) {
            VersionCompat.systemMessage(player, Component.translatable(
                    za.co.neroland.nerocolonies.config.NeroColoniesConfig.TOUR.get() ? TourDesk.NOT_ALLOWED
                            : TourDesk.OFF));
            return;
        }
        BlockPos beacon = pos.immutable();
        MenuOpener.open(player, new SimpleMenuProvider((id, inventory, user) -> new TourMenu(id, player,
                colony.colonyId(), ContainerLevelAccess.create(level, beacon)),
                Component.translatable("gui.nerocolonies.tour.title")));
        if (player.containerMenu instanceof TourMenu menu) {
            menu.push("");
        }
    }

    @Nullable
    private Colony colony() {
        return this.viewer == null || this.colonyId == null ? null
                : ColonyState.get(VersionCompat.level(this.viewer).getServer()).colony(this.colonyId);
    }

    public boolean allowAction() {
        return ++this.actions <= MAX_ACTIONS;
    }

    /** Starts what was picked; the screen closes when it works. */
    public void start(TourRules.Choice choice) {
        Colony colony = colony();
        if (this.viewer == null || colony == null) {
            return;
        }
        String answer = TourDesk.start(this.viewer, colony, choice);
        if (answer.equals(TourDesk.STARTED)) {
            this.viewer.closeContainer();
        } else {
            push(answer);
        }
    }

    private void push(String answer) {
        Colony colony = colony();
        if (this.viewer != null && colony != null) {
            TourDesk.Choices choices = TourDesk.choices(this.viewer, colony);
            Services.NETWORK.sendToPlayer(this.viewer, new TourChoicesPayload(this.containerId, colony.name(), answer,
                    choices.places(), choices.trades(), choices.mods()));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, NeroColoniesBlocks.COLONY_BEACON.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
