package za.co.neroland.nerocolonies.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import za.co.neroland.nerolandcore.registry.BlockCodecs;

import za.co.neroland.nerocolonies.colony.streets.TrackShape;

/**
 * Tram track (since 2.0.0): paving with two rails set into it, so Nerans and players walk over it like any street.
 * A ramp stands on the ground and is climbed like a stair. The colony lays it and chooses its shape; one placed by
 * hand is straight and does not join a line.
 */
public class TramTrackBlock extends Block {

    public static final MapCodec<TramTrackBlock> CODEC = BlockCodecs.simple(TramTrackBlock::new);

    public static final EnumProperty<TrackShape> SHAPE = EnumProperty.create("shape", TrackShape.class);

    /** By the way the ramp climbs, in the order of the turns: south, west, north, east. */
    private static final VoxelShape[] RAMPS = {
            ramp(0.0D, 8.0D, 16.0D, 16.0D), ramp(0.0D, 0.0D, 8.0D, 16.0D),
            ramp(0.0D, 0.0D, 16.0D, 8.0D), ramp(8.0D, 0.0D, 16.0D, 16.0D)};

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public TramTrackBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(SHAPE, TrackShape.NORTH_SOUTH));
    }

    private static VoxelShape ramp(double x0, double z0, double x1, double z1) {
        return Shapes.or(Block.box(0.0D, 0.0D, 0.0D, 16.0D, 8.0D, 16.0D), Block.box(x0, 8.0D, z0, x1, 16.0D, z1));
    }

    protected MapCodec<TramTrackBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SHAPE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(SHAPE,
                context.getHorizontalDirection().getAxis() == Direction.Axis.X ? TrackShape.EAST_WEST
                        : TrackShape.NORTH_SOUTH);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        TrackShape shape = state.getValue(SHAPE);
        for (int i = 0; i < rotation.ordinal(); i++) { // none, clockwise, half round, counterclockwise
            shape = shape.clockwise();
        }
        return state.setValue(SHAPE, shape);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        TrackShape shape = state.getValue(SHAPE);
        int from = mirror.mirror(Direction.from2DDataValue(shape.from())).get2DDataValue();
        int to = mirror.mirror(Direction.from2DDataValue(shape.to())).get2DDataValue();
        return state.setValue(SHAPE, shape.ramp() ? TrackShape.up(to) : TrackShape.joining(from, to));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        TrackShape shape = state.getValue(SHAPE);
        return shape.ramp() ? RAMPS[shape.to()] : Shapes.block();
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }
}
