package za.co.neroland.nerocolonies.colony.designs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerolandcore.plan.PlanCode;
import za.co.neroland.nerolandcore.plan.PlanLimits;

/** The server's folder of designs. A name comes from a player and a file from anywhere. */
class DesignFilesTest {

    @TempDir
    Path folder;

    private static byte[] plan(String block) {
        Plan plan = new Plan.Builder().add(0, 0, 0, block).add(1, 0, 0, "minecraft:stone")
                .build(0, PlanLimits.LARGEST).plan();
        assertNotNull(plan);
        return PlanCode.pack(plan);
    }

    @Test
    void namesBecomePlainFileNames() {
        assertEquals("my_house_2", DesignFiles.nameOf("My House  2!"));
        assertEquals("design", DesignFiles.nameOf("../../"));
        assertEquals("etc_passwd", DesignFiles.nameOf("/etc/passwd"));
        assertTrue(DesignFiles.nameOf("x".repeat(500)).length() <= 40);
    }

    @Test
    void onlyPlainNamesAreLookedUp() {
        for (String bad : new String[] {"", "..", "../secret", "a/b", "a\\b", "a.b", "C:x", "a b", "A", "a-2",
            "x".repeat(41), "a\u0000"}) {
            assertFalse(DesignFiles.safe(bad), bad);
            assertEquals(List.of(), DesignFiles.load(this.folder, bad, PlanLimits.LARGEST));
        }
        assertFalse(DesignFiles.safe(null));
        assertTrue(DesignFiles.safe("my_house_2"));
    }

    @Test
    void levelsComeBackAsTheyWere() {
        List<byte[]> levels = List.of(plan("minecraft:dirt"), plan("minecraft:bricks"));
        assertEquals("farm", DesignFiles.save(this.folder, "Farm", levels));
        assertEquals("farm", DesignFiles.save(this.folder, "Farm", levels)); // the same again makes no new file
        assertEquals("farm_2", DesignFiles.save(this.folder, "Farm", List.of(plan("minecraft:sand"))));
        assertEquals(List.of("farm", "farm_2"), DesignFiles.list(this.folder));
        List<Plan> read = DesignFiles.load(this.folder, "farm", PlanLimits.LARGEST);
        assertEquals(2, read.size());
        assertTrue(read.get(1).blocks().contains("minecraft:bricks"));
    }

    @Test
    void filesThatAreNoDesignsAreNotRead() throws IOException {
        Files.write(this.folder.resolve("junk.plan"), new byte[] {1, 2, 3});
        Files.write(this.folder.resolve("huge.plan"), new byte[PlanCode.LONGEST_FILE + 1]);
        Files.createDirectory(this.folder.resolve("dir.plan"));
        Path outside = Files.write(this.folder.resolve("outside.bin"), plan("minecraft:dirt"));
        try {
            Files.createSymbolicLink(this.folder.resolve("link.plan"), outside);
        } catch (IOException | UnsupportedOperationException e) {
            // not every system lets a test make links
        }
        for (String name : List.of("junk", "huge", "dir", "link", "nothing")) {
            assertEquals(List.of(), DesignFiles.load(this.folder, name, PlanLimits.LARGEST), name);
        }
    }

    @Test
    void aFolderNeverGrowsForEver() throws IOException {
        for (int i = 0; i < 256; i++) {
            Files.write(this.folder.resolve("n" + i + ".plan"), new byte[] {0});
        }
        assertEquals(null, DesignFiles.save(this.folder, "one more", List.of(plan("minecraft:dirt"))));
        assertEquals(DesignFiles.MAX_LISTED, DesignFiles.list(this.folder).size());
    }
}
