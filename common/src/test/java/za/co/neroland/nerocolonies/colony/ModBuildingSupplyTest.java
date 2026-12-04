package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.Blueprint;

/** Mod buildings are supply-only at every stage and never hold up the queue (0.18.0). */
class ModBuildingSupplyTest {

    private static Blueprint blueprint(String ns, String stage) {
        return Blueprint.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{ \"stage\": \"" + stage + "\", \"palette\": { \"#\": \"minecraft:stone\" }, \"layers\": [ [ \"#\" ] ] }"))
                .getOrThrow().withId(Identifier.fromNamespaceAndPath(ns, "b"));
    }

    @Test
    @DisplayName("a mod building never builds from scrap, at any stage")
    void modBuildingsSupplyOnly() {
        Blueprint mod = blueprint("examplemod", "settled");
        for (ColonyStage stage : ColonyStage.values()) {
            assertTrue(Construction.supplyOnly(mod, stage, true), stage.key());
        }
    }

    @Test
    @DisplayName("everything else keeps the old rule: only the Starter Works while founding")
    void othersUnchanged() {
        Blueprint starter = blueprint("nerocolonies", "founding");
        Blueprint hall = blueprint("nerocolonies", "settled");
        assertTrue(Construction.supplyOnly(starter, ColonyStage.FOUNDING, false));
        assertFalse(Construction.supplyOnly(starter, ColonyStage.SETTLED, false));
        for (ColonyStage stage : ColonyStage.values()) {
            assertFalse(Construction.supplyOnly(hall, stage, false), stage.key());
        }
    }

    @Test
    @DisplayName("only an unsupplied mod building is passed over; nothing else ever waits for its bill to start")
    void passedOver() {
        assertTrue(Construction.awaitingBill(true, false));
        assertFalse(Construction.awaitingBill(true, true));
        assertFalse(Construction.awaitingBill(false, false));
        assertFalse(Construction.awaitingBill(false, true));
    }
}
