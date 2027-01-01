package za.co.neroland.nerocolonies.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Set;

import com.google.gson.JsonObject;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.machines.MachineView;

/** The {@code machines} section (1.14.0): what one machine says, and that it never says where it stands. */
class ColonyLinkMachinesTest {

    @Test
    @DisplayName("a machine is a block, a status and what is kept in it")
    void machine() {
        JsonObject row = ColonyLinkMachines.machine(new MachineView(
                Identifier.fromNamespaceAndPath("minecraft", "furnace"), "waiting", "minecraft:coal",
                List.of(new MachineView.Line("minecraft:coal", true, 8, 16, 2, 10)), "up", "side", "down", true,
                true, true, false, true, false, 1, 32));
        assertEquals(Set.of("block", "name_key", "status", "waiting_for", "products_taken", "colony_power", "keeps"),
                row.keySet());
        assertEquals("block.minecraft.furnace", row.get("name_key").getAsString());
        assertFalse(row.get("colony_power").getAsBoolean(), "a machine without energy takes none");
        assertEquals(8, row.getAsJsonArray("keeps").get(0).getAsJsonObject().get("keep").getAsInt());
    }
}
