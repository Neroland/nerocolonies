package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.ColonyStyles;

/**
 * Building styles: the style file decodes, a look takes over a building's layout and (optionally) its
 * materials while every gameplay field stays the base blueprint's, a look with a different footprint is
 * refused, and the run-time lookup falls back to the standard look whenever a style has nothing to say.
 * No registry is touched: palettes are only read as text here.
 */
class ColonyStyleTest {

    private static final Identifier COTTAGE = Identifier.fromNamespaceAndPath("nerocolonies", "neran_cottage");
    private static final Identifier FRONTIER = Identifier.fromNamespaceAndPath("mypack", "frontier");
    private static final Identifier NEXT = Identifier.fromNamespaceAndPath("nerocolonies", "neran_cottage_2");

    /** A 3 x 2 cottage with gameplay fields off their defaults, so a lost field shows. */
    private static Blueprint cottage() {
        Blueprint.Grid grid = Blueprint.grid(Map.of('#', "minecraft:oak_planks"),
                List.of(List.of("###", "###"))).getOrThrow();
        return new Blueprint(COTTAGE, "blueprint.nerocolonies.neran_cottage", Blueprint.Category.HOUSING, 10, 6,
                Optional.of(Identifier.fromNamespaceAndPath("nerocolonies", "habitation/shelter")), grid.palette(),
                grid.layout(), List.of(new ItemTarget(Optional.of(Identifier.withDefaultNamespace("oak_planks")),
                        Optional.empty(), 24)),
                grid.width(), grid.depth(), grid.height(), ColonyStage.SETTLED, Optional.of(NEXT), 1,
                List.of(Identifier.fromNamespaceAndPath("nerocolonies", "farmer")), new Blueprint.Capacity(2, 0, 0),
                List.of("sleep"), Optional.empty(), true, List.of("lunar_outpost"));
    }

    private static Blueprint.Grid grid(List<List<String>> layers) {
        return Blueprint.grid(Map.of('S', "minecraft:spruce_planks"), layers).getOrThrow();
    }

    @Test
    @DisplayName("A style file decodes its name, icon and every building's look")
    void decodesStyleFile() {
        String json = """
                {
                  "name": "Frontier",
                  "icon": "minecraft:spruce_log",
                  "buildings": {
                    "nerocolonies:neran_cottage": { "structure": "mypack:frontier/cottage" },
                    "nerocolonies:farm_plot": {
                      "palette": { "S": "minecraft:spruce_planks" },
                      "layers": [ [ "SSS" ] ],
                      "materials": [ { "tag": "minecraft:planks", "count": 3 } ]
                    }
                  }
                }
                """;
        ColonyStyle style = ColonyStyle.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()
                .withId(FRONTIER);
        assertEquals("Frontier", style.nameKey());
        assertEquals(Optional.of(Identifier.withDefaultNamespace("spruce_log")), style.icon());
        assertEquals(2, style.looks().size());
        ColonyStyle.Look cottage = style.looks().get(COTTAGE);
        assertTrue(cottage.usesStructure());
        assertTrue(cottage.materials().isEmpty(), "no materials given means the blueprint's own bill");
        ColonyStyle.Look farm = style.looks().get(Identifier.fromNamespaceAndPath("nerocolonies", "farm_plot"));
        assertFalse(farm.usesStructure());
        assertEquals(1, farm.materials().orElseThrow().size());
        assertTrue(style.variants().isEmpty(), "variants are filled in by validation, not by the codec");
    }

