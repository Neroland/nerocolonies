package za.co.neroland.nerocolonies.item;

import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.5 {
import net.minecraft.world.item.component.TooltipDisplay;
//?}
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.designs.DesignDesk;
import za.co.neroland.nerocolonies.menu.DesignBookMenu;

/**
 * The Design Book (since 1.16.0): how a player hands a building of their own to the colony.
 *
 * <ul>
 *   <li>Use on a block: the marked box grows to hold it, so two opposite corners are enough.</li>
 *   <li>Sneak-use on a block: that side of the box is the front, where the door is.</li>
 *   <li>Use in the air: open the colony's designs. Sneak-use in the air: forget the marks.</li>
 * </ul>
 *
 * <p>The marks are the server's, not the item's, and last until it stops. Like the Machine Tag, a use is caught
 * before the block sees it, so a door can be marked without opening it.
 */
public class DesignBookItem extends Item {

    public DesignBookItem(Properties properties) {
        super(properties);
    }

    /** A player used the book on a block. */
    public static void used(ServerPlayer player, BlockPos pos) {
        if (player.isShiftKeyDown()) {
            DesignDesk.markFront(player, pos);
        } else {
            DesignDesk.mark(player, pos);
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return InteractionResult.SUCCESS;
    }

    @Override
    //? if >=1.21.2 {
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
    //?} else {
    /*public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(Level level,
            Player player, InteractionHand hand) {
    *///?}
        if (player instanceof ServerPlayer user) {
            if (user.isShiftKeyDown()) {
                DesignDesk.clearMarks(user);
            } else {
                Colony colony = DesignDesk.toOpen(user);
                if (colony != null) {
                    DesignBookMenu.open(user, colony);
                }
            }
        }
        //? if >=1.21.2 {
        return InteractionResult.SUCCESS;
        //?} else {
        /*return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),
                level.isClientSide());
        *///?}
    }

    @Override
    //? if >=1.21.5 {
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
    //?} else {
    /*public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<Component> lines,
            TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        Consumer<Component> tooltip = lines::add;
    *///?}
        for (String line : new String[] {"corners", "front", "open", "clear"}) {
            tooltip.accept(Component.translatable("item.nerocolonies.design_book.tooltip." + line)
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
