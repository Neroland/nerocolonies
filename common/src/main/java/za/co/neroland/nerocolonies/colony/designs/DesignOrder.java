package za.co.neroland.nerocolonies.colony.designs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import za.co.neroland.nerocolonies.content.Blueprint;

/**
 * The order the blocks of a colony's own building are laid in (since 1.16.0): first everything that stands by itself,
 * then what leans on it (torches, doors, ladders, flowers), then, from the top down, what hangs. A player puts a
 * torch on any wall, and a torch that is laid before its wall falls off.
 */
public final class DesignOrder {

    private record Known(Blueprint blueprint, List<BlockPos> order) {
    }

    private static final Map<Identifier, Known> CACHE = new ConcurrentHashMap<>();

    private DesignOrder() {
    }

    static void clear() {
        CACHE.clear();
    }

    /** Sorts {@code cells}, which are bottom layer first, into the order they are laid in. */
    public static List<BlockPos> of(Blueprint blueprint, List<BlockPos> cells) {
        Known known = CACHE.get(blueprint.id());
        if (known != null && known.blueprint() == blueprint) {
            return known.order();
        }
        List<BlockPos> order = new ArrayList<>(cells.size());
        List<BlockPos> leaning = new ArrayList<>();
        List<BlockPos> hanging = new ArrayList<>();
        for (BlockPos cell : cells) {
            BlockState state = blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ());
            (state == null || standsAlone(state) ? order : hangs(state) ? hanging : leaning).add(cell);
        }
        order.addAll(leaning);
        for (int i = hanging.size() - 1; i >= 0; i--) {
            order.add(hanging.get(i));
        }
        List<BlockPos> done = List.copyOf(order);
        CACHE.put(blueprint.id(), new Known(blueprint, done));
        return done;
    }

    /** Whether a block is as wide as its cell, like a full block, a slab or a bed. */
    private static boolean standsAlone(BlockState state) {
        VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (shape.isEmpty()) {
            return false;
        }
        AABB box = shape.bounds();
        return box.getXsize() > 0.99D && box.getZsize() > 0.99D && !hangs(state);
    }

    /** Whether a block is held from above. */
    static boolean hangs(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            String name = property.getName();
            if ("hanging".equals(name) || "face".equals(name) || "attachment".equals(name)
                    || "vertical_direction".equals(name)) {
                String value = state.getValue(property).toString();
                if ("true".equals(value) || "ceiling".equalsIgnoreCase(value) || "down".equalsIgnoreCase(value)) {
                    return true;
                }
            }
        }
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.endsWith("_hanging_sign") && !path.endsWith("_wall_hanging_sign")
                || path.equals("hanging_roots") || path.equals("spore_blossom") || path.startsWith("weeping_vines")
                || path.startsWith("cave_vines") || path.equals("pale_hanging_moss");
    }
}
