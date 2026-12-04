package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * [COMPAT] for plots (1.0.0): a finished building and a saved build plan written before plots existed load
 * with no plot, and ones that carry a plot keep it through a save.
 */
class PlotCodecCompatTest {

    private static final Identifier FARM = Identifier.fromNamespaceAndPath("nerocolonies", "farm_plot");
    private static final ColonyConstruction.PlotRect PLOT =
            new ColonyConstruction.PlotRect(new BlockPos(-4, 64, 10), 13, 13);

    @Test
    @DisplayName("A structure saved without a plot loads with none and writes no plot key")
    void oldStructureHasNoPlot() {
        JsonElement saved = JsonParser.parseString("""
                { "blueprint": "nerocolonies:farm_plot", "origin": [ 0, 64, 18 ], "rotation": "none", "level": 1,
                  "style": "nerocolonies:dune_outpost" }
                """);
        ColonyConstruction.Structure structure =
                ColonyConstruction.Structure.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertTrue(structure.plot().isEmpty());
        assertEquals(Identifier.fromNamespaceAndPath("nerocolonies", "dune_outpost"), structure.styleOrNull());
        JsonElement written = ColonyConstruction.Structure.CODEC.encodeStart(JsonOps.INSTANCE, structure).getOrThrow();
        assertFalse(written.getAsJsonObject().has("plot"));
    }

    @Test
    @DisplayName("A structure with a plot round-trips, and its spacing area is the plot")
    void structureWithPlotRoundTrips() {
        ColonyConstruction.Structure structure = new ColonyConstruction.Structure(FARM, new BlockPos(0, 64, 18),
                Rotation.CLOCKWISE_90, 2, Optional.empty(), Optional.of(PLOT));
        JsonElement written = ColonyConstruction.Structure.CODEC.encodeStart(JsonOps.INSTANCE, structure).getOrThrow();
        assertEquals(structure, ColonyConstruction.Structure.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow());
        assertEquals(PLOT, structure.area(9, 9));
        ColonyConstruction.Structure plain = new ColonyConstruction.Structure(FARM, new BlockPos(0, 64, 18),
                Rotation.NONE, 1);
        assertEquals(new ColonyConstruction.PlotRect(new BlockPos(0, 64, 18), 5, 5), plain.area(5, 5));
        assertEquals(PLOT, plain.withPlot(PLOT).plotOrNull());
    }

    private static ColonyConstruction.Row row(Optional<ColonyConstruction.PlotRect> activePlot) {
        return new ColonyConstruction.Row(UUID.fromString("00000000-0000-0000-0000-00000000c0de"),
                List.of(new ColonyConstruction.Tally(FARM, 1)), Optional.of(FARM), Optional.of(new BlockPos(0, 64, 18)),
                3, 26, 1.5D, false, Rotation.NONE, -1,
                List.of(new ColonyConstruction.Structure(FARM, new BlockPos(30, 64, 30), Rotation.NONE, 1)),
                List.of(), Optional.empty(), activePlot);
    }

    @Test
    @DisplayName("A build plan saved without an active plot loads with none")
    void oldRowHasNoActivePlot() {
        JsonObject written = ColonyConstruction.Row.CODEC.encodeStart(JsonOps.INSTANCE, row(Optional.empty()))
                .getOrThrow().getAsJsonObject();
        assertFalse(written.has("active_plot"));
        ColonyConstruction.Row read = ColonyConstruction.Row.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow();
        assertTrue(read.activePlot().isEmpty());
        assertEquals(row(Optional.empty()), read);
    }

    @Test
    @DisplayName("A build plan with an active plot keeps it through a save")
    void rowWithActivePlotRoundTrips() {
        ColonyConstruction.Row original = row(Optional.of(PLOT));
        JsonElement written = ColonyConstruction.Row.CODEC.encodeStart(JsonOps.INSTANCE, original).getOrThrow();
        assertEquals(original, ColonyConstruction.Row.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow());
    }
}
