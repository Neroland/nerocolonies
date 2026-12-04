package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.WonderDefinition;

/**
 * Wonders in the colony (0.20.0): the store's rows survive a save, stale records are forgotten only on a
 * healthy load, the overlay's region id names no person, and the gallery gives each wonder its own row. Works on
 * the nested row and progress records only, so the saved-data class itself is never initialised.
 */
class WondersTest {

    private static final UUID COLONY = UUID.fromString("7b2e4c1d-9a3f-4e5b-8c6d-1f2a3b4c5d6e");

    private static final ResourceKey<Level> MOON =
            ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("nerocolonies_test", "moon"));

    private static Identifier id(String ns, String path) {
        return Identifier.fromNamespaceAndPath(ns, path);
    }

    private static Blueprint blueprint(String ns, String path, String category, int width, int level, String next) {
        String row = "#".repeat(width);
        return Blueprint.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{ \"stage\": \"thriving\", \"category\": \"" + category + "\", \"level\": " + level
                        + ", \"palette\": { \"#\": \"minecraft:stone\" }, \"layers\": [ [ \"" + row + "\", \"" + row
                        + "\" ] ]" + (next == null ? "" : ", \"upgrade_to\": \"" + ns + ":" + next + "\"") + " }"))
                .getOrThrow().withId(id(ns, path));
    }

    @Test
    @DisplayName("a colony's wonders round-trip through their row codec")
    void rowRoundTrip() {
        ColonyWonders.Progress spire = new ColonyWonders.Progress(id("examplemod", "beacon_tower"), MOON,
                new BlockPos(12, 70, -4), 2, 18);
        ColonyWonders.Row row = new ColonyWonders.Row(COLONY, List.of(spire));
        JsonElement saved = ColonyWonders.Row.CODEC.encodeStart(JsonOps.INSTANCE, row).getOrThrow();
        ColonyWonders.Row read = ColonyWonders.Row.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(row, read);
        assertFalse(saved.toString().contains("player"), "nothing player-shaped in the row: " + saved);
    }

    @Test
    @DisplayName("a sparse progress entry loads with no phases announced and no ring")
    void sparseProgress() {
        JsonElement sparse = JsonParser.parseString("{ \"colony\": \"" + COLONY + "\", \"wonders\": [ { \"wonder\": "
                + "\"examplemod:beacon_tower\", \"dimension\": \"nerocolonies_test:moon\", \"centre\": [1, 2, 3] } ] }");
        ColonyWonders.Row read = ColonyWonders.Row.CODEC.parse(JsonOps.INSTANCE, sparse).getOrThrow();
        assertEquals(1, read.wonders().size());
        ColonyWonders.Progress progress = read.wonders().get(0);
        assertEquals(0, progress.phases());
        assertEquals(0, progress.ring());
        assertEquals(new BlockPos(1, 2, 3), progress.centre());
        assertEquals(5, progress.withPhases(5).phases());
        assertEquals(9, progress.withRing(9).ring());
        assertEquals(0, new ColonyWonders.Progress(progress.wonder(), MOON, BlockPos.ZERO, -3, -7).ring(),
                "negative counts are floored at zero");
    }

    @Test
    @DisplayName("a stale record is forgotten only while the content load is healthy")
    void stale() {
        assertFalse(Wonders.stale(true, true, true), "loaded and standing");
        assertTrue(Wonders.stale(true, false, true), "the wonder is no longer loaded");
        assertTrue(Wonders.stale(true, true, false), "no phase of it stands");
        assertFalse(Wonders.stale(false, false, false), "a broken reload wipes nothing");
    }

    @Test
    @DisplayName("the overlay region names a colony and a wonder, the same every cycle")
    void regionId() {
        Identifier region = Wonders.regionId(COLONY, id("nerospace", "terraforming_spire"));
        assertEquals("nerocolonies", region.getNamespace());
        assertEquals("wonder/" + COLONY + "/nerospace/terraforming_spire", region.getPath());
        assertEquals(region, Wonders.regionId(COLONY, id("nerospace", "terraforming_spire")));
        assertEquals("nerocolonies:wonder_phase", Wonders.CHANNEL_WONDER_PHASE.toString());
    }

    @Test
    @DisplayName("each wonder stands in its own gallery row, phases in order, clear of every other exhibit")
    void galleryRows() {
        Map<Identifier, Blueprint> all = new LinkedHashMap<>();
        for (int i = 0; i < 6; i++) {
            Blueprint b = blueprint("nerocolonies", "native_" + i, "civic", 7, 1, null);
            all.put(b.id(), b);
        }
        List<Blueprint> phases = List.of(
                blueprint("examplemod", "tower_1", "landmark", 5, 1, "tower_2"),
                blueprint("examplemod", "tower_2", "landmark", 7, 2, "tower_3"),
                blueprint("examplemod", "tower_3", "landmark", 9, 3, null));
        for (Blueprint b : phases) {
            all.put(b.id(), b);
        }
        WonderDefinition tower = new WonderDefinition(id("examplemod", "tower"), "",
                List.of(id("examplemod", "tower_1"), id("examplemod", "tower_2"), id("examplemod", "tower_3")),
                ColonyStage.THRIVING, List.of(), Optional.empty());
        WonderDefinition empty = new WonderDefinition(id("examplemod", "nothing"), "",
                List.of(id("examplemod", "missing")), ColonyStage.THRIVING, List.of(), Optional.empty());

        List<List<Blueprint>> rows = GalleryLayout.wonderRows(List.of(tower, empty), all);
        assertEquals(1, rows.size(), "a wonder with no buildable phase has no row");
        assertEquals(phases, rows.get(0));

        GalleryLayout.Court court = new GalleryLayout.Court(20, 20, 20);
        List<Blueprint> exhibits = GalleryLayout.exhibits(all, phase -> tower.phaseOf(phase) > 0);
        assertTrue(exhibits.stream().noneMatch(b -> b.id().getNamespace().equals("examplemod")),
                "wonder phases are not ordinary exhibits");
        GalleryLayout.Plan without = GalleryLayout.plan(exhibits, court, b -> false);
        assertEquals(without, GalleryLayout.plan(exhibits, court, b -> false, List.of()),
                "no wonders, no change");
        GalleryLayout.Plan plan = GalleryLayout.plan(exhibits, court, b -> false, rows);
        assertEquals(exhibits.size() + phases.size(), plan.slots().size(), "every phase shown once");

        List<GalleryLayout.Slot> wonderSlots = new ArrayList<>();
        for (GalleryLayout.Slot slot : plan.slots()) {
            if (slot.blueprint().id().getNamespace().equals("examplemod")) {
                wonderSlots.add(slot);
            }
        }
        assertEquals(3, wonderSlots.size());
        for (int i = 1; i < wonderSlots.size(); i++) {
            assertTrue(wonderSlots.get(i).x() > wonderSlots.get(i - 1).x(), "phases run west to east in order");
            assertEquals(Integer.signum(wonderSlots.get(0).z()), Integer.signum(wonderSlots.get(i).z()),
                    "one row, one side of the court");
        }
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
}
