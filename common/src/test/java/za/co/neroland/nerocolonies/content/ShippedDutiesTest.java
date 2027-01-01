package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.duty.Duty;

/** Duty files (1.15.0): the format, its rules, and the four that NeroColonies ships. */
public class ShippedDutiesTest {

    /** {@code common/src/main}, from whichever directory the tests run in. */
    public static Path main() {
        return ModBuildingFixturesTest.repoRoot().resolve("common/src/main");
    }

    private static DutyDefinition parse(String id, String json) {
        return DutyDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()
                .withId(Identifier.parse(id));
    }

    @Test
    @DisplayName("Every shipped file is read, keeps the rules and names buildings of other mods")
    void shipped() throws IOException {
        try (Stream<Path> files = Files.list(main().resolve("resources/data/nerocolonies/nerocolonies/duties"))) {
            List<Path> all = files.toList();
            assertEquals(4, all.size());
            for (Path file : all) {
                DutyDefinition duty = parse("nerocolonies:" + file.getFileName().toString().replace(".json", ""),
                        Files.readString(file, StandardCharsets.UTF_8));
                assertNull(DutyRules.violation(duty), file.toString());
                assertEquals(3, duty.buildings().size());
                assertTrue(duty.buildings().stream().noneMatch(id -> "nerocolonies".equals(id.getNamespace())));
            }
        }
    }

    @Test
    @DisplayName("Every kind of job has a trade that is shipped")
    void trades() {
        for (Duty duty : Duty.values()) {
            assertTrue(Files.isRegularFile(main().resolve("resources/data/nerocolonies/nerocolonies/professions/"
                    + duty.trade().getPath() + ".json")), duty.id());
            assertEquals(duty, Duty.byId(duty.id()));
        }
    }

    @Test
    @DisplayName("The documented files of a notice hall and an embassy are read whole")
    void documented() {
        DutyDefinition hall = parse("neroquests:notice_hall", """
                {"buildings": ["neroquests:notice_hall_1"], "kind": "notices", "jobs": [
                  {"item": "minecraft:bread", "count": 16, "weight": 3,
                   "reward": [{"item": "minecraft:emerald", "count": 2}]},
                  {"tag": "minecraft:logs", "count": 32, "reward": [{"item": "minecraft:iron_ingot", "count": 4}]}]}""");
        assertNull(DutyRules.violation(hall));
        assertEquals(Duty.NOTICES.trade(), hall.worker());
        assertEquals(3, hall.jobs().get(0).weight());
        assertEquals(1, hall.jobs().get(1).weight());
        DutyDefinition embassy = parse("nerofactions:embassy", """
                {"buildings": ["nerofactions:embassy_1"], "kind": "deliveries", "trade": "nerocolonies:clerk",
                 "deliveries": [{"faction": "nerofactions:space_guild", "tag": "c:ingots/iron", "count": 16,
                   "keep": 64, "reputation": 5}]}""");
        assertNull(DutyRules.violation(embassy));
        assertEquals(Identifier.parse("nerocolonies:clerk"), embassy.worker());
        assertEquals(64, embassy.deliveries().get(0).keep());
    }

    @Test
    @DisplayName("A file that breaks a rule says why")
    void refused() {
        assertNotNull(DutyRules.violation(parse("a:b", "{\"buildings\": [], \"kind\": \"music\"}")));
        assertNotNull(DutyRules.violation(parse("a:b", "{\"buildings\": [\"other:x\"], \"kind\": \"music\"}")));
        assertNull(DutyRules.violation(parse("a:b",
                "{\"buildings\": [\"a:x\", \"nerocolonies:planning_hall\"], \"kind\": \"music\"}")));
        assertNotNull(DutyRules.violation(parse("a:b", "{\"buildings\": [\"a:x\", \"a:x\"], \"kind\": \"music\"}")));
        assertNotNull(DutyRules.violation(parse("a:b", "{\"buildings\": [\"a:x\"], \"kind\": \"notices\"}")));
        assertNotNull(DutyRules.violation(parse("a:b", "{\"buildings\": [\"a:x\"], \"kind\": \"deliveries\"}")));
        assertNotNull(DutyRules.violation(parse("a:b",
                "{\"buildings\": [\"a:x\"], \"kind\": \"music\", \"morale\": 11}")));
        assertNotNull(DutyRules.violation(parse("a:b", """
                {"buildings": ["a:x"], "kind": "notices", "jobs": [{"item": "minecraft:dirt", "count": 1,
                 "reward": []}]}""")));
        assertFalse(DutyDefinition.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"buildings\": [\"a:x\"], \"kind\": \"dance\"}")).result().isPresent());
    }
}
