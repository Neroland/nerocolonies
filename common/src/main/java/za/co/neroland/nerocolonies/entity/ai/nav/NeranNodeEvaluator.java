package za.co.neroland.nerocolonies.entity.ai.nav;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
//? if <1.20.5 {
/*import net.minecraft.world.level.BlockGetter;
*///?}
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
//? if >=1.20.5 {
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
//?} else {
/*import net.minecraft.world.level.pathfinder.BlockPathTypes;
*///?}
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * The Nerans' walk evaluator: vanilla's, except that a closed block in {@link #NERAN_DOORS} is a door a Neran may
 * pass ({@code DOOR_OPEN}), so a path is planned through it and the Neran walks up to it. Whatever opens such a door
 * for a Neran is the block's own mod (NeroSecurity's door opens for the entity types in its
 * {@code nerosecurity:door_residents} tag, which NeroColonies fills with its Nerans); the Neran never opens it.
 *
 * <p>Only the block's own cell is reread: one block-state lookup per evaluated cell, no extra pathfinding. A block
 * without an {@code open} property, or an open one, is left to vanilla.
 */
public class NeranNodeEvaluator extends WalkNodeEvaluator {

    /** Doors that open for Nerans by themselves. Holds the Colony Gate (since 2.0.0); mods add their own doors. */
    public static final TagKey<Block> NERAN_DOORS = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "neran_doors"));

    private final BlockPos.MutableBlockPos doorProbe = new BlockPos.MutableBlockPos();

    /** Whether {@code state} is a closed door Nerans pass: in {@link #NERAN_DOORS}, with {@code open=false}. */
    public static boolean closedNeranDoor(BlockState state) {
        return state.is(NERAN_DOORS) && state.hasProperty(BlockStateProperties.OPEN)
                && !state.getValue(BlockStateProperties.OPEN);
    }

    //? if >=1.20.5 {
    @Override
    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
        if (closedNeranDoor(context.level().getBlockState(this.doorProbe.set(x, y, z)))) {
            return PathType.DOOR_OPEN;
        }
        return super.getPathType(context, x, y, z);
    }
    //?} else {
    /*@Override
    public BlockPathTypes getBlockPathType(BlockGetter level, int x, int y, int z) {
        if (closedNeranDoor(level.getBlockState(this.doorProbe.set(x, y, z)))) {
            return BlockPathTypes.DOOR_OPEN;
        }
        return super.getBlockPathType(level, x, y, z);
    }
    *///?}
}
