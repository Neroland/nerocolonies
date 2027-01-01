package za.co.neroland.nerocolonies.colony.orders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;

/** The steps that fill an order: stock first, parts of parts, no circles, and a plain word on what is missing. */
class OrderPlannerTest {

    private static final Identifier HALL = Identifier.fromNamespaceAndPath("nerocolonies", "workshop_hall");
    private static final Identifier BUILDER = Identifier.fromNamespaceAndPath("nerocolonies", "builder");

    private final Map<Identifier, List<MakingRecipe>> book = new HashMap<>();
    private final Map<Identifier, Integer> stock = new HashMap<>();

    private static Identifier id(String path) {
        return Identifier.withDefaultNamespace(path);
    }

    private static MakingRecipe.Ingredient in(int count, String... options) {
        return new MakingRecipe.Ingredient(java.util.Arrays.stream(options).map(OrderPlannerTest::id).toList(), count);
    }

    private void recipe(String output, int count, MakingRecipe.Ingredient... inputs) {
        add(new MakingRecipe(MakingRecipe.Kind.CRAFT, BUILDER, Set.of(HALL), List.of(inputs),
                Optional.empty(), id(output), count, 0L));
    }

    private void smelt(String output, String input) {
        add(new MakingRecipe(MakingRecipe.Kind.SMELT, BUILDER, Set.of(HALL), List.of(in(1, input)),
                Optional.of(in(1, "coal", "charcoal")), id(output), 1, 0L));
    }

    private void add(MakingRecipe recipe) {
        this.book.computeIfAbsent(recipe.output(), key -> new ArrayList<>()).add(recipe);
    }

    private OrderPlanner.Plan plan(Order... orders) {
        return OrderPlanner.plan(List.of(orders), item -> this.book.getOrDefault(item, List.of()),
                new OrderPlanner.Stock(this.stock, this.stock, Map.of(), Map.of()));
    }

    private static Order once(long id, String item, int count) {
        return new Order(id, id(item), count, false, 0);
    }

    private static Order keep(long id, String item, int count) {
        return new Order(id, id(item), count, true, 0);
    }

    private static String told(OrderPlanner.Plan plan) {
        StringBuilder out = new StringBuilder();
        for (OrderPlanner.Step step : plan.steps()) {
            out.append(step.order()).append(':').append(step.recipe().output().getPath()).append('x')
                    .append(step.runs()).append('/').append(step.ready()).append(step.last() ? "! " : " ");
        }
        return out.toString().trim();
    }

    private void pickaxes() {
        recipe("iron_pickaxe", 1, in(3, "iron_ingot"), in(2, "stick"));
        recipe("stick", 4, in(2, "oak_planks"));
        recipe("oak_planks", 4, in(1, "oak_log"));
        smelt("iron_ingot", "raw_iron");
    }

    @Test
    @DisplayName("Parts of parts come before the thing itself")
    void stepsInOrder() {
        pickaxes();
        this.stock.putAll(Map.of(id("oak_log"), 4, id("raw_iron"), 6, id("coal"), 1));
        OrderPlanner.Plan plan = plan(once(1, "iron_pickaxe", 2));
        assertEquals("1:iron_ingotx6/6 1:oak_planksx1/1 1:stickx1/0 1:iron_pickaxex2/0!", told(plan));
        assertTrue(plan.missing().isEmpty());
    }

    @Test
    @DisplayName("What is in stock is used before anything is made")
    void stockFirst() {
        pickaxes();
        this.stock.putAll(Map.of(id("iron_ingot"), 3, id("stick"), 2, id("oak_log"), 4));
        assertEquals("1:iron_pickaxex1/1!", told(plan(once(1, "iron_pickaxe", 1))));
    }

    @Test
    @DisplayName("Two orders share one stock, the first in the list first")
    void sharedStock() {
        pickaxes();
        this.stock.putAll(Map.of(id("iron_ingot"), 3, id("stick"), 8));
        OrderPlanner.Plan plan = plan(once(1, "iron_pickaxe", 1), once(2, "iron_pickaxe", 1));
        assertTrue(plan.missing(1).isEmpty());
        assertEquals(3, plan.missing(2).stream().mapToInt(OrderPlanner.Missing::count).sum());
    }

