package za.co.neroland.nerocolonies.colony.designs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.plan.PlanBlocks;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ItemTarget;

/**
 * What a colony's own building costs, block by block (since 1.16.0). NeroColonies' buildings have a hand-written bill
 * that is used up evenly; a player's design must cost exactly what it is made of, or it would be a way to make items
 * out of nothing. So each block is paid for with its own item just before it is laid: one item, two for a double slab,
 * one for each candle. A door or a bed is paid for once, with the half that is laid first, and its other half is laid
 * only while the first one stands.
 */
public final class DesignCosts {

    /** An item and how many of it. */
    public record Cost(Item item, int count) {

        public ItemTarget target() {
            return new ItemTarget(Optional.of(BuiltInRegistries.ITEM.getKey(this.item)), Optional.empty(),
                    this.count);
        }
    }

    private static final Map<Identifier, Left> CACHE = new ConcurrentHashMap<>();

    /** The last answer for a build, since it is asked for several times a cycle. */
    private record Left(Blueprint blueprint, int cursor, @Nullable Blueprint before, Map<Item, Integer> items) {
    }

    private DesignCosts() {
    }

    static void clear() {
        CACHE.clear();
    }

    /** Where the other half of a door, a bed or a tall plant is, or null for a block that is whole. */
    @Nullable
    public static BlockPos otherHalf(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            Object value = state.getValue(property);
            if (value instanceof DoubleBlockHalf half) {
                return half == DoubleBlockHalf.LOWER ? BlockPos.ZERO.above() : BlockPos.ZERO.below();
            }
            if (value instanceof BedPart part) {
                for (Property<?> other : state.getProperties()) {
                    if ("facing".equals(other.getName()) && state.getValue(other) instanceof Direction facing) {
                        return BlockPos.ZERO.relative(part == BedPart.FOOT ? facing : facing.getOpposite());
                    }
                }
            }
        }
        return null;
    }

    /** What one block takes, without looking at halves. Null for a block no item places. */
    @Nullable
    public static Cost of(BlockState state) {
        Item item = state.getBlock().asItem();
        return item == Items.AIR ? null : new Cost(item, PlanBlocks.count(state));
    }

    /** Whether {@code here} is half of the same door, bed or plant as {@code wanted}, and the other half of it. */
    public static boolean isOtherHalf(BlockState here, BlockState wanted) {
        return here.is(wanted.getBlock()) && otherHalf(here) != null
                && otherHalf(here).equals(otherHalf(wanted).multiply(-1));
    }

    /** What is done about a cell that is about to be laid. */
    public enum Share {
        /** Costs what {@link #of} says. */
        PAY,
        /** Comes with the half that stands there already. */
        FREE,
        /** The half it belongs to, which paid for both, is gone: not laid. */
        SKIP
    }

    /**
     * Who pays for a cell of a design that is about to be laid.
     *
     * @param pos    the cell in the world
     * @param wanted the block as it is laid there
     * @param drawn  the same block as it is drawn, not turned: blocks are laid in the order of the drawing
     */
    public static Share share(ServerLevel level, BlockPos pos, BlockState wanted, BlockState drawn) {
        BlockPos other = otherHalf(wanted);
        if (other == null) {
            return Share.PAY;
        }
        BlockPos there = pos.offset(other);
        if (!level.isLoaded(there)) {
            return Share.SKIP;
        }
        if (isOtherHalf(level.getBlockState(there), wanted)) {
            return Share.FREE;
        }
        return paysFirst(otherHalf(drawn)) ? Share.PAY : Share.SKIP;
    }

    /** Whether a half, whose other half lies at {@code other}, is laid first: from the ground up, back to front. */
    private static boolean paysFirst(@Nullable BlockPos other) {
        if (other == null) {
            return true;
        }
        return other.getY() != 0 ? other.getY() > 0 : other.getZ() != 0 ? other.getZ() > 0 : other.getX() > 0;
    }

    /** What a level takes that grows out of {@code before}, or that is built from the ground up when it is null. */
    static Map<Item, Integer> forLevel(Blueprint blueprint, @Nullable Blueprint before) {
        return add(blueprint, 0, before);
    }

    /** How many blocks a design has, a door or a bed counted once. */
    static int blocks(Blueprint blueprint) {
        return total(blueprint).values().stream().mapToInt(Integer::intValue).sum();
    }

    /** What the whole building takes. */
    public static Map<Item, Integer> total(Blueprint blueprint) {
        return add(blueprint, 0, null);
    }

    /**
     * What the cells from {@code cursor} on still take.
     *
     * @param before the level that stands there now, whose blocks stay where both levels have the same; null for a
     *               building from the ground up
     */
    public static Map<Item, Integer> left(Blueprint blueprint, int cursor, @Nullable Blueprint before) {
        Left known = CACHE.get(blueprint.id());
        if (known == null || known.blueprint() != blueprint || known.cursor() != cursor || known.before() != before) {
            known = new Left(blueprint, cursor, before, add(blueprint, cursor, before));
            CACHE.put(blueprint.id(), known);
        }
        return known.items();
    }

    private static Map<Item, Integer> add(Blueprint blueprint, int cursor, @Nullable Blueprint before) {
        Map<Item, Integer> out = new LinkedHashMap<>();
        List<BlockPos> order = blueprint.buildOrder();
        int dx = before == null ? 0 : (blueprint.width() - before.width()) / 2;
        int dz = before == null ? 0 : blueprint.depth() - before.depth();
        for (int i = Math.max(0, cursor); i < order.size(); i++) {
            BlockPos cell = order.get(i);
            BlockState state = blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ());
            if (state == null) {
                continue;
            }
            BlockPos other = otherHalf(state);
            if (!paysFirst(other)) {
                continue;
            }
            BlockState old = before == null ? null
                    : before.stateAt(cell.getX() - dx, cell.getY(), cell.getZ() - dz);
            Cost cost = old != null && sameCost(old, state) ? null : of(state);
            if (cost != null) {
                out.merge(cost.item(), cost.count(), Integer::sum);
            }
        }
        return out;
    }

    /** Whether a cell that holds {@code there} needs no item to become {@code wanted}: the same block, as many. */
    public static boolean sameCost(BlockState there, BlockState wanted) {
        return there.is(wanted.getBlock()) && PlanBlocks.count(there) == PlanBlocks.count(wanted);
    }

    /** A bill as item targets, the most first. */
    public static List<ItemTarget> list(Map<Item, Integer> items) {
        List<ItemTarget> out = new ArrayList<>();
        items.entrySet().stream().sorted(Map.Entry.<Item, Integer>comparingByValue().reversed())
                .forEach(entry -> out.add(new Cost(entry.getKey(), entry.getValue()).target()));
        return out;
    }
}
