package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Mod buildings shipped by sibling Neroland mods checked out next to this repository: every
 * {@code ../<repo>/common/src/main/resources/data/<modid>/nerocolonies/blueprints/} folder is checked against the
 * mod-building rules with {@link ModBuildingValidator}. Skipped when no sibling ships any (a lone checkout, CI).
 */
class SiblingBlueprintsTest {

    /** Every sibling blueprint folder found, as {@code {modid, folder}} pairs. */
    private static List<Object[]> siblingFolders() throws IOException {
        Path root = ModBuildingFixturesTest.repoRoot();
        Path parent = root.getParent();
        List<Object[]> out = new ArrayList<>();
        if (parent == null) {
            return out;
        }
        try (DirectoryStream<Path> repos = Files.newDirectoryStream(parent)) {
            for (Path repo : repos) {
                if (repo.equals(root) || !Files.isDirectory(repo)) {
                    continue;
                }
                Path data = repo.resolve("common/src/main/resources/data");
                if (!Files.isDirectory(data)) {
                    continue;
                }
                try (DirectoryStream<Path> namespaces = Files.newDirectoryStream(data)) {
                    for (Path namespace : namespaces) {
                        String modid = namespace.getFileName().toString();
                        Path folder = namespace.resolve("nerocolonies/blueprints");
                        if (!ModBuildingRules.OWN.equals(modid) && !ModBuildingRules.VANILLA.equals(modid)
                                && Files.isDirectory(folder)) {
                            out.add(new Object[] {modid, folder});
                        }
                    }
                }
            }
        }
        return out;
    }

    @Test
    @DisplayName("every sibling mod building parses and keeps the purity rule")
    void siblings() throws IOException {
        List<Object[]> folders = siblingFolders();
        Assumptions.assumeFalse(folders.isEmpty(), "no sibling repository ships mod buildings");
        List<String> failures = new ArrayList<>();
        for (Object[] entry : folders) {
            String modid = (String) entry[0];
            for (ModBuildingValidator.Result result : ModBuildingValidator.validateDirectory(modid, (Path) entry[1])) {
                for (String problem : result.problems()) {
                    failures.add(result.id() + " " + problem);
                }
            }
        }
        assertTrue(failures.isEmpty(), String.join("\n", failures));
    }
}
