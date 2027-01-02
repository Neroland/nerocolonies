package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** What a making file may say, and that every file the mod ships says it about a building that is there. */
class MakingRulesTest {

    private static final String GOOD = """
            {"buildings": ["nerotech:machine_shop_1"], "trade": "nerocolonies:toolsmith",
             "crafts": ["nerotech:gear", "#minecraft:planks"],
             "makes": [{"inputs": [{"item": "nerotech:plate", "count": 2}, {"tag": "c:dusts/redstone"}],
                        "output": {"item": "nerotech:circuit", "count": 1}, "energy": 400}]}""";

    private static MakingDefinition read(String id, String json) {
        return MakingDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).result().orElseThrow()
                .withId(Identifier.parse(id));
    }

    @Test
    @DisplayName("A mod's own file for its own building is fine")
    void fine() {
        MakingDefinition file = read("nerotech:machine_shop", GOOD);
        assertNull(MakingRules.violation(file));
        assertTrue(file.crafts().get(1).tag().isPresent());
        assertEquals(400L, file.makes().get(0).energy());
        assertEquals(2, file.makes().get(0).inputs().get(0).count());
    }

    @Test
    @DisplayName("It may also bring work to a NeroColonies building, but not to a third mod's")
    void whoseBuilding() {
        assertNull(MakingRules.violation(read("nerotech:a",
                GOOD.replace("nerotech:machine_shop_1", "nerocolonies:toolsmiths_forge"))));
        assertNotNull(MakingRules.violation(read("neroarcade:a", GOOD)));
    }

    @Test
    @DisplayName("Nothing to make, a building named twice and a recipe that eats itself are refused")
    void refused() {
        assertNotNull(MakingRules.violation(read("nerotech:a",
                "{\"buildings\": [\"nerotech:b\"], \"trade\": \"nerocolonies:cook\"}")));
        assertNotNull(MakingRules.violation(read("nerotech:a", GOOD.replace("[\"nerotech:machine_shop_1\"]",
                "[\"nerotech:b\", \"nerotech:b\"]"))));
        assertNotNull(MakingRules.violation(read("nerotech:a", GOOD.replace("nerotech:plate", "nerotech:circuit"))));
        assertNotNull(MakingRules.violation(read("nerotech:a", GOOD.replace("400", "-1"))));
    }

    @Test
    @DisplayName("A name that is not an id is never read as one")
    void badName() {
        var file = MakingDefinition.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString(GOOD.replace("nerotech:gear", "Not An Id"))).result();
        //? if >=1.20.5 {
        assertTrue(file.isEmpty());
        //?} else {
        /*// These versions leave an optional list with a mistake in it out, and keep the rest of the file.
        assertTrue(file.orElseThrow().crafts().isEmpty());
        *///?}
    }

    @Test
    @DisplayName("Every shipped file keeps the rules, for buildings that exist and open places for its trade")
    void shipped() throws IOException {
        Path data = root().resolve("data/nerocolonies/nerocolonies");
        List<Path> files;
        try (Stream<Path> walk = Files.list(data.resolve("making"))) {
            files = walk.sorted().toList();
        }
        assertTrue(files.size() >= 9, "the mod's own workshops");
        Set<String> named = new HashSet<>();
        for (Path path : files) {
            String name = path.getFileName().toString();
            String json = Files.readString(path, StandardCharsets.UTF_8);
            MakingDefinition file = read("nerocolonies:" + name.replace(".json", ""), json);
            assertNull(MakingRules.violation(file), name);
            for (Identifier building : file.buildings()) {
                Path blueprint = data.resolve("blueprints/" + building.getPath() + ".json");
                assertTrue(Files.isRegularFile(blueprint), name + " names " + building);
                JsonObject read = JsonParser.parseString(Files.readString(blueprint, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                JsonArray unlocks = read.has("unlocks") ? read.getAsJsonArray("unlocks") : new JsonArray();
                Set<String> trades = new HashSet<>();
                for (JsonElement trade : unlocks) {
                    trades.add(trade.getAsString());
                }
                assertTrue(trades.contains(file.trade().toString()), building + " has no place for " + file.trade());
            }
            file.crafts().forEach(item -> assertTrue(named.add(name + "craft" + item.label()),
                    name + " names " + item.label() + " twice"));
        }
    }

    private static Path root() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        return dir.resolve("common/src/main/resources");
    }
}
