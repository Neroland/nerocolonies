package za.co.neroland.nerocolonies.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.menu.TradeDockMenu;

/**
 * The Trade Dock: a low loading platform with a small crane, where a colony sends goods to another
 * colony and takes them in. {@link #LOAD} is only what it looks like, from an empty deck to three
 * layers of crates; the goods themselves are in the colony's storage. The dock keeps nothing.
 */
public class TradeDockBlock extends Block {

    /** The side the ramp faces: where a cart draws up. */
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** How full the platform looks, 0 (empty) to 3. */
    public static final IntegerProperty LOAD = IntegerProperty.create("load", 0, 3);

    private static final VoxelShape DECK = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 5.0D, 16.0D);
    /** The deck and its pile, by load. The crane and rails do not get in the way. */
    private static final VoxelShape[] SHAPES = {
            DECK,
            Shapes.or(DECK, Block.box(2.0D, 5.0D, 4.0D, 14.0D, 10.0D, 12.0D)),
            Shapes.or(DECK, Block.box(2.0D, 5.0D, 2.0D, 14.0D, 11.0D, 14.0D)),
            Shapes.or(DECK, Block.box(2.0D, 5.0D, 2.0D, 14.0D, 16.0D, 14.0D))
    };

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public TradeDockBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH).setValue(LOAD, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LOAD);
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
        return SHAPES[state.getValue(LOAD)];
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        Colony colony = ColonyState.get(serverLevel.getServer()).colonyAt(serverLevel.dimension(), pos);
        if (colony == null) {
            serverPlayer.sendSystemMessage(Component.translatable("message.nerocolonies.needs.no_colony"));
            return InteractionResult.SUCCESS;
        }
        TradeDockMenu.open(serverPlayer, pos);
        return InteractionResult.SUCCESS;
    }
}
