package za.co.neroland.nerocolonies.block;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyNeeds;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * The Needs Board: where a colony posts what it is short of, and where members hand it over.
 *
 * <p>Use it empty-handed to read the list (what, how much, and how long the colony would take alone).
 * Use it with an item the list wants and that much of the stack goes straight into colony storage,
 * which is where every need is paid from. The board stores nothing itself: the list is worked out
 * fresh each time, and the goods go to the colony's one shared store.
 */
public class NeedsBoardBlock extends Block {

    /** Lines shown per read, so a long list does not flood the chat. */
    private static final int MAX_LINES = 8;

    public NeedsBoardBlock(Properties properties) {
        super(properties);
    }

    //? if >=1.20.5 {
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
    //?} else {
    /*@Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        ItemStack held = player.getItemInHand(hand);
        if (!held.isEmpty()) {
            return contribute(held, level, pos, player);
        }
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
    *///?}
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        Colony colony = ColonyState.get(serverLevel.getServer()).colonyAt(serverLevel.dimension(), pos);
        if (colony == null) {
            serverPlayer.sendSystemMessage(Component.translatable("message.nerocolonies.needs.no_colony"));
            return InteractionResult.SUCCESS;
        }
        if (!ColonyPermissions.check(serverPlayer, colony, ColonyPermissions.Action.CONTRIBUTE)) {
            return InteractionResult.SUCCESS;
        }
        List<ColonyNeeds.Need> needs = ColonyNeeds.derive(serverLevel, colony);
        if (needs.isEmpty()) {
            serverPlayer.sendSystemMessage(Component.translatable("message.nerocolonies.needs.none", colony.name()));
            return InteractionResult.SUCCESS;
        }
        serverPlayer.sendSystemMessage(Component.translatable("message.nerocolonies.needs.header", colony.name())
                .withStyle(ChatFormatting.GOLD));
        int shown = 0;
        for (ColonyNeeds.Need need : needs) {
            if (shown++ >= MAX_LINES) {
                serverPlayer.sendSystemMessage(Component.translatable("message.nerocolonies.needs.more",
                        needs.size() - MAX_LINES).withStyle(ChatFormatting.GRAY));
                break;
            }
            MutableComponent eta = need.etaSoloMinutes() < 0
                    ? Component.translatable("message.nerocolonies.needs.eta_never")
                    : Component.translatable("message.nerocolonies.needs.eta", need.etaSoloMinutes());
            serverPlayer.sendSystemMessage(Component.translatable("message.nerocolonies.needs.line",
                    Component.translatable(need.nameKey()), need.have(), need.needed(), eta)
                    .withStyle(need.priority() ? ChatFormatting.YELLOW : ChatFormatting.WHITE));
        }
        return InteractionResult.SUCCESS;
    }

    //? if >=1.20.5 {
    @Override
    //? if >=1.21.2 {
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        // Vanilla asks useItemOn first even with an empty hand; let it fall through to the read.
        if (stack.isEmpty()) {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }
        return contribute(stack, level, pos, player);
    }
    //?} else {
    /*protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // Vanilla asks useItemOn first even with an empty hand; let it fall through to the read.
        if (stack.isEmpty()) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        contribute(stack, level, pos, player);
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide());
    }
    *///?}
    //?}

    /** Hands the held stack to the board: the colony takes what it currently needs. */
    private static InteractionResult contribute(ItemStack stack, Level level, BlockPos pos, Player player) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        Colony colony = ColonyState.get(serverLevel.getServer()).colonyAt(serverLevel.dimension(), pos);
        if (colony == null) {
            VersionCompat.overlayMessage(serverPlayer, Component.translatable("message.nerocolonies.needs.no_colony"));
            return InteractionResult.SUCCESS;
        }
        if (!ColonyPermissions.check(serverPlayer, colony, ColonyPermissions.Action.CONTRIBUTE)) {
            return InteractionResult.SUCCESS;
        }
        Component name = stack.getHoverName();
        int accepted = ColonyNeeds.contribute(serverLevel, colony, stack);
        VersionCompat.overlayMessage(serverPlayer, accepted > 0
                ? Component.translatable("message.nerocolonies.needs.thanks", accepted, name)
                : Component.translatable("message.nerocolonies.needs.not_needed", name));
        return InteractionResult.SUCCESS;
    }
}
