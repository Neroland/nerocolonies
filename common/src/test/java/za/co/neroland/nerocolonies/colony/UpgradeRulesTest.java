package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The take-down half of an upgrade: every block of the old level that the new level does not replace comes
 * down, whether the new level leaves its cell empty, leaves it untouched (a hole in its grid) or ends below it.
 */
class UpgradeRulesTest {

    private static final Rotation[] ALL = {
        Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90
    };

    @Test
    @DisplayName("A world position maps back to the new level's own cell, and outside its grid to nothing")
    void newCellAt() {
        BlockPos origin = new BlockPos(10, 64, 20);
        for (Rotation rotation : ALL) {
            BlockPos cell = new BlockPos(2, 1, 4);
            BlockPos world = origin.offset(za.co.neroland.nerocolonies.content.Blueprint.rotate(cell, 5, 7, rotation));
            assertEquals(cell, UpgradeRules.newCellAt(world, origin, 5, 7, 3, rotation), rotation.name());
        }
        assertNull(UpgradeRules.newCellAt(new BlockPos(10, 67, 20), origin, 5, 7, 3, Rotation.NONE), "above it");
        assertNull(UpgradeRules.newCellAt(new BlockPos(9, 64, 20), origin, 5, 7, 3, Rotation.NONE), "beside it");
    }

    @Test
    @DisplayName("Same footprint, taller level: old cells the new level fills stay, the rest come down top first")
    void sameFootprint() {
        // Old level: a 3 x 1 x 3 column of cells. The new level fills only its bottom layer and its middle cell.
        List<BlockPos> old = new ArrayList<>();
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                old.add(new BlockPos(x, y, 0));
            }
        }
        BlockPos origin = new BlockPos(0, 64, 0);
        List<BlockPos> down = UpgradeRules.takeDown(old, origin, 3, 1, origin, 3, 1, 5, Rotation.NONE,
                cell -> cell.getY() == 0 || (cell.getX() == 1 && cell.getY() == 1));
        assertEquals(5, down.size());
        assertEquals(66, down.get(0).getY(), "the top comes down first");
        assertTrue(!down.contains(new BlockPos(1, 65, 0)), "a cell the new level fills is swapped, not taken down");
    }

    @Test
    @DisplayName("An old level taller than the new one loses everything above the new top")
    void tallerOld() {
        List<BlockPos> old = List.of(new BlockPos(0, 0, 0), new BlockPos(0, 4, 0));
        BlockPos origin = new BlockPos(0, 64, 0);
        List<BlockPos> down = UpgradeRules.takeDown(old, origin, 1, 1, origin, 1, 1, 2, Rotation.NONE, c -> true);
        assertEquals(List.of(new BlockPos(0, 68, 0)), down);
    }

    @Test
    @DisplayName("Shipped chains: what an upgrade leaves of the old level is exactly what the new one does not fill")
    void shippedChains() throws IOException {
        // The Neran Cottage's old roof: its eaves stand in cells the next level leaves as holes, and they used
        // to be left behind, so the old roof showed under the new one.
        String[][] pairs = {
            {"neran_cottage", "neran_cottage_2"}, {"neran_cottage_2", "neran_cottage_3"},
            {"watchtower", "watchtower_2"}, {"watchtower_2", "watchtower_3"},
            {"farm_plot", "farm_plot_2"}, {"farm_plot_2", "farm_plot_3"},
            {"lumber_yard", "lumber_yard_2"}, {"lumber_yard_2", "lumber_yard_3"},
            {"mine_head", "mine_head_2"}, {"mine_head_2", "mine_head_3"},
        };
        int[] expected = {39, 39, 24, 34, 0, 25, 22, 43, 9, 56};
        for (int p = 0; p < pairs.length; p++) {
            Grid old = Grid.load(pairs[p][0]);
            Grid next = Grid.load(pairs[p][1]);
            for (Rotation rotation : ALL) {
                // Both levels sit in the same plot, centred on X and flush with the front, as Plots places them.
                int plotW = Math.max(old.width, next.width);
                int plotD = Math.max(old.depth, next.depth);
                BlockPos plot = new BlockPos(100, 64, -50);
                BlockPos oldOrigin = Plots.tierCorner(plot, plotW, plotD, old.width, old.depth, rotation);
                BlockPos newOrigin = Plots.tierCorner(plot, plotW, plotD, next.width, next.depth, rotation);
                List<BlockPos> down = UpgradeRules.takeDown(old.cells(), oldOrigin, old.width, old.depth, newOrigin,
                        next.width, next.depth, next.height, rotation, next::places);
                assertEquals(expected[p], down.size(), pairs[p][0] + " -> " + pairs[p][1] + " " + rotation);
                Set<BlockPos> unique = new HashSet<>(down);
                assertEquals(down.size(), unique.size());
                for (BlockPos pos : down) {
                    BlockPos cell = UpgradeRules.newCellAt(pos, newOrigin, next.width, next.depth, next.height,
                            rotation);
                    assertTrue(cell == null || !next.places(cell), "never a cell the new level fills");
                }
            }
        }
    }

    /** A blueprint's layers read straight from its JSON: no registry. */
    private record Grid(List<List<String>> layers, JsonObject palette, int width, int depth, int height) {

        static Grid load(String name) throws IOException {
            Path dir = Path.of("").toAbsolutePath();
            while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
                dir = dir.getParent();
            }
            assertNotNull(dir, "repository root not found");
            Path file = dir.resolve("common/src/main/resources/data/nerocolonies/nerocolonies/blueprints/"
                    + name + ".json");
            JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            List<List<String>> layers = new ArrayList<>();
            for (var layer : json.getAsJsonArray("layers")) {
                List<String> rows = new ArrayList<>();
                for (var row : (JsonArray) layer) {
                    rows.add(row.getAsString());
                }
                layers.add(rows);
            }
            return new Grid(layers, json.getAsJsonObject("palette"), layers.get(0).get(0).length(),
                    layers.get(0).size(), layers.size());
        }

        /** Whether the cell receives a block: a palette entry that is not air or a clear cell. */
        boolean places(BlockPos cell) {
            if (cell.getY() < 0 || cell.getY() >= this.height || cell.getZ() < 0 || cell.getZ() >= this.depth
                    || cell.getX() < 0 || cell.getX() >= this.width) {
                return false;
            }
            String key = String.valueOf(this.layers.get(cell.getY()).get(cell.getZ()).charAt(cell.getX()));
            if (!this.palette.has(key)) {
                return false;
            }
            String text = this.palette.get(key).getAsString();
            return !text.startsWith("minecraft:air") && !text.startsWith("nerocolonies:clear");
        }

        List<BlockPos> cells() {
            List<BlockPos> out = new ArrayList<>();
            for (int y = 0; y < this.height; y++) {
                for (int z = 0; z < this.depth; z++) {
                    for (int x = 0; x < this.width; x++) {
                        BlockPos cell = new BlockPos(x, y, z);
                        if (places(cell)) {
                            out.add(cell);
                        }
                    }
                }
            }
            return out;
        }
    }
}