    @Test
    @DisplayName("A part that runs short is made as far as it goes, and the rest is missing")
    void shortOfParts() {
        pickaxes();
        this.stock.putAll(Map.of(id("raw_iron"), 2, id("coal"), 1, id("stick"), 2));
        OrderPlanner.Plan plan = plan(once(1, "iron_pickaxe", 1));
        assertEquals("1:iron_ingotx2/2 1:iron_pickaxex1/0!", told(plan));
        assertEquals(1, plan.missing().size());
        assertEquals(1, plan.missing().get(0).count());
        assertEquals(id("iron_ingot"), plan.missing().get(0).what().options().get(0));
    }

    @Test
    @DisplayName("One piece of fuel lasts eight runs")
    void fuel() {
        smelt("iron_ingot", "raw_iron");
        this.stock.putAll(Map.of(id("raw_iron"), 20, id("charcoal"), 2));
        OrderPlanner.Plan plan = plan(once(1, "iron_ingot", 20));
        assertEquals("1:iron_ingotx20/16!", told(plan));
        assertEquals(1, plan.missing().get(0).count());
    }

    @Test
    @DisplayName("Ingots and blocks do not go round in circles")
    void noCircles() {
        recipe("iron_block", 1, in(9, "iron_ingot"));
        recipe("iron_ingot", 9, in(1, "iron_block"));
        OrderPlanner.Plan empty = plan(once(1, "iron_block", 1));
        assertEquals(9, empty.missing().get(0).count());
        assertEquals("1:iron_blockx1/0!", told(empty));

        // Two "keep" orders leave each other's stock alone.
        this.stock.putAll(Map.of(id("iron_ingot"), 9, id("iron_block"), 1));
        OrderPlanner.Plan both = plan(keep(1, "iron_ingot", 18), keep(2, "iron_block", 2));
        assertTrue(both.steps().stream().allMatch(step -> step.ready() == 0), told(both));
    }

    @Test
    @DisplayName("A keep order only makes what is short")
    void keepInStock() {
        pickaxes();
        this.stock.putAll(Map.of(id("stick"), 30, id("oak_planks"), 64));
        assertEquals("1:stickx1/1!", told(plan(keep(1, "stick", 32))));
        assertEquals("", told(plan(keep(1, "stick", 30))));
    }

    @Test
    @DisplayName("The recipe that lacks least is the one worked by")
    void bestRecipe() {
        recipe("stick", 4, in(2, "oak_planks"));
        recipe("stick", 1, in(2, "bamboo"));
        this.stock.put(id("bamboo"), 8);
        assertEquals("1:stickx4/4!", told(plan(once(1, "stick", 4))));
    }

    @Test
    @DisplayName("Something nobody here can make is said to be so")
    void unknown() {
        OrderPlanner.Plan plan = plan(once(5, "elytra", 1));
        assertEquals(Set.of(5L), plan.unknown());
        assertTrue(plan.steps().isEmpty());
    }

    @Test
    @DisplayName("A long chain of parts ends, and a wide one stays within its limits")
    void limits() {
        for (int i = 0; i < 40; i++) {
            recipe("part_" + i, 1, in(1, "part_" + (i + 1)), in(1, "part_" + (i + 2)));
        }
        OrderPlanner.Plan plan = plan(once(1, "part_0", 64));
        assertTrue(plan.steps().size() <= OrderPlanner.MAX_STEPS + 1, told(plan));
        assertFalse(plan.missing().isEmpty());
    }

    @Test
    @DisplayName("What orders must leave alone comes off the largest stock first")
    void reserves() {
        Map<Identifier, Integer> spare = new HashMap<>(Map.of(id("bread"), 10, id("carrot"), 30));
        OrderReserves.hold(spare, List.of(id("bread"), id("carrot"), id("apple")), 35);
        assertEquals(Map.of(id("bread"), 5, id("carrot"), 0), spare);
    }

    @Test
    @DisplayName("An order reads back as it was saved, and its numbers stay within reason")
    void orderCodec() {
        for (Order order : List.of(new Order(3, id("bread"), 16, false, 5), keep(4, "stick", 64))) {
            JsonElement saved = Order.CODEC.encodeStart(JsonOps.INSTANCE, order).result().orElseThrow();
            assertEquals(order, Order.CODEC.parse(JsonOps.INSTANCE, saved).result().orElseThrow());
        }
        assertEquals(16, new Order(1, id("bread"), 16, false, 99).made());
        assertEquals(0, new Order(1, id("bread"), 16, true, 9).made());
        assertTrue(new Order(1, id("bread"), 16, false, 16).done());
        assertEquals(1, new Order(1, id("bread"), -4, false, 0).count());
    }
}
