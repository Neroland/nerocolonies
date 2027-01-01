package za.co.neroland.nerocolonies.colony.designs;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerolandcore.plan.PlanBlocks;
import za.co.neroland.nerolandcore.plan.PlanLimits;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.content.Blueprint;

/** DEV ONLY: what designs cost, checked with the real blocks of a running game. Called by the design game test. */
public final class DesignBlockChecks {

    private DesignBlockChecks() {
    }

    /** Runs every check; throws at the first that fails. */
    public static void run(ServerLevel level) {
        doorsAndBedsAreWholeAndPaidOnce();
        blocksOfSeveralItemsCostAllOfThem();
        whatIsLeftShrinksFromTheWholeBillToNothing();
        theNextLevelPaysOnlyForWhatIsNew();
        aDesignWithVeryManyKindsKeepsThemApart();
        nothingDropsMoreThanItCosts(level);
    }

    /**
     * Every state of every block, as a stranger's code could name it: once it is laid, breaking it with any tool gives
     * back no more of its own item than it cost, and nothing that a freshly placed one would not give.
     */
    private static void nothingDropsMoreThanItCosts(ServerLevel level) {
        ItemStack silk = new ItemStack(Items.NETHERITE_PICKAXE);
        silk.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        List<ItemStack> tools = List.of(ItemStack.EMPTY, new ItemStack(Items.NETHERITE_PICKAXE),
                new ItemStack(Items.NETHERITE_AXE), new ItemStack(Items.NETHERITE_SHOVEL),
                new ItemStack(Items.NETHERITE_HOE), new ItemStack(Items.SHEARS), silk);
        Set<String> wrong = new java.util.TreeSet<>();
        int looked = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            Set<BlockState> laid = new HashSet<>();
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                Plan plan = new Plan.Builder().add(0, 0, 0, DesignBlueprints.text(state)).build(0, PlanLimits.LARGEST)
                        .plan();
                BlockState read = plan == null ? null : PlanBlocks.states(plan).get(0);
                if (read != null && DesignCheck.allowed(read)) {
                    laid.add(read);
                }
            }
            List<Set<Item>> usuals = new ArrayList<>();
            for (ItemStack tool : laid.isEmpty() ? List.<ItemStack>of() : tools) {
                Set<Item> usual = new HashSet<>();
                for (int i = 0; i < 30; i++) {
                    drops(level, block.defaultBlockState(), tool).forEach(stack -> usual.add(stack.getItem()));
                }
                usuals.add(usual);
            }
            for (BlockState state : laid) {
                looked++;
                DesignCosts.Cost cost = Objects.requireNonNull(DesignCosts.of(state));
                for (ItemStack tool : tools) {
                    Set<Item> usual = usuals.get(tools.indexOf(tool));
                    for (int i = 0; i < 4; i++) {
                        int own = 0;
                        for (ItemStack stack : drops(level, state, tool)) {
                            if (stack.is(cost.item())) {
                                own += stack.getCount();
                            } else if (!usual.contains(stack.getItem())
                                    && !mayGive(level, block.defaultBlockState(), tool, stack.getItem())) {
                                wrong.add(BuiltInRegistries.BLOCK.getKey(block) + " gives "
                                        + BuiltInRegistries.ITEM.getKey(stack.getItem()));
                            }
                        }
                        if (own > cost.count()) {
                            wrong.add(state + " costs " + cost.count() + " and gives " + own);
                        }
                    }
                }
            }
        }
        System.out.println("[design-check] looked at " + looked + " block states");
        check(wrong.isEmpty(), "blocks that would make items out of nothing: " + wrong);
    }

    /** What breaking a block by hand gives: its other half falls without a tool. */
    private static List<ItemStack> drops(ServerLevel level, BlockState state, ItemStack tool) {
        List<ItemStack> out = new ArrayList<>(Block.getDrops(state, level, BlockPos.ZERO, null, (Entity) null, tool));
        for (PlanBlocks.Part part : PlanBlocks.parts(state)) {
            if (part.state() != state) {
                out.addAll(Block.getDrops(part.state(), level, BlockPos.ZERO, null, (Entity) null, ItemStack.EMPTY));
            }
        }
        return out;
    }

    /** Whether a freshly placed block may give this as well, however rarely. */
    private static boolean mayGive(ServerLevel level, BlockState fresh, ItemStack tool, Item item) {
        for (int i = 0; i < 20_000; i++) {
            if (drops(level, fresh, tool).stream().anyMatch(stack -> stack.is(item))) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------------------

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError("[design-check] " + what);
        }
    }

    private static void assertTrue(boolean ok, String what) {
        check(ok, what);
    }

    private static void assertTrue(boolean ok) {
        check(ok, "the bill grew");
    }

    private static void assertEquals(Object wanted, Object found) {
        check(Objects.equals(wanted, found), "expected " + wanted + ", found " + found);
    }

    private static void assertEquals(Object wanted, Object found, String what) {
        check(Objects.equals(wanted, found), what + ": expected " + wanted + ", found " + found);
    }

    /** A floor of sixteen stone blocks. */
    private static Plan.Builder floor() {
        Plan.Builder builder = new Plan.Builder();
        for (int i = 0; i < 16; i++) {
            builder.add(i % 4, 0, i / 4, "minecraft:stone");
        }
        return builder;
    }

    private static Blueprint blueprint(Plan.Builder builder) {
        Plan plan = Objects.requireNonNull(builder.build(0, PlanLimits.LARGEST).plan());
        return Objects.requireNonNull(DesignBlueprints.blueprint(
                Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "own/1/1"), "Test", Design.Purpose.HOME, null,
                null, 1, null, plan));
    }

    private static void doorsAndBedsAreWholeAndPaidOnce() {
        for (String facing : List.of("north", "south", "east", "west")) {
            Blueprint blueprint = blueprint(floor()
                    .add(0, 1, 3, "minecraft:oak_door[facing=" + facing + ",half=lower]")
                    .add(2, 1, 2, "minecraft:red_bed[facing=" + facing + ",part=foot]")
                    .add(0, 1, 0, "minecraft:sunflower[half=lower]").add(3, 1, 3, "minecraft:stone")
                    .add(3, 2, 3, "minecraft:stone"));
            Map<Item, Integer> bill = DesignCosts.total(blueprint);
            assertEquals(Map.of(Items.STONE, 18, Items.OAK_DOOR, 1, BuiltInRegistries.ITEM.getValue(
                    Identifier.withDefaultNamespace("red_bed")), 1, Items.SUNFLOWER, 1), bill, facing);
            int halves = 0;
            for (BlockPos cell : blueprint.buildOrder()) {
                BlockState state = blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ());
                BlockPos other = state == null ? null : DesignCosts.otherHalf(state);
                if (other != null) {
                    halves++;
                    BlockPos there = cell.offset(other);
                    assertTrue(DesignCosts.isOtherHalf(blueprint.stateAt(there.getX(), there.getY(), there.getZ()),
                            state), facing);
                }
            }
            assertEquals(6, halves, facing);
        }
    }


    private static void blocksOfSeveralItemsCostAllOfThem() {
        Map<Item, Integer> bill = DesignCosts.total(blueprint(floor()
                .add(0, 1, 0, "minecraft:stone_slab[type=double]").add(1, 1, 0, "minecraft:stone_slab[type=top]")
                .add(2, 1, 0, "minecraft:candle[candles=4]").add(3, 1, 0, "minecraft:sea_pickle[pickles=3]")));
        assertEquals(3, bill.get(Items.STONE_SLAB));
        assertEquals(4, bill.get(Items.CANDLE));
        assertEquals(3, bill.get(Items.SEA_PICKLE));
    }


    private static void whatIsLeftShrinksFromTheWholeBillToNothing() {
        Blueprint blueprint = blueprint(floor().add(0, 1, 3, "minecraft:oak_door[half=lower]")
                .add(2, 1, 0, "minecraft:stone_slab[type=double]"));
        int cells = blueprint.buildOrder().size();
        int before = Integer.MAX_VALUE;
        for (int cursor = 0; cursor <= cells; cursor++) {
            int left = DesignCosts.left(blueprint, cursor, null).values().stream().mapToInt(Integer::intValue).sum();
            assertTrue(left <= before);
            before = left;
        }
        assertEquals(DesignCosts.total(blueprint), DesignCosts.left(blueprint, 0, null));
        assertEquals(0, before);
    }


    private static void theNextLevelPaysOnlyForWhatIsNew() {
        Blueprint before = blueprint(floor().add(0, 1, 0, "minecraft:stone_slab[type=bottom]")
                .add(1, 1, 0, "minecraft:oak_planks"));
        Blueprint next = blueprint(floor().add(0, 1, 0, "minecraft:stone_slab[type=double]")
                .add(1, 1, 0, "minecraft:bricks"));
        // The slab under a double slab goes back into storage, so both halves are paid.
        assertEquals(Map.of(Items.STONE_SLAB, 2, Items.BRICKS, 1), DesignCosts.forLevel(next, before));
        assertEquals(Map.of(), DesignCosts.forLevel(next, next));
    }


    private static void aDesignWithVeryManyKindsKeepsThemApart() {
        Plan.Builder many = new Plan.Builder();
        Set<String> laid = new HashSet<>();
        int n = 0;
        for (Block block : BuiltInRegistries.BLOCK) {
            if (n < Plan.MAX_KINDS && block.asItem() != Items.AIR
                    && PlanBlocks.copies(block.defaultBlockState())
                    && PlanBlocks.parts(block.defaultBlockState()).size() == 1) {
                many.add(n % 32, n / 1024, n / 32 % 32, BuiltInRegistries.BLOCK.getKey(block).toString());
                laid.add(BuiltInRegistries.BLOCK.getKey(block).toString());
                n++;
            }
        }
        Blueprint blueprint = blueprint(many);
        Set<String> there = new HashSet<>();
        for (BlockPos cell : blueprint.buildOrder()) {
            BlockState state = blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ());
            if (state != null) {
                there.add(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            }
        }
        assertEquals(laid, there);
    }

}
