package za.co.neroland.nerocolonies.item;

import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
//? if >=1.21.5 {
import net.minecraft.world.item.component.TooltipDisplay;
//?}
import net.minecraft.world.item.context.UseOnContext;

import za.co.neroland.nerocolonies.colony.machines.MachineDesk;
import za.co.neroland.nerocolonies.menu.MachineTagMenu;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * The Machine Tag (since 1.14.0). Used on a machine inside the claim, it tags it and opens its settings; used on a
 * tagged machine, it opens them again; used while sneaking, it takes the tag off. The server decides all of it.
 *
 * <p>The use is caught before the block sees it, so a furnace does not open its own screen. That is why the work
 * is in {@link #used} and not in {@link #useOn}.
 */
public class MachineTagItem extends Item {

    public MachineTagItem(Properties properties) {
        super(properties);
    }

    /**
     * A player used the tag on a block.
     *
     * @return whether that was all of it; false lets the block answer as usual
     */
    public static boolean used(ServerPlayer player, BlockPos pos) {
        if (!MachineDesk.candidate(player, pos)) {
            return false;
        }
        String answer = player.isShiftKeyDown() ? MachineDesk.untag(player, pos) : MachineDesk.tag(player, pos);
        if (!player.isShiftKeyDown() && MachineDesk.good(answer)) {
            MachineTagMenu.open(player, pos, answer);
        } else {
            VersionCompat.overlayMessage(player, Component.translatable(answer)
                    .withStyle(MachineDesk.good(answer) ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player) {
            VersionCompat.overlayMessage(player, Component.translatable(MachineDesk.NO_MACHINE)
                    .withStyle(ChatFormatting.RED));
        }
        return InteractionResult.SUCCESS;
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
        tooltip.accept(Component.translatable("item.nerocolonies.machine_tag.tooltip")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.nerocolonies.machine_tag.tooltip.remove")
                .withStyle(ChatFormatting.GRAY));
    }
}
