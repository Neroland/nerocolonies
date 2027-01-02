package za.co.neroland.nerocolonies.block;

import com.mojang.serialization.MapCodec;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import za.co.neroland.nerolandcore.registry.BlockCodecs;

import za.co.neroland.nerocolonies.block.entity.PickupCounterBlockEntity;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.orders.OrderCycle;
import za.co.neroland.nerocolonies.colony.orders.OrderDesk;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * The Pickup Counter (since 2.0.0): where finished orders wait for a player. Using it hands over what waits. The
 * goods belong to the colony and every counter gives out the same ones; the block only shows what there is.
 */
public class PickupCounterBlock extends BaseEntityBlock {

    public static final MapCodec<PickupCounterBlock> CODEC = BlockCodecs.simple(PickupCounterBlock::new);

    /** The side customers stand on. */
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 14.0D, 16.0D);

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public PickupCounterBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH));
    }

    protected MapCodec<PickupCounterBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** A counter is walked round: without this a path leads straight through it, because it is no full block. */
    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PickupCounterBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel serverLevel) {
            OrderCycle.counterPlaced(serverLevel, pos);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        Colony colony = ColonyState.get(serverLevel.getServer()).colonyAt(serverLevel.dimension(), pos);
        if (colony == null) {
            VersionCompat.systemMessage(serverPlayer, Component.translatable("message.nerocolonies.needs.no_colony"));
            return InteractionResult.SUCCESS;
        }
        if (ColonyPermissions.check(serverPlayer, colony, ColonyPermissions.Action.INTERACT)) {
            // A counter that a colony built itself was never placed by anyone: it is taken into use here.
            OrderCycle.counterPlaced(serverLevel, pos);
            OrderDesk.Handed handed = OrderDesk.collect(serverPlayer, colony);
            VersionCompat.overlayMessage(serverPlayer, handed.goods() == null ? Component.translatable(handed.key())
                    : Component.translatable(handed.key(), handed.goods()));
        }
        return InteractionResult.SUCCESS;
    }

    // Real removal only (1.21.5 and newer: the block entity's preRemoveSideEffects).
    //? if <1.21.5 {
    /*@Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            OrderCycle.counterGone(serverLevel, pos);
        }
        super.onRemove(state, level, pos, newState, moved);
    }
    *///?}

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** One step for every kind of goods that waits, so a lamp can tell that an order is ready. */
    @Override
    //? if >=1.21.9 {
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
    //?} else {
    /*protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
    *///?}
        return level.getBlockEntity(pos) instanceof PickupCounterBlockEntity counter ? counter.shown().size() : 0;
    }
}
