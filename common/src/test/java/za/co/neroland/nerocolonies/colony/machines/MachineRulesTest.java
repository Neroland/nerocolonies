package za.co.neroland.nerocolonies.colony.machines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.content.MachinePresetRules;
import za.co.neroland.nerocolonies.content.TendingDefinition;
import za.co.neroland.nerocolonies.content.TendingRules;
import za.co.neroland.nerocolonies.network.MachineIntents;

/** Tagged machines (1.14.0): who may tag what, how a machine is doing, and its settings. */
class MachineRulesTest {

    private static final Identifier FURNACE = Identifier.fromNamespaceAndPath("minecraft", "furnace");

    private static ItemTarget item(String path) {
        return new ItemTarget(Optional.of(Identifier.fromNamespaceAndPath("minecraft", path)), Optional.empty(), 1);
    }

    private static TaggedMachine fresh() {
        return TaggedMachine.fresh(new BlockPos(1, 2, 3), FURNACE, null);
    }

    private static MachineRules.Site site(boolean mayManage, boolean mayTouch, boolean refused, boolean tended,
            boolean tagged, int count) {
        return new MachineRules.Site(true, true, mayManage, mayTouch, true, refused, tended, tagged, count, 4);
    }

    @Test
    @DisplayName("a machine is tagged only where the player may, and only up to the limit")
    void refusals() {
        assertNull(MachineRules.refusal(site(true, true, false, false, false, 3)));
        assertEquals("not_allowed", MachineRules.refusal(site(false, true, false, false, false, 0)));
        assertEquals("protected", MachineRules.refusal(site(true, false, false, false, false, 0)));
        assertEquals("not_this_block", MachineRules.refusal(site(true, true, true, false, false, 0)));
        assertEquals("building", MachineRules.refusal(site(true, true, false, true, false, 0)));
        assertEquals("too_many", MachineRules.refusal(site(true, true, false, false, false, 4)));
        assertNull(MachineRules.refusal(site(true, true, false, false, true, 4)), "one already tagged opens again");
        assertEquals("off", MachineRules.refusal(
                new MachineRules.Site(false, true, true, true, true, false, false, false, 0, 4)));
        assertEquals("no_colony", MachineRules.refusal(
                new MachineRules.Site(true, false, true, true, true, false, false, false, 0, 4)));
        assertEquals("no_machine", MachineRules.refusal(
                new MachineRules.Site(true, true, true, true, false, false, false, false, 0, 4)));
    }

    @Test
    @DisplayName("one Engineer place for every eight machines")
    void engineers() {
        assertEquals(0, MachineRules.engineers(0));
        assertEquals(1, MachineRules.engineers(1));
        assertEquals(1, MachineRules.engineers(8));
        assertEquals(2, MachineRules.engineers(9));
    }

    @Test
    @DisplayName("charcoal a furnace made is a product although it is fuel; what goes in never is")
    void products() {
        assertTrue(MachineRules.product(false, false, false));
        assertTrue(MachineRules.product(false, true, false));
        assertFalse(MachineRules.product(false, true, true));
        assertFalse(MachineRules.product(true, false, false));
        assertFalse(MachineRules.product(true, true, false));
    }

    @Test
    @DisplayName("an unknown machine starts with nothing set, and is looked after once something is")
    void unknownMachine() {
        TaggedMachine machine = fresh();
        assertFalse(machine.tended());
        assertTrue(machine.power());
        assertTrue(machine.withOutput(true).tended());
        TaggedMachine kept = machine.line(item("coal"), true, 8, 16);
        assertNotNull(kept);
        assertTrue(kept.tended());
        assertEquals(1, kept.rule().fuel().size());
        assertEquals(Optional.of(TendingRules.ANY), kept.rule().fuel().get(0).face());
    }

    @Test
    @DisplayName("a line changes in place, goes at 0, and the list has an end")
    void lines() {
        TaggedMachine machine = fresh().line(item("coal"), true, 8, 16).line(item("coal"), false, 4, 0);
        assertEquals(1, machine.lines().size());
        assertFalse(machine.lines().get(0).fuel());
        assertEquals(4, machine.lines().get(0).keep());
        assertTrue(machine.line(item("coal"), false, 0, 0).lines().isEmpty());
        TaggedMachine full = fresh();
        for (int i = 0; i < MachinePresetRules.MAX_LINES; i++) {
            full = full.line(item("thing_" + i), false, 1, 0);
        }
        assertNull(full.line(item("one_more"), false, 1, 0));
        assertEquals(TendingRules.MAX_KEEP, fresh().line(item("coal"), false, 1_000_000, 0).lines().get(0).keep());
    }

    @Test
    @DisplayName("settings survive a save, and a damaged side reads as any")
    void codec() {
        TaggedMachine machine = fresh().line(item("coal"), true, 8, 16)
                .withFace(TaggedMachine.Role.OUTPUT, TendingRules.DOWN).withOutput(true).withPower(false);
        JsonObject saved = TaggedMachine.CODEC.encodeStart(JsonOps.INSTANCE, machine).getOrThrow().getAsJsonObject();
        assertEquals(machine, TaggedMachine.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
        saved.addProperty("output_face", "sideways");
        assertEquals(TendingRules.ANY, TaggedMachine.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().outputFace());
    }

    @Test
    @DisplayName("a typed item or #tag is read, anything else is refused")
    void targets() {
        assertTrue(MachineIntents.target("minecraft:coal").item().isPresent());
        assertTrue(MachineIntents.target("#minecraft:coals").tag().isPresent());
        assertNull(MachineIntents.target("Not An Id"));
        assertNull(MachineIntents.target("#"));
        assertNull(MachineIntents.target(""));
    }

    @Test
    @DisplayName("the rule keeps inputs and fuel apart, each with its own side")
    void rule() {
        TendingDefinition.Machine rule = fresh().line(item("raw_iron"), false, 32, 0).line(item("coal"), true, 8, 0)
                .withFace(TaggedMachine.Role.INPUT, TendingRules.UP)
                .withFace(TaggedMachine.Role.FUEL, TendingRules.SIDE).rule();
        assertEquals(Optional.of(TendingRules.UP), rule.inputs().get(0).face());
        assertEquals(Optional.of(TendingRules.SIDE), rule.fuel().get(0).face());
        assertEquals(List.of(), rule.outputs());
    }
}
