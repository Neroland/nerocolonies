package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The {@code nerocolonies:paths} store's rows survive a save, and a saved file is read back capped. Works on
 * the network and its row only, so no saved-data class (which may need a bootstrapped game) is created.
 */
class ColonyPathsCodecTest {

    private static final UUID COLONY = UUID.fromString("0c2b6a3e-6f1d-4b8e-9a51-3d7c0e2f4a19");

    @Test
    @DisplayName("A network round-trips through its row codec")
    void roundTrip() {
        ColonyPaths.Network network = new ColonyPaths.Network();
        long origin = new BlockPos(10, 64, -4).asLong();
        long blocked = new BlockPos(-20, 70, 8).asLong();
        network.noteStructureCount(3);
        network.markRouted(origin);
        network.markUnreachable(blocked);
        network.addPending(new BlockPos(5, 63, 0).asLong());
        network.addPending(new BlockPos(4, 63, 0).asLong());
        network.addTrodden(new BlockPos(3, 63, 0).asLong());

        ColonyPaths.Row row = network.toRow(COLONY);
        JsonElement saved = ColonyPaths.Row.CODEC.encodeStart(JsonOps.INSTANCE, row).getOrThrow();
        ColonyPaths.Row read = ColonyPaths.Row.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(row, read);

        ColonyPaths.Network loaded = ColonyPaths.Network.fromRow(read);
        assertTrue(loaded.isRouted(origin));
        assertTrue(loaded.isRouted(blocked), "an unreachable building is not retried until the colony builds more");
        assertEquals(List.of(new BlockPos(5, 63, 0).asLong(), new BlockPos(4, 63, 0).asLong()), loaded.pending());
        assertEquals(List.of(new BlockPos(3, 63, 0).asLong()), loaded.trodden());
        assertFalse(loaded.noteStructureCount(3), "the building count is saved");
        assertTrue(loaded.noteStructureCount(4));
        assertFalse(loaded.isRouted(blocked), "a new building clears the unreachable marks");
        assertTrue(loaded.isRouted(origin));
    }

    @Test
    @DisplayName("A row with only a colony id loads as an empty network")
    void sparseRow() {
        JsonElement saved = JsonParser.parseString("{ \"colony\": \"" + COLONY + "\" }");
        ColonyPaths.Row read = ColonyPaths.Row.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(COLONY, read.colony());
        assertTrue(ColonyPaths.Network.fromRow(read).isEmpty());
    }

    @Test
    @DisplayName("Saved lists are capped and de-duplicated on load")
    void capsOnLoad() {
        List<Long> pending = new ArrayList<>();
        for (int i = 0; i < ColonyPaths.MAX_PENDING + 10; i++) {
            pending.add(new BlockPos(i, 63, 0).asLong());
        }
        pending.add(pending.get(0));
        ColonyPaths.Row row = new ColonyPaths.Row(COLONY, List.of(), List.of(), pending, List.of(), 0);
        ColonyPaths.Network network = ColonyPaths.Network.fromRow(row);
        assertEquals(ColonyPaths.MAX_PENDING, network.pending().size());
        assertEquals(0, network.pendingRoom());
        assertFalse(network.addPending(new BlockPos(-1, 63, 0).asLong()));
    }

    @Test
    @DisplayName("The laid and lit lists (0.16.0) round-trip, cap on load, and an older row loads them empty")
    void laidAndLit() {
        ColonyPaths.Network network = new ColonyPaths.Network();
        long laid = new BlockPos(2, 63, 2).asLong();
        long light = new BlockPos(3, 64, 2).asLong();
        network.addLaid(laid);
        network.addLaid(laid);
        assertTrue(network.addLit(light));
        assertFalse(network.addLit(light), "a light is recorded once");
        assertFalse(network.isEmpty());

        ColonyPaths.Row row = network.toRow(COLONY);
        JsonElement saved = ColonyPaths.Row.CODEC.encodeStart(JsonOps.INSTANCE, row).getOrThrow();
        ColonyPaths.Network loaded = ColonyPaths.Network.fromRow(ColonyPaths.Row.CODEC.parse(JsonOps.INSTANCE, saved)
                .getOrThrow());
        assertEquals(List.of(laid), loaded.laid());
        assertEquals(List.of(light), loaded.lit());

        ColonyPaths.Row old = new ColonyPaths.Row(COLONY, List.of(), List.of(), List.of(), List.of(), 2);
        assertTrue(old.laid().isEmpty());
        assertTrue(old.lit().isEmpty());

        List<Long> many = new ArrayList<>();
        for (int i = 0; i < ColonyPaths.MAX_LIT + 5; i++) {
            many.add(new BlockPos(i, 64, 0).asLong());
        }
        ColonyPaths.Network capped = ColonyPaths.Network.fromRow(new ColonyPaths.Row(COLONY, List.of(), List.of(),
                List.of(), List.of(), 0, List.of(), many));
        assertEquals(ColonyPaths.MAX_LIT, capped.lit().size());
    }
}
