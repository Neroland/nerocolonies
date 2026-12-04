package za.co.neroland.nerocolonies.content;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

/**
 * Checks a mod's blueprint files against the mod-building rules without a game (since 0.18.0): the same
 * codec the content load uses, then {@link ModBuildingRules#violation}. Used by the sibling test, and usable
 * from any other mod's tests. Pure: files and JSON only, no registry and no server.
 *
 * <p>A blueprint backed by a structure file ({@code "structure"}) has no palette until the game reads the
 * structure, so only its materials, stage and upgrade are checked here; the content load checks its blocks.
 */
public final class ModBuildingValidator {

    private ModBuildingValidator() {
    }

    /** One file's verdict: its id and every problem found (empty when it passes). */
    public record Result(Identifier id, List<String> problems) {

        public boolean ok() {
            return this.problems.isEmpty();
        }
    }

    /** Checks one blueprint's JSON as a mod building of {@code namespace}. */
    public static Result validate(Identifier id, JsonElement json) {
        List<String> problems = new ArrayList<>();
        var parsed = Blueprint.CODEC.parse(JsonOps.INSTANCE, json);
        if (parsed.result().isEmpty()) {
            problems.add("does not parse: " + parsed.error().map(e -> e.message()).orElse("unknown error"));
            return new Result(id, problems);
        }
        Blueprint blueprint = parsed.result().get().withId(id);
        String reason = ModBuildingRules.violation(blueprint);
        if (reason != null) {
            problems.add(reason);
        }
        if (blueprint.structure().isEmpty() && blueprint.hasGrid()) {
            int placed = 0;
            for (String row : blueprint.layout()) {
                for (int i = 0; i < row.length(); i++) {
                    String text = blueprint.palette().get(row.charAt(i));
                    Identifier block = text == null ? null : ModBuildingRules.paletteBlock(text);
                    if (block != null && !ModBuildingRules.AIR.contains(block.toString())) {
                        placed++;
                    }
                }
            }
            if (placed == 0) {
                problems.add("places no blocks at all");
            }
        }
        return new Result(id, problems);
    }

    /**
     * Checks every {@code *.json} under {@code dir} (recursively) as a mod building of {@code namespace}. The
     * id of each is {@code namespace:<path without .json>}, as the content load derives it.
     */
    public static List<Result> validateDirectory(String namespace, Path dir) throws IOException {
        List<Result> out = new ArrayList<>();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(dir)) {
            files = walk.filter(p -> p.toString().endsWith(".json")).sorted().toList();
        }
        for (Path file : files) {
            String path = dir.relativize(file).toString().replace('\\', '/');
            path = path.substring(0, path.length() - ".json".length()).toLowerCase(Locale.ROOT);
            Identifier id = Identifier.fromNamespaceAndPath(namespace, path);
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                out.add(validate(id, JsonParser.parseReader(reader)));
            } catch (RuntimeException e) {
                out.add(new Result(id, List.of("could not be read (" + e.getClass().getSimpleName() + ")")));
            }
        }
        return out;
    }
}
