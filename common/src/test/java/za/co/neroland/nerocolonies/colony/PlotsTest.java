package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.Blueprint;

/**
 * The pure geometry of plots: how much ground an upgrade chain reserves (and where the walk stops), where
 * each level sits in its plot under every rotation, and {@link Blueprint#unrotate} undoing
 * {@link Blueprint#rotate}. No registry is touched: the blueprints here have a size and no palette.
 */
class PlotsTest {

    private static final Rotation[] ALL = {
        Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90
    };

    private static final int MAX_FOOTPRINT = 32;
    private static final int MAX_HEIGHT = 40;

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("nerocolonies", path);
    }

    /** A blueprint with a size and an optional successor, and nothing else. */
    private static Blueprint sized(String path, int width, int depth, int height, String next) {
        return new Blueprint(id(path), "", Blueprint.Category.OTHER, 0, 1, Optional.empty(), Map.of(), List.of(),
                List.of(), width, depth, height, ColonyStage.SETTLED,
                next == null ? Optional.empty() : Optional.of(id(next)), 1, List.of(), Blueprint.Capacity.NONE,
                List.of(), Optional.empty(), true);
    }

    private static Map<Identifier, Blueprint> map(Blueprint... blueprints) {
        Map<Identifier, Blueprint> out = new LinkedHashMap<>();
        for (Blueprint blueprint : blueprints) {
            out.put(blueprint.id(), blueprint);
        }
        return out;
    }

    private static boolean quarterTurn(Rotation rotation) {
        return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
    }

    // --- the reserve ---------------------------------------------------------------

    @Test
    @DisplayName("A growing chain reserves its widest and deepest level")
    void reserveOfAGrowingChain() {
        Blueprint one = sized("farm", 5, 5, 2, "farm_2");
        Map<Identifier, Blueprint> all = map(one, sized("farm_2", 9, 7, 3, "farm_3"), sized("farm_3", 9, 13, 3, null));
        Plots.Reserve reserve = Plots.reserve(all, one, MAX_FOOTPRINT, MAX_HEIGHT);
        assertEquals(new Plots.Reserve(9, 13), reserve);
        assertTrue(Plots.grows(reserve, one));
    }

    @Test
    @DisplayName("A building with no upgrade, or a same-size one, reserves only its own footprint")
    void reserveWithoutGrowth() {
        Blueprint alone = sized("hut", 7, 5, 4, null);
        assertEquals(new Plots.Reserve(7, 5), Plots.reserve(map(alone), alone, MAX_FOOTPRINT, MAX_HEIGHT));
        Blueprint cottage = sized("cottage", 9, 7, 8, "cottage_2");
        Map<Identifier, Blueprint> all = map(cottage, sized("cottage_2", 9, 7, 11, null));
        Plots.Reserve reserve = Plots.reserve(all, cottage, MAX_FOOTPRINT, MAX_HEIGHT);
        assertEquals(new Plots.Reserve(9, 7), reserve);
        assertFalse(Plots.grows(reserve, cottage));
    }

    @Test
    @DisplayName("The walk stops at a level that shrinks on either axis")
    void stopsAtShrink() {
        Blueprint one = sized("a", 5, 5, 2, "b");
        Map<Identifier, Blueprint> all = map(one, sized("b", 9, 9, 2, "c"), sized("c", 7, 15, 2, "d"),
                sized("d", 15, 15, 2, null));
        assertEquals(new Plots.Reserve(9, 9), Plots.reserve(all, one, MAX_FOOTPRINT, MAX_HEIGHT));
        assertTrue(Plots.shrinks(all.get(id("b")), all.get(id("c"))));
        assertFalse(Plots.shrinks(all.get(id("a")), all.get(id("b"))));
    }

    @Test
    @DisplayName("The walk stops at a cycle and at a missing level")
    void stopsAtCycleAndMissing() {
        Blueprint a = sized("a", 5, 5, 2, "b");
        Map<Identifier, Blueprint> cycle = map(a, sized("b", 7, 7, 2, "a"));
        assertEquals(new Plots.Reserve(7, 7), Plots.reserve(cycle, a, MAX_FOOTPRINT, MAX_HEIGHT));
        Blueprint self = sized("self", 5, 5, 2, "self");
        assertEquals(new Plots.Reserve(5, 5), Plots.reserve(map(self), self, MAX_FOOTPRINT, MAX_HEIGHT));
        Blueprint orphan = sized("orphan", 5, 5, 2, "gone");
        assertEquals(new Plots.Reserve(5, 5), Plots.reserve(map(orphan), orphan, MAX_FOOTPRINT, MAX_HEIGHT));
    }

    @Test
    @DisplayName("The walk stops at a level over the server's footprint or height limit, or without a grid")
    void stopsAtLimits() {
        Blueprint a = sized("a", 5, 5, 2, "b");
        Map<Identifier, Blueprint> wide = map(a, sized("b", 9, 9, 2, "c"), sized("c", 33, 33, 2, null));
        assertEquals(new Plots.Reserve(9, 9), Plots.reserve(wide, a, MAX_FOOTPRINT, MAX_HEIGHT));
        assertEquals(new Plots.Reserve(33, 33), Plots.reserve(wide, a, 48, MAX_HEIGHT));
        Map<Identifier, Blueprint> tall = map(a, sized("b", 9, 9, 41, null));
        assertEquals(new Plots.Reserve(5, 5), Plots.reserve(tall, a, MAX_FOOTPRINT, MAX_HEIGHT));
        Map<Identifier, Blueprint> empty = map(a, sized("b", 0, 0, 0, null));
        assertEquals(new Plots.Reserve(5, 5), Plots.reserve(empty, a, MAX_FOOTPRINT, MAX_HEIGHT));
    }

    @Test
    @DisplayName("The walk follows at most nine levels")
    void stopsAfterNineLevels() {
        Map<Identifier, Blueprint> all = new LinkedHashMap<>();
        for (int i = 0; i < 12; i++) {
            all.put(id("l" + i), sized("l" + i, 3 + i, 3 + i, 2, "l" + (i + 1)));
        }
        Plots.Reserve reserve = Plots.reserve(all, all.get(id("l0")), MAX_FOOTPRINT, MAX_HEIGHT);
        assertEquals(3 + Plots.MAX_CHAIN - 1, reserve.width());
        assertEquals(3 + Plots.MAX_CHAIN - 1, reserve.depth());
    }

    // --- where a level sits --------------------------------------------------------

    @Test
    @DisplayName("Unturned, a level sits centred on X and flush with the front")
    void unturnedOffset() {
        assertEquals(new BlockPos(3, 0, 4), Plots.tierOffset(11, 7, 5, 3, Rotation.NONE));
        assertEquals(new BlockPos(4, 0, 8), Plots.tierOffset(13, 13, 5, 5, Rotation.NONE));
        assertEquals(BlockPos.ZERO, Plots.tierOffset(9, 7, 9, 7, Rotation.NONE));
    }

    @Test
    @DisplayName("Half-turned, the front faces north, so the level sits flush with the north edge")
    void halfTurnOffset() {
        assertEquals(new BlockPos(3, 0, 0), Plots.tierOffset(11, 7, 5, 3, Rotation.CLOCKWISE_180));
    }

    @Test
    @DisplayName("Under every rotation the level stays inside the plot, centred across the front and flush with it")
    void levelStaysInsideCentredAndFrontFlush() {
        int[][] sizes = {{11, 7, 5, 3}, {13, 13, 5, 5}, {17, 13, 9, 9}, {9, 9, 9, 9}, {15, 9, 7, 4}};
        for (int[] size : sizes) {
            int plotW = size[0];
            int plotD = size[1];
            int w = size[2];
            int d = size[3];
            int x0 = (plotW - w) / 2;
            int z0 = plotD - d;
            for (Rotation rotation : ALL) {
                BlockPos offset = Plots.tierOffset(plotW, plotD, w, d, rotation);
                int turnedW = quarterTurn(rotation) ? d : w;
                int turnedD = quarterTurn(rotation) ? w : d;
                int plotTurnedW = Plots.turnedWidth(plotW, plotD, rotation);
                int plotTurnedD = Plots.turnedDepth(plotW, plotD, rotation);
                assertTrue(offset.getX() >= 0 && offset.getX() + turnedW <= plotTurnedW, rotation + " X " + offset);
                assertTrue(offset.getZ() >= 0 && offset.getZ() + turnedD <= plotTurnedD, rotation + " Z " + offset);
                // Every cell of the level, placed in the plot and turned with it, lands in the turned
                // rectangle at the offset, and the level's own rotation agrees cell for cell.
                Set<BlockPos> cells = new HashSet<>();
                for (int x = 0; x < w; x++) {
                    for (int z = 0; z < d; z++) {
                        BlockPos inPlot = Blueprint.rotate(new BlockPos(x0 + x, 0, z0 + z), plotW, plotD, rotation);
                        BlockPos inLevel = Blueprint.rotate(new BlockPos(x, 0, z), w, d, rotation);
                        assertEquals(inPlot, inLevel.offset(offset), rotation + " cell " + x + "," + z);
                        cells.add(inPlot);
                    }
                }
                assertEquals(w * d, cells.size());
                // The level's front-centre cell lies on the plot's front row, centred across it.
                BlockPos front = Blueprint.rotate(new BlockPos(x0 + w / 2, 0, plotD - 1), plotW, plotD, rotation);
                assertTrue(cells.contains(front), rotation + " front " + front);
            }
            assertEquals(plotD, z0 + d, "front-flush");
            assertTrue(plotW - w - 2 * x0 <= 1, "centred");
        }
    }

    @Test
    @DisplayName("The plot corner and the level corner convert back and forth, keeping Y")
    void cornersConvert() {
        BlockPos plot = new BlockPos(-20, 70, 33);
        for (Rotation rotation : ALL) {
            BlockPos level = Plots.tierCorner(plot, 15, 11, 7, 3, rotation);
            assertEquals(70, level.getY());
            assertEquals(plot, Plots.plotCorner(level, 15, 11, 7, 3, rotation), rotation.toString());
        }
    }

    @Test
    @DisplayName("A plot's turned size swaps back to its unturned size")
    void unturnedSize() {
        assertEquals(new Plots.Reserve(13, 9), Plots.unturned(9, 13, Rotation.CLOCKWISE_90));
        assertEquals(new Plots.Reserve(13, 9), Plots.unturned(13, 9, Rotation.CLOCKWISE_180));
        assertTrue(new Plots.Reserve(13, 9).fits(13, 9));
        assertFalse(new Plots.Reserve(13, 9).fits(9, 13));
    }

    @Test
    @DisplayName("Two rectangles are apart only with the gap between them on one axis")
    void apart() {
        assertTrue(Plots.apart(0, 0, 5, 5, 7, 0, 5, 5, 2));
        assertFalse(Plots.apart(0, 0, 5, 5, 6, 0, 5, 5, 2));
        assertTrue(Plots.apart(0, 0, 5, 5, 0, -7, 5, 5, 2));
        assertFalse(Plots.apart(0, 0, 5, 5, 2, 2, 1, 1, 2));
    }

    // --- unrotate --------------------------------------------------------------------

    @Test
    @DisplayName("unrotate undoes rotate for every rotation and a non-square footprint")
    void unrotateRoundTrips() {
        int[][] sizes = {{5, 3}, {3, 5}, {7, 2}, {4, 4}};
        for (int[] size : sizes) {
            int width = size[0];
            int depth = size[1];
            for (Rotation rotation : ALL) {
                for (int x = 0; x < width; x++) {
                    for (int z = 0; z < depth; z++) {
                        BlockPos cell = new BlockPos(x, 3, z);
                        BlockPos turned = Blueprint.rotate(cell, width, depth, rotation);
                        assertEquals(cell, Blueprint.unrotate(turned, width, depth, rotation),
                                rotation + " " + width + "x" + depth + " from " + cell);
                    }
                }
                int turnedW = quarterTurn(rotation) ? depth : width;
                int turnedD = quarterTurn(rotation) ? width : depth;
                for (int x = 0; x < turnedW; x++) {
                    for (int z = 0; z < turnedD; z++) {
                        BlockPos offset = new BlockPos(x, 0, z);
                        assertEquals(offset, Blueprint.rotate(Blueprint.unrotate(offset, width, depth, rotation),
                                width, depth, rotation), rotation + " back from " + offset);
                    }
                }
            }
        }
    }
}
