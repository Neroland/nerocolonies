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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import za.co.neroland.nerolandcore.registry.BlockCodecs;

import za.co.neroland.nerocolonies.colony.walls.WallDesk;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * The Alarm Bell (since 2.0.0): a bell in a frame with a light on top. A member rings it; the colony rings it by itself
 * when danger comes near. Using it while it rings gives the all clear.
 */
public class AlarmBellBlock extends Block {

    public static final MapCodec<AlarmBellBlock> CODEC = BlockCodecs.simple(AlarmBellBlock::new);

    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty RINGING = BooleanProperty.create("ringing");

    private static final VoxelShape ALONG_X = Shapes.or(Block.box(1.0D, 0.0D, 4.0D, 15.0D, 2.0D, 12.0D),
            Block.box(1.0D, 2.0D, 6.0D, 15.0D, 16.0D, 10.0D));
    private static final VoxelShape ALONG_Z = Shapes.or(Block.box(4.0D, 0.0D, 1.0D, 12.0D, 2.0D, 15.0D),
            Block.box(6.0D, 2.0D, 1.0D, 10.0D, 16.0D, 15.0D));

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public AlarmBellBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH).setValue(RINGING, false));
    }

    protected MapCodec<AlarmBellBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, RINGING);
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
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? ALONG_X : ALONG_Z;
    }

    /** Lights or darkens the lamp on top. */
    public static void show(ServerLevel level, BlockPos pos, boolean ringing) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof AlarmBellBlock && state.getValue(RINGING) != ringing) {
            level.setBlock(pos, state.setValue(RINGING, ringing), Block.UPDATE_ALL);
        }
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel serverLevel && placer instanceof ServerPlayer player) {
            VersionCompat.overlayMessage(player, Component.translatable(WallDesk.bellPlaced(serverLevel, pos)));
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            VersionCompat.overlayMessage(serverPlayer,
                    Component.translatable(WallDesk.bellUsed(serverLevel, serverPlayer, pos)));
        }
        return InteractionResult.SUCCESS;
    }
}
