package za.co.neroland.nerocolonies.block;

import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The timber of a Deep Mine (since 2.0.0): one item, seven parts. A player builds the post, the beam and the
 * railing by where they click; the lamp, the track and the wheel are set by the mine only. Every part drops the item.
 */
public class MineSupportBlock extends Block {

    /** What the block looks like. */
    public enum Part implements StringRepresentable {
        POST, HEAD, BEAM, RAILING, LAMP, TRACK, WHEEL;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    /** The way the part lies. */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    private static final VoxelShape POST = Block.box(5.0D, 0.0D, 5.0D, 11.0D, 16.0D, 11.0D);
    private static final VoxelShape BEAM_X = Block.box(0.0D, 10.0D, 5.0D, 16.0D, 16.0D, 11.0D);
    private static final VoxelShape BEAM_Z = Block.box(5.0D, 10.0D, 0.0D, 11.0D, 16.0D, 16.0D);
    private static final VoxelShape HEAD_X = Shapes.or(BEAM_X, Block.box(5.0D, 0.0D, 5.0D, 11.0D, 10.0D, 11.0D));
    private static final VoxelShape HEAD_Z = Shapes.or(BEAM_Z, Block.box(5.0D, 0.0D, 5.0D, 11.0D, 10.0D, 11.0D));
    private static final VoxelShape RAILING_X = Block.box(0.0D, 0.0D, 6.0D, 16.0D, 16.0D, 10.0D);
    private static final VoxelShape RAILING_Z = Block.box(6.0D, 0.0D, 0.0D, 10.0D, 16.0D, 16.0D);
    private static final VoxelShape LAMP_X = Shapes.or(BEAM_X, Block.box(5.0D, 2.0D, 5.0D, 11.0D, 10.0D, 11.0D));
    private static final VoxelShape LAMP_Z = Shapes.or(BEAM_Z, Block.box(5.0D, 2.0D, 5.0D, 11.0D, 10.0D, 11.0D));
    private static final VoxelShape WHEEL_X = Block.box(0.0D, 0.0D, 3.5D, 16.0D, 16.0D, 12.5D);
    private static final VoxelShape WHEEL_Z = Block.box(3.5D, 0.0D, 0.0D, 12.5D, 16.0D, 16.0D);
    private static final VoxelShape TRACK = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 2.0D, 16.0D);

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public MineSupportBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(PART, Part.POST)
                .setValue(AXIS, Direction.Axis.X));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, AXIS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        Direction.Axis across = context.getHorizontalDirection().getClockWise().getAxis();
        return switch (face) {
            case UP -> defaultBlockState().setValue(AXIS, across)
                    .setValue(PART, context.isSecondaryUseActive() ? Part.HEAD : Part.POST);
            case DOWN -> defaultBlockState().setValue(PART, Part.BEAM).setValue(AXIS, across);
            default -> defaultBlockState().setValue(PART, context.isSecondaryUseActive() ? Part.RAILING : Part.BEAM)
                    .setValue(AXIS, context.isSecondaryUseActive() ? across : face.getAxis());
        };
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90
                ? state.cycle(AXIS) : state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean alongX = state.getValue(AXIS) == Direction.Axis.X;
        return switch (state.getValue(PART)) {
            case POST -> POST;
            case HEAD -> alongX ? HEAD_X : HEAD_Z;
            case BEAM -> alongX ? BEAM_X : BEAM_Z;
            case RAILING -> alongX ? RAILING_X : RAILING_Z;
            case LAMP -> alongX ? LAMP_X : LAMP_Z;
            case TRACK -> TRACK;
            case WHEEL -> alongX ? WHEEL_X : WHEEL_Z;
        };
    }

    @Override
    //? if >=1.20.5 {
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
    //?} else {
    /*public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
    *///?}
            CollisionContext context) {
        return switch (state.getValue(PART)) {
            case TRACK -> Shapes.empty();
            case LAMP -> state.getValue(AXIS) == Direction.Axis.X ? BEAM_X : BEAM_Z; // heads pass the lantern
            default -> getShape(state, level, pos, context);
        };
    }
}
