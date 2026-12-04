package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.Blueprint;

/** The gallery's mod-building district (0.18.0): its own avenues, and no change at all without one. */
class GalleryModBuildingsTest {

    private static Blueprint blueprint(String ns, String path, String category, int width) {
        String row = "#".repeat(width);
        return Blueprint.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{ \"stage\": \"settled\", \"category\": \"" + category + "\", \"palette\": { \"#\": \"minecraft:stone\" }, "
                        + "\"layers\": [ [ \"" + row + "\", \"" + row + "\" ] ] }"))
                .getOrThrow().withId(Identifier.fromNamespaceAndPath(ns, path));
    }

    private static final GalleryLayout.Court COURT = new GalleryLayout.Court(20, 20, 20);

    private static final Predicate<Blueprint> MODS = blueprint -> !"nerocolonies".equals(blueprint.id().getNamespace());

    private static List<Blueprint> natives() {
        List<Blueprint> out = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            out.add(blueprint("nerocolonies", "native_" + i, "civic", 7));
        }
        out.add(blueprint("nerocolonies", "monument", "landmark", 9));
        return out;
    }

    @Test
    @DisplayName("with no mod buildings, the layout is exactly the one without the district")
    void noModsNoChange() {
        List<Blueprint> exhibits = natives();
        GalleryLayout.Plan without = GalleryLayout.plan(exhibits, COURT);
        GalleryLayout.Plan with = GalleryLayout.plan(exhibits, COURT, MODS);
        assertEquals(without, with);
        GalleryLayout.Plan empty = GalleryLayout.plan(List.of(), COURT, MODS);
        assertTrue(empty.slots().isEmpty());
        assertTrue(empty.radius() > 0, "an empty gallery still has its court");
    }

    @Test
    @DisplayName("mod buildings stand in their own avenues, beyond every ordinary avenue, landmarks included")
    void ownAvenues() {
        List<Blueprint> exhibits = new ArrayList<>(natives());
        exhibits.add(blueprint("examplemod", "relay_post", "industry", 5));
        exhibits.add(blueprint("examplemod", "signal_spire", "landmark", 5));
        exhibits.add(blueprint("anothermod", "dish", "civic", 5));
        GalleryLayout.Plan plan = GalleryLayout.plan(GalleryLayout.exhibits(map(exhibits)), COURT, MODS);
        assertEquals(exhibits.size(), plan.slots().size(), "every exhibit placed once");

        // The far edge of the ordinary avenues on each side of the court.
        int nativeNorth = 0;
        int nativeSouth = 0;
        for (GalleryLayout.Slot slot : plan.slots()) {
            if (!MODS.test(slot.blueprint()) && !GalleryLayout.showpiece(slot.blueprint())) {
                if (slot.z() < 0) {
                    nativeNorth = Math.max(nativeNorth, -slot.z());
                } else {
                    nativeSouth = Math.max(nativeSouth, slot.z() + slot.depth() - 1);
                }
            }
        }
        int modsSeen = 0;
        for (GalleryLayout.Slot slot : plan.slots()) {
            if (!MODS.test(slot.blueprint())) {
                continue;
            }
            modsSeen++;
            if (slot.z() < 0) {
                assertTrue(-(slot.z() + slot.depth() - 1) > nativeNorth, slot.blueprint().id() + " beyond the north avenues");
            } else {
                assertTrue(slot.z() > nativeSouth, slot.blueprint().id() + " beyond the south avenues");
            }
        }
        assertEquals(3, modsSeen, "the mod landmark joins the district, not the ring");
        for (GalleryLayout.Slot a : plan.slots()) {
            for (GalleryLayout.Slot b : plan.slots()) {
                if (a != b) {
                    boolean apart = a.x() + a.width() <= b.x() || b.x() + b.width() <= a.x()
                            || a.z() + a.depth() <= b.z() || b.z() + b.depth() <= a.z();
                    assertTrue(apart, a.blueprint().id() + " overlaps " + b.blueprint().id());
                }
            }
        }
    }

    @Test
    @DisplayName("a power building (0.22.0) joins the mod district like any mod building, inside the size limit")
    void powerBuildingInDistrict() throws java.io.IOException {
        java.nio.file.Path dir = repoRoot().resolve("common/src/test/resources/data/examplemod/nerocolonies/blueprints");
        List<Blueprint> exhibits = new ArrayList<>(natives());
        try (java.util.stream.Stream<java.nio.file.Path> files = java.nio.file.Files.list(dir)) {
            for (java.nio.file.Path file : files.sorted().toList()) {
                String name = file.getFileName().toString();
                exhibits.add(Blueprint.CODEC.parse(JsonOps.INSTANCE,
                        JsonParser.parseString(java.nio.file.Files.readString(file))).getOrThrow()
                        .withId(Identifier.fromNamespaceAndPath("examplemod", name.substring(0, name.length() - 5))));
            }
        }
        List<Blueprint> shown = GalleryLayout.exhibits(map(exhibits));
        GalleryLayout.Plan plan = GalleryLayout.plan(shown, COURT, MODS);
        assertEquals(shown.size(), plan.slots().size(), "every exhibit placed once");
        assertTrue(plan.side() <= GalleryLayout.MAX_SIDE, "side " + plan.side());
        assertEquals(1, plan.slots().stream()
                .filter(slot -> slot.blueprint().id().getPath().equals("power_shed")).count());
    }

    private static java.nio.file.Path repoRoot() {
        java.nio.file.Path dir = java.nio.file.Path.of("").toAbsolutePath();
        while (dir != null && !java.nio.file.Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        org.junit.jupiter.api.Assertions.assertNotNull(dir, "repository root not found");
        return dir;
    }

    private static Map<Identifier, Blueprint> map(List<Blueprint> blueprints) {
        Map<Identifier, Blueprint> out = new java.util.LinkedHashMap<>();
        for (Blueprint blueprint : blueprints) {
            out.put(blueprint.id(), blueprint);
        }
        return out;
    }
}
