package za.co.neroland.nerocolonies.colony.designs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerolandcore.plan.PlanCode;
import za.co.neroland.nerolandcore.plan.PlanLimits;

/** What can be said about designs without the game's blocks; checkDesigns looks at the rest in a real game. */
class DesignTest {

    private static final Identifier ID = Identifier.fromNamespaceAndPath("nerocolonies", "own/7/1");

    private static Plan plan(Plan.Builder builder) {
        Plan plan = builder.build(0, PlanLimits.LARGEST).plan();
        assertNotNull(plan);
        return plan;
    }

    private static Plan.Builder floor() {
        Plan.Builder out = new Plan.Builder();
        for (int z = 0; z < 4; z++) {
            for (int x = 0; x < 4; x++) {
                out.add(x, 0, z, "minecraft:stone");
            }
        }
        return out;
    }

    @Test
    void numbersAndLevelsAreReadFromIds() {
        assertEquals(7L, DesignBlueprints.number(ID));
        assertTrue(DesignBlueprints.isOwn(ID));
        for (String path : List.of("own/", "own/x/1", "own//1", "own", "starter/beacon_hut",
                "own/99999999999999999999/1")) {
            assertEquals(0L, DesignBlueprints.number(Identifier.fromNamespaceAndPath("nerocolonies", path)), path);
        }
        assertFalse(DesignBlueprints.isOwn(Identifier.fromNamespaceAndPath("other", "own/7/1")));
    }

    @Test
    void aStoredDesignComesBackAndHoldsOnlyBlocks() {
        byte[] packed = PlanCode.pack(plan(floor()));
        Design design = new Design(7L, new UUID(1L, 2L), "Hut", Design.Purpose.WORK,
                Optional.of(Identifier.fromNamespaceAndPath("nerocolonies", "farmer")), List.of(packed, packed), true);
        com.google.gson.JsonElement saved = Design.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,
                design).result().orElseThrow();
        Design read = Design.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, saved).result().orElseThrow();
        assertEquals(design.number(), read.number());
        assertEquals(design.colony(), read.colony());
        assertEquals(design.trade(), read.trade());
        assertEquals(2, read.levels().size());
        assertTrue(read.retired());
        assertEquals(plan(floor()).cells(), read.plan(2).cells());
    }

    @Test
    void theFrontIsTheSideNearestToTheDoor() {
        BlockPos min = new BlockPos(0, 60, 0);
        BlockPos max = new BlockPos(8, 65, 6);
        assertEquals(0, DesignSessions.front(min, max, new BlockPos(4, 61, 6), new BlockPos(4, 61, 9)));
        assertEquals(1, DesignSessions.front(min, max, new BlockPos(0, 61, 3), new BlockPos(-3, 61, 3)));
        assertEquals(2, DesignSessions.front(min, max, new BlockPos(4, 61, 0), new BlockPos(4, 61, -3)));
        assertEquals(3, DesignSessions.front(min, max, new BlockPos(8, 61, 3), new BlockPos(11, 61, 3)));
        // On a corner, where the player stands decides.
        assertEquals(3, DesignSessions.front(min, max, new BlockPos(8, 61, 6), new BlockPos(12, 61, 5)));
        assertEquals(0, DesignSessions.front(min, max, new BlockPos(8, 61, 6), new BlockPos(7, 61, 10)));
    }
}
