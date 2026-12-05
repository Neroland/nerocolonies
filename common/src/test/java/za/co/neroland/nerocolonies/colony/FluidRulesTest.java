package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Fluid clearing rules: what a cell holds, what is taken away, the band and wet buildings. */
class FluidRulesTest {

    @Test
    @DisplayName("a cell's fluid kind is read in order: none, liquid, waterlogged, plant, other")
    void kinds() {
        assertEquals(FluidRules.Kind.NONE, FluidRules.kind(false, true, true, true));
        assertEquals(FluidRules.Kind.LIQUID, FluidRules.kind(true, true, false, true));
        assertEquals(FluidRules.Kind.WATERLOGGED, FluidRules.kind(true, false, true, false));
        assertEquals(FluidRules.Kind.PLANT, FluidRules.kind(true, false, false, true));
        assertEquals(FluidRules.Kind.OTHER, FluidRules.kind(true, false, false, false));
    }

    @Test
    @DisplayName("open water and lava, and water plants, are taken away when nothing feeds them")
    void removesLiquids() {
        assertEquals(FluidRules.Action.REMOVE,
                FluidRules.decide(FluidRules.Kind.LIQUID, true, false, false, false, false));
        assertEquals(FluidRules.Action.REMOVE,
                FluidRules.decide(FluidRules.Kind.PLANT, true, false, false, false, false));
    }

    @Test
    @DisplayName("never outside the claim, never protected or a block entity, never fed fluid, never a blueprint cell")
    void landRules() {
        assertEquals(FluidRules.Action.LEAVE,
                FluidRules.decide(FluidRules.Kind.LIQUID, false, false, false, false, false));
        assertEquals(FluidRules.Action.LEAVE,
                FluidRules.decide(FluidRules.Kind.LIQUID, true, true, false, false, false));
        assertEquals(FluidRules.Action.LEAVE,
                FluidRules.decide(FluidRules.Kind.LIQUID, true, false, true, false, false));
        assertEquals(FluidRules.Action.LEAVE,
                FluidRules.decide(FluidRules.Kind.LIQUID, true, false, false, true, false));
        assertEquals(FluidRules.Action.LEAVE,
                FluidRules.decide(FluidRules.Kind.OTHER, true, false, false, false, false));
        assertEquals(FluidRules.Action.LEAVE,
                FluidRules.decide(FluidRules.Kind.NONE, true, false, false, false, false));
        assertEquals(FluidRules.Action.LEAVE, FluidRules.decide(null, true, false, false, false, false));
    }

    @Test
    @DisplayName("only the building's own waterlogged block is drained")
    void waterlogged() {
        assertEquals(FluidRules.Action.DRAIN,
                FluidRules.decide(FluidRules.Kind.WATERLOGGED, true, false, true, true, true));
        assertEquals(FluidRules.Action.LEAVE,
                FluidRules.decide(FluidRules.Kind.WATERLOGGED, true, false, false, false, false));
        assertEquals(FluidRules.Action.LEAVE,
                FluidRules.decide(FluidRules.Kind.WATERLOGGED, false, false, false, true, true));
        assertEquals(FluidRules.Action.LEAVE,
                FluidRules.decide(FluidRules.Kind.WATERLOGGED, true, true, false, true, true));
    }

    @Test
    @DisplayName("fluid past the band or the claim, or that the colony leaves, feeds its neighbour")
    void feeding() {
        assertFalse(FluidRules.feeds(false, false, false, FluidRules.Kind.NONE, false));
        assertTrue(FluidRules.feeds(true, false, true, FluidRules.Kind.LIQUID, false));
        assertTrue(FluidRules.feeds(true, true, false, FluidRules.Kind.LIQUID, false));
        assertTrue(FluidRules.feeds(true, true, true, FluidRules.Kind.LIQUID, true));
        assertTrue(FluidRules.feeds(true, true, true, FluidRules.Kind.WATERLOGGED, false));
        assertTrue(FluidRules.feeds(true, true, true, FluidRules.Kind.OTHER, false));
        assertFalse(FluidRules.feeds(true, true, true, FluidRules.Kind.LIQUID, false));
        assertFalse(FluidRules.feeds(true, true, true, FluidRules.Kind.PLANT, false));
    }

    @Test
    @DisplayName("the band is the footprint grown by the margin, every cell once, top layer first")
    void band() {
        int sizeX = 3;
        int sizeZ = 2;
        int height = 2;
        int margin = FluidRules.MARGIN;
        int size = FluidRules.bandSize(sizeX, sizeZ, height, margin);
        assertEquals(5 * 4 * 2, size);
        assertArrayEquals(new int[] {-1, 1, -1}, FluidRules.bandCell(0, sizeX, sizeZ, height, margin));
        assertArrayEquals(new int[] {3, 0, 2}, FluidRules.bandCell(size - 1, sizeX, sizeZ, height, margin));
        assertNull(FluidRules.bandCell(size, sizeX, sizeZ, height, margin));
        assertNull(FluidRules.bandCell(-1, sizeX, sizeZ, height, margin));
        Set<String> seen = new HashSet<>();
        int lastY = Integer.MAX_VALUE;
        for (int i = 0; i < size; i++) {
            int[] cell = FluidRules.bandCell(i, sizeX, sizeZ, height, margin);
            assertTrue(FluidRules.inBand(cell[0], cell[1], cell[2], sizeX, sizeZ, height, margin));
            assertTrue(cell[1] <= lastY, "top down");
            lastY = cell[1];
            assertTrue(seen.add(cell[0] + "," + cell[1] + "," + cell[2]));
        }
        assertFalse(FluidRules.inBand(-2, 0, 0, sizeX, sizeZ, height, margin));
        assertFalse(FluidRules.inBand(4, 0, 0, sizeX, sizeZ, height, margin));
        assertFalse(FluidRules.inBand(0, 2, 0, sizeX, sizeZ, height, margin));
        assertFalse(FluidRules.inBand(0, -1, 0, sizeX, sizeZ, height, margin));
        assertTrue(FluidRules.inFootprint(0, 0, sizeX, sizeZ));
        assertFalse(FluidRules.inFootprint(-1, 0, sizeX, sizeZ));
        assertFalse(FluidRules.inFootprint(0, 2, sizeX, sizeZ));
        assertEquals(0, FluidRules.bandSize(0, 2, 2, 1));
    }

    @Test
    @DisplayName("a blueprint that places water, lava, a water plant or a waterlogged block keeps its fluids")
    void wetBuildings() {
        assertTrue(FluidRules.wetText("minecraft:water"));
        assertTrue(FluidRules.wetText("minecraft:lava[level=0]"));
        assertTrue(FluidRules.wetText("water"));
        assertTrue(FluidRules.wetText("minecraft:seagrass"));
        assertTrue(FluidRules.wetText("minecraft:oak_stairs[facing=north,waterlogged=true]"));
        assertFalse(FluidRules.wetText("minecraft:oak_stairs[facing=north,waterlogged=false]"));
        assertFalse(FluidRules.wetText("minecraft:water_cauldron"));
        assertFalse(FluidRules.wetText("minecraft:air"));
        assertFalse(FluidRules.wetText(null));
        assertTrue(FluidRules.wetPalette(List.of("minecraft:stone", "minecraft:water")));
        assertFalse(FluidRules.wetPalette(List.of("minecraft:stone", "minecraft:oak_planks")));
        assertFalse(FluidRules.wetPalette(null));
    }
}
