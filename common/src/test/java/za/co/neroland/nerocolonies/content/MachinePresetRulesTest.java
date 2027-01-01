package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Machine presets (1.14.0): the file rules, whose preset wins, and the files NeroColonies ships. */
class MachinePresetRulesTest {

    private static final Path DATA = Path.of("common/src/main/resources/data/nerocolonies/nerocolonies");

    private static Identifier id(String text) {
        return Identifier.tryParse(text);
    }

    private static TendingDefinition.Stock stock(int keep, int reserve) {
        return new TendingDefinition.Stock(new ItemTarget(Optional.of(id("minecraft:coal")), Optional.empty(), 1),
                keep, reserve, Optional.empty());
    }

    private static MachinePreset.Machine machine(String block, List<TendingDefinition.Stock> inputs, String face) {
        return new MachinePreset.Machine(id(block), inputs, List.of(), face, "any", "any", true, true, 32);
    }

    @Test
    @DisplayName("a preset with a bad amount, side or too many lines is refused")
    void violations() {
        assertNull(MachinePresetRules.violation(machine("a:b", List.of(stock(1, 0)), "up")));
        assertNotNull(MachinePresetRules.violation(machine("a:b", List.of(stock(0, 0)), "up")));
        assertNotNull(MachinePresetRules.violation(machine("a:b", List.of(stock(1, -1)), "up")));
        assertNotNull(MachinePresetRules.violation(machine("a:b", List.of(stock(1, 0)), "north")));
        List<TendingDefinition.Stock> many = new ArrayList<>();
        for (int i = 0; i <= MachinePresetRules.MAX_LINES; i++) {
            many.add(stock(1, 0));
        }
        assertNotNull(MachinePresetRules.violation(machine("a:b", many, "up")));
    }

    @Test
    @DisplayName("the machine's own mod wins, then another mod, then NeroColonies; absent blocks say nothing")
    void ranks() {
        MachinePreset ours = new MachinePreset(id("nerocolonies:a"),
                List.of(machine("mod:one", List.of(), "up"), machine("mod:two", List.of(), "up"),
                        machine("gone:block", List.of(stock(0, 0)), "up")));
        MachinePreset other = new MachinePreset(id("pack:b"),
                List.of(machine("mod:one", List.of(), "side"), machine("mod:two", List.of(), "side")));
        MachinePreset own = new MachinePreset(id("mod:c"), List.of(machine("mod:one", List.of(), "down")));
        List<String> problems = new ArrayList<>();
        Map<Identifier, MachinePreset.Machine> index = MachinePresetRules.index(List.of(ours, other, own),
                block -> block.getNamespace().equals("mod"), (file, reason) -> problems.add(reason));
        assertEquals("down", index.get(id("mod:one")).inputFace());
        assertEquals("side", index.get(id("mod:two")).inputFace());
        assertEquals(2, index.size());
        assertTrue(problems.isEmpty());
    }

    private static Map<String, MachinePreset> shipped() throws IOException {
        Map<String, MachinePreset> out = new java.util.TreeMap<>();
        try (Stream<Path> files = Files.list(ModBuildingFixturesTest.repoRoot().resolve(DATA)
                .resolve("machine_presets"))) {
            for (Path file : files.toList()) {
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    String name = file.getFileName().toString().replace(".json", "");
                    out.put(name, MachinePreset.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                            .getOrThrow().withId(Identifier.fromNamespaceAndPath("nerocolonies", name)));
                }
            }
        }
        return out;
    }

    @Test
    @DisplayName("every shipped preset keeps the rules, names each block once and only its own file's mod")
    void shippedFiles() throws IOException {
        Map<String, MachinePreset> files = shipped();
        assertTrue(files.keySet().containsAll(Set.of("minecraft", "nerotech", "neropower", "neroagriculture",
                "nerospace")));
        Set<Identifier> seen = new HashSet<>();
        files.forEach((name, file) -> {
            assertFalse(file.machines().isEmpty());
            for (MachinePreset.Machine machine : file.machines()) {
                assertNull(MachinePresetRules.violation(machine), machine.block().toString());
                assertEquals(name, machine.block().getNamespace());
                assertTrue(seen.add(machine.block()), machine.block() + " twice");
            }
        });
    }

    @Test
    @DisplayName("every block and item a shipped preset names exists in that mod, where its source is beside ours")
    void siblingNames() throws IOException {
        for (Map.Entry<String, MachinePreset> file : shipped().entrySet()) {
            Path assets = ModBuildingFixturesTest.repoRoot().resolve("../" + file.getKey()
                    + "/common/src/main/resources/assets/" + file.getKey()).normalize();
            if (!Files.isDirectory(assets)) {
                continue;
            }
            for (MachinePreset.Machine machine : file.getValue().machines()) {
                assertTrue(Files.exists(assets.resolve("blockstates/" + machine.block().getPath() + ".json")),
                        machine.block().toString());
                List<TendingDefinition.Stock> lines = new ArrayList<>(machine.inputs());
                lines.addAll(machine.fuel());
                for (TendingDefinition.Stock line : lines) {
                    line.target().item().filter(item -> item.getNamespace().equals(file.getKey())).ifPresent(item ->
                            assertTrue(Files.exists(assets.resolve("items/" + item.getPath() + ".json")),
                                    item.toString()));
                }
            }
        }
    }
}