    @Test
    @DisplayName("A building with neither layers nor a structure is a decode error")
    void lookNeedsALayout() {
        DataResult<ColonyStyle.Look> result = ColonyStyle.Look.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{ \"palette\": { \"S\": \"minecraft:stone\" } }"));
        assertTrue(result.error().isPresent());
    }

    @Test
    @DisplayName("Without a name, a style's name key is derived from its id")
    void derivedNameKey() {
        ColonyStyle style = new ColonyStyle(FRONTIER, "", "", Optional.empty(), Map.of(), Map.of(), Map.of());
        assertEquals("style.mypack.frontier", style.nameKey());
    }

    @Test
    @DisplayName("A look swaps the layout and keeps every gameplay field and the id")
    void applyKeepsGameplay() {
        Blueprint base = cottage();
        Blueprint styled = ColonyStyle.apply(base, grid(List.of(List.of("SSS", "SSS"), List.of("S S", "   "))),
                Optional.empty()).getOrThrow();
        assertEquals(base.id(), styled.id());
        assertEquals(base.category(), styled.category());
        assertEquals(base.stage(), styled.stage());
        assertEquals(base.priority(), styled.priority());
        assertEquals(base.max(), styled.max());
        assertEquals(base.research(), styled.research());
        assertEquals(base.upgradeTo(), styled.upgradeTo());
        assertEquals(base.unlocks(), styled.unlocks());
        assertEquals(base.roles(), styled.roles());
        assertEquals(base.capacity(), styled.capacity());
        assertEquals(base.colonyTypes(), styled.colonyTypes());
        assertEquals(base.materials(), styled.materials(), "no materials in the look keeps the blueprint's");
        assertEquals(2, styled.height(), "height may differ");
        assertEquals("minecraft:spruce_planks", styled.palette().get('S'));
    }

    @Test
    @DisplayName("A look's own materials replace the blueprint's bill")
    void applyReplacesMaterials() {
        List<ItemTarget> bill = List.of(new ItemTarget(Optional.empty(),
                Optional.of(Identifier.withDefaultNamespace("logs")), 5));
        Blueprint styled = ColonyStyle.apply(cottage(), grid(List.of(List.of("SSS", "SSS"))), Optional.of(bill))
                .getOrThrow();
        assertEquals(bill, styled.materials());
    }

    @Test
    @DisplayName("A look with a different width or depth is refused")
    void footprintMustMatch() {
        assertTrue(ColonyStyle.apply(cottage(), grid(List.of(List.of("SSSS", "SSSS"))), Optional.empty())
                .error().isPresent());
        assertTrue(ColonyStyle.apply(cottage(), grid(List.of(List.of("SSS"))), Optional.empty())
                .error().isPresent());
    }

    @Test
    @DisplayName("The look lookup falls back to the standard blueprint whenever the style has nothing")
    void lookFallsBack() {
        Blueprint base = cottage();
        Blueprint variant = ColonyStyle.apply(base, grid(List.of(List.of("SSS", "SSS"))), Optional.empty())
                .getOrThrow();
        ColonyStyle frontier = new ColonyStyle(FRONTIER, "Frontier", "", Optional.empty(), Map.of(), Map.of(),
                Map.of(COTTAGE, variant));
        Map<Identifier, ColonyStyle> styles = Map.of(FRONTIER, frontier);

        assertSame(base, ColonyStyles.look(styles, base, null), "standard look");
        assertSame(variant, ColonyStyles.look(styles, base, FRONTIER), "the style's version");
        assertSame(base, ColonyStyles.look(styles, base, Identifier.fromNamespaceAndPath("mypack", "gone")),
                "a style that is no longer loaded");
        Blueprint other = base.withId(Identifier.fromNamespaceAndPath("nerocolonies", "barracks"));
        assertSame(other, ColonyStyles.look(styles, other, FRONTIER), "a building the style does not restyle");
    }

    @Test
    @DisplayName("A block swap rewrites matching palette entries and item materials, keeping properties")
    void swapBlocksRewritesPaletteAndMaterials() {
        Identifier planks = Identifier.withDefaultNamespace("oak_planks");
        Identifier acacia = Identifier.withDefaultNamespace("acacia_planks");
        Blueprint.Grid grid = Blueprint.grid(Map.of('#', "minecraft:oak_planks", 's',
                "minecraft:oak_stairs[facing=north]", 'g', "minecraft:glass"), List.of(List.of("#sg", "###")))
                .getOrThrow();
        Blueprint base = cottage().withGrid(grid);
        Map<Identifier, Identifier> swap = Map.of(planks, acacia,
                Identifier.withDefaultNamespace("oak_stairs"), Identifier.withDefaultNamespace("acacia_stairs"));
        Blueprint swapped = ColonyStyle.swapBlocks(base, swap);
        assertEquals("minecraft:acacia_planks", swapped.palette().get('#'));
        assertEquals("minecraft:acacia_stairs[facing=north]", swapped.palette().get('s'));
        assertEquals("minecraft:glass", swapped.palette().get('g'), "a block not in the swap is kept");
        assertEquals(Optional.of(acacia), swapped.materials().get(0).item(), "item materials are swapped too");
        assertEquals(base.layout(), swapped.layout());
        assertEquals(base.id(), swapped.id());
        assertEquals(base.capacity(), swapped.capacity());
    }

    @Test
    @DisplayName("A block swap that matches nothing leaves the building as it is")
    void swapBlocksNoMatch() {
        Blueprint base = cottage();
        assertSame(base, ColonyStyle.swapBlocks(base, Map.of(Identifier.withDefaultNamespace("stone"),
                Identifier.withDefaultNamespace("deepslate"))));
        assertSame(base, ColonyStyle.swapBlocks(base, Map.of()));
    }

    @Test
    @DisplayName("A style file decodes its block swap")
    void decodesBlockSwap() {
        ColonyStyle style = ColonyStyle.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{ \"blocks\": { \"minecraft:stone_bricks\": \"minecraft:cut_sandstone\" } }")).getOrThrow();
        assertEquals(Identifier.withDefaultNamespace("cut_sandstone"),
                style.blocks().get(Identifier.withDefaultNamespace("stone_bricks")));
        assertTrue(style.looks().isEmpty());
    }
}
