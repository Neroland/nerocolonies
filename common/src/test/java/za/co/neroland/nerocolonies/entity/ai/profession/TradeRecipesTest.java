package za.co.neroland.nerocolonies.entity.ai.profession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The conversion tables behind the Cook, Researcher, Toolsmith and Farmer. */
class TradeRecipesTest {

    @Test
    @DisplayName("every conversion has inputs, a different output and a positive count")
    void conversionsAreSane() {
        for (TradeRecipes.Conversion c : TradeRecipes.COOKING) {
            check(c);
        }
        for (Map.Entry<String, TradeRecipes.Conversion> e : TradeRecipes.RESEARCH_PREP.entrySet()) {
            check(e.getValue());
            assertEquals(e.getKey(), e.getValue().output(), "research prep is keyed by its output");
        }
    }

    private static void check(TradeRecipes.Conversion c) {
        assertFalse(c.inputs().isEmpty());
        assertTrue(c.count() > 0);
        for (TradeRecipes.Part part : c.inputs()) {
            assertTrue(part.count() > 0);
            assertFalse(part.item().equals(c.output()), "a conversion never makes its own input");
            assertFalse(part.item().contains(":"), "vanilla item paths only");
        }
    }

    @Test
    @DisplayName("shipped trade tools cost their vanilla recipe; anything else one iron ingot")
    void toolCosts() {
        assertEquals(2, TradeRecipes.toolCost("minecraft", "iron_hoe").get(0).count());
        assertEquals(3, TradeRecipes.toolCost("minecraft", "iron_pickaxe").get(0).count());
        assertEquals("paper", TradeRecipes.toolCost("minecraft", "book").get(0).item());
        assertSame(TradeRecipes.FALLBACK_TOOL_COST, TradeRecipes.toolCost("minecraft", "diamond_hoe"));
        assertSame(TradeRecipes.FALLBACK_TOOL_COST, TradeRecipes.toolCost("othermod", "iron_hoe"));
        for (String tool : new String[] {"iron_hoe", "iron_axe", "iron_pickaxe", "iron_shovel", "iron_sword"}) {
            assertNotNull(TradeRecipes.TOOL_COSTS.get(tool), tool);
        }
    }

    @Test
    @DisplayName("every seed grows a crop, and every crop replants from that seed")
    void seedsRoundTrip() {
        for (TradeRecipes.Part seed : TradeRecipes.SEEDS) {
            String crop = TradeRecipes.cropFor(seed.item());
            assertNotNull(crop, seed.item());
            assertEquals(seed.item(), TradeRecipes.seedFor(crop));
        }
        assertEquals(null, TradeRecipes.cropFor("stick"));
        assertEquals(null, TradeRecipes.seedFor("melon_stem"));
    }

    private static java.util.function.ToIntFunction<String> stock(Map<String, Integer> counts) {
        return item -> counts.getOrDefault(item, 0);
    }

    @Test
    @DisplayName("milling and masonry batches are sane, and every product is capped")
    void batchesAreSane() {
        for (TradeRecipes.Batch b : TradeRecipes.MILLING) {
            check(b.conversion());
            assertEquals(TradeRecipes.MILLER_CAP, b.cap());
            assertTrue(b.reserve() >= 0);
        }
        for (TradeRecipes.Batch b : TradeRecipes.MASONRY) {
            check(b.conversion());
            assertEquals(TradeRecipes.MASON_CAP, b.cap());
        }
        assertEquals(TradeRecipes.COBBLESTONE_RESERVE, TradeRecipes.MASONRY.get(0).reserve(),
                "the cobblestone reserve is kept for building and paving");
    }

    @Test
    @DisplayName("the Miller keeps a reserve of each input and stops at the cap")
    void millerPick() {
        assertNull(TradeRecipes.pick(TradeRecipes.MILLING, stock(Map.of())), "nothing in store");
        assertNull(TradeRecipes.pick(TradeRecipes.MILLING, stock(Map.of("wheat", 18))),
                "18 wheat leaves 16 kept back and only 2 to mill");
        TradeRecipes.Batch bread = TradeRecipes.pick(TradeRecipes.MILLING, stock(Map.of("wheat", 19)));
        assertNotNull(bread);
        assertEquals("bread", bread.conversion().output());
        assertNull(TradeRecipes.pick(TradeRecipes.MILLING,
                stock(Map.of("wheat", 100, "bread", TradeRecipes.MILLER_CAP))), "bread is at its cap");
        TradeRecipes.Batch meal = TradeRecipes.pick(TradeRecipes.MILLING,
                stock(Map.of("wheat", 100, "bread", TradeRecipes.MILLER_CAP, "bone", 5)));
        assertNotNull(meal);
        assertEquals("bone_meal", meal.conversion().output(), "falls through to the next batch");
    }

    @Test
    @DisplayName("the Mason keeps its cobblestone reserve, caps its products and makes the style's paving")
    void masonPick() {
        int reserve = TradeRecipes.COBBLESTONE_RESERVE;
        assertNull(TradeRecipes.pick(TradeRecipes.MASONRY, stock(Map.of("cobblestone", reserve))),
                "the reserve is never cut");
        TradeRecipes.Batch bricks = TradeRecipes.pick(TradeRecipes.MASONRY, stock(Map.of("cobblestone", reserve + 1)));
        assertNotNull(bricks);
        assertEquals("stone_bricks", bricks.conversion().output());
        TradeRecipes.Batch clay = TradeRecipes.pick(TradeRecipes.MASONRY,
                stock(Map.of("cobblestone", 500, "stone_bricks", TradeRecipes.MASON_CAP, "clay_ball", 4)));
        assertNotNull(clay);
        assertEquals("bricks", clay.conversion().output());
        assertNull(TradeRecipes.pavingBatch("cobblestone"), "cobblestone paving is gathered, not made");
        TradeRecipes.Batch sandstone = TradeRecipes.pavingBatch("sandstone");
        assertNotNull(sandstone);
        assertEquals("sandstone", sandstone.conversion().output());
        assertEquals(TradeRecipes.MASON_CAP, sandstone.cap());
    }

    @Test
    @DisplayName("the Fisher's and Rancher's tools have a crafting cost")
    void newTools() {
        assertTrue(TradeRecipes.TOOL_COSTS.containsKey("fishing_rod"));
        assertTrue(TradeRecipes.TOOL_COSTS.containsKey("shears"));
    }
}
