package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Optional;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * [COMPAT] for building styles (0.11): a finished building saved before styles existed loads in the
 * standard look, and one built in a style keeps that style through a save.
 */
class StructureStyleCompatTest {

    private static final Identifier COTTAGE = Identifier.fromNamespaceAndPath("nerocolonies", "neran_cottage");

    @Test
    @DisplayName("A structure saved without a style loads in the standard look")
    void oldStructureIsStandard() {
        JsonElement saved = JsonParser.parseString("""
                { "blueprint": "nerocolonies:neran_cottage", "origin": [ 10, 64, -3 ], "rotation": "clockwise_90",
                  "level": 2 }
                """);
        ColonyConstruction.Structure structure =
                ColonyConstruction.Structure.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(COTTAGE, structure.blueprint());
        assertEquals(2, structure.level());
        assertNull(structure.styleOrNull());
        JsonElement written = ColonyConstruction.Structure.CODEC.encodeStart(JsonOps.INSTANCE, structure).getOrThrow();
        assertFalse(written.getAsJsonObject().has("style"), "the standard look writes no style key");
    }

    @Test
    @DisplayName("A structure built in a style keeps it through a save")
    void styledStructureRoundTrips() {
        Identifier frontier = Identifier.fromNamespaceAndPath("mypack", "frontier");
        ColonyConstruction.Structure structure = new ColonyConstruction.Structure(COTTAGE, new BlockPos(1, 2, 3),
                Rotation.NONE, 1, Optional.of(frontier));
        JsonElement written = ColonyConstruction.Structure.CODEC.encodeStart(JsonOps.INSTANCE, structure).getOrThrow();
        assertEquals(structure, ColonyConstruction.Structure.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow());
        assertEquals(frontier, structure.styleOrNull());
    }
}
