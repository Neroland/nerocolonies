package za.co.neroland.nerocolonies.menu;

import java.util.UUID;

import net.minecraft.network.chat.Component;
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
import za.co.neroland.nerocolonies.colony.designs.DesignDesk;
import za.co.neroland.nerocolonies.network.DesignCodePayload;
import za.co.neroland.nerocolonies.network.DesignViewPayload;
import za.co.neroland.nerocolonies.platform.Services;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.registry.NeroColoniesItems;
import za.co.neroland.nerocolonies.registry.NeroColoniesMenus;

/**
 * The colony's own designs (since 1.16.0). It has no slots. The server sends the viewer a {@link DesignViewPayload}
 * once a second and after every change, for as long as they stand in the colony with the Design Book in a hand.
 */
public class DesignBookMenu extends AbstractContainerMenu {

    private static final int VIEW_TICKS = 20;
    private static final int ACTIONS_PER_SECOND = 10;
    /** Reading the world, a code or a file is more work than a click. */
    private static final int READS_PER_SECOND = 2;

    @Nullable
    private final ServerPlayer viewer;
    @Nullable
    private final UUID colony;

    private int ticks;
    private int second;
    private int actions;
    private int reads;

    /** Client side: everything shown comes from the view payload. */
    public DesignBookMenu(int id, Inventory playerInventory) {
        this(id, null, null);
    }

    private DesignBookMenu(int id, @Nullable ServerPlayer viewer, @Nullable UUID colony) {
        super(NeroColoniesMenus.DESIGN_BOOK.get(), id);
        this.viewer = viewer;
        this.colony = colony;
    }

    /** Opens the designs of {@code colony}. {@link DesignDesk#toOpen} has checked the player. */
    public static void open(ServerPlayer player, Colony colony) {
        UUID id = colony.colonyId();
        MenuOpener.open(player, new SimpleMenuProvider((menu, inventory, user) -> new DesignBookMenu(menu, player, id),
                Component.translatable("gui.nerocolonies.design.title")));
        if (player.containerMenu instanceof DesignBookMenu menu) {
            menu.push("");
        }
    }

    /** The colony whose designs these are, while it exists and the viewer stands in it and plans for it. */
    @Nullable
    public Colony colony() {
        if (this.viewer == null || this.colony == null) {
            return null;
        }
        Colony here = ColonyState.get(VersionCompat.level(this.viewer).getServer())
                .colonyAt(VersionCompat.level(this.viewer).dimension(), this.viewer.blockPosition());
        return here != null && here.colonyId().equals(this.colony)
                && ColonyPermissions.can(this.viewer, here, ColonyPermissions.Action.PLAN) ? here : null;
    }

    /** Whether the viewer may take one more action this second; {@code heavy} for one that reads a whole building. */
    public boolean allowAction(boolean heavy) {
        return ++this.actions <= ACTIONS_PER_SECOND && (!heavy || ++this.reads <= READS_PER_SECOND);
    }

    /** Sends the viewer the designs as they are now, with the answer to what they just did. */
    public void push(String message) {
        Colony now = colony();
        if (now != null) {
            this.ticks = 0;
            Services.NETWORK.sendToPlayer(this.viewer, new DesignViewPayload(this.containerId, message,
                    DesignDesk.good(message), DesignDesk.view(this.viewer, now)));
        }
    }

    /** Sends the viewer a share code, for their clipboard. */
    public void sendCode(String code) {
        if (this.viewer != null) {
            Services.NETWORK.sendToPlayer(this.viewer, new DesignCodePayload(this.containerId, code));
        }
    }

    /** Once a tick on the server while the menu is open. */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (this.viewer != null) {
            if (++this.ticks >= VIEW_TICKS) {
                push("");
            }
            if (++this.second >= 20) {
                this.second = 0;
                this.actions = 0;
                this.reads = 0;
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return this.viewer == null || colony() != null && (player.getMainHandItem().is(NeroColoniesItems.DESIGN_BOOK.get())
                || player.getOffhandItem().is(NeroColoniesItems.DESIGN_BOOK.get()));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
