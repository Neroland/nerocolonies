package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The {@code nerocolonies:work_sites} store's rows survive a save, a sparse row loads with defaults, and a
 * site only ever grows. Works on the sites and their rows only (nested classes, and the inlined
 * {@code MAX_SITES} constant), so the saved-data class itself is never initialised.
 */
class ColonyWorkSitesCodecTest {

    private static final UUID COLONY = UUID.fromString("5a1d2c3b-7e4f-4a6b-8c9d-0e1f2a3b4c5d");

    private static ColonyConstruction.PlotRect fullQuarry() {
        return new ColonyConstruction.PlotRect(new BlockPos(40, 63, -12), 11, 11);
    }

    @Test
    @DisplayName("a colony's sites round-trip through their row codec")
    void roundTrip() {
        ColonyWorkSites.Site quarry = new ColonyWorkSites.Site(WorkSites.QUARRY, new BlockPos(30, 64, -10).asLong(),
                fullQuarry(), 2);
        quarry.setCursor(57);
        quarry.setDressed(12);
        ColonyWorkSites.Site field = new ColonyWorkSites.Site(WorkSites.FIELD, new BlockPos(-5, 70, 3).asLong(),
                new ColonyConstruction.PlotRect(new BlockPos(-30, 69, 0), 15, 15), 1);
        field.setExhausted(true);

        ColonyWorkSites.Row row = ColonyWorkSites.Row.of(COLONY, List.of(quarry, field));
        JsonElement saved = ColonyWorkSites.Row.CODEC.encodeStart(JsonOps.INSTANCE, row).getOrThrow();
        ColonyWorkSites.Row read = ColonyWorkSites.Row.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(row, read);

        List<ColonyWorkSites.Site> loaded = read.toSites();
        assertEquals(2, loaded.size());
        ColonyWorkSites.Site q = loaded.get(0);
        assertEquals(WorkSites.QUARRY, q.kind());
        assertEquals(new BlockPos(30, 64, -10).asLong(), q.owner());
        assertEquals(fullQuarry(), q.reserve());
        assertEquals(2, q.level());
        assertEquals(57, q.cursor());
        assertEquals(12, q.dressed());
        assertFalse(q.exhausted());
        assertTrue(loaded.get(1).exhausted());
        assertEquals(WorkSites.FIELD, loaded.get(1).kind());
    }

    @Test
    @DisplayName("a row with only a colony id, or a site with only its kind, owner and reserve, loads with defaults")
    void sparseRows() {
        JsonElement empty = JsonParser.parseString("{ \"colony\": \"" + COLONY + "\" }");
        ColonyWorkSites.Row bare = ColonyWorkSites.Row.CODEC.parse(JsonOps.INSTANCE, empty).getOrThrow();
        assertEquals(COLONY, bare.colony());
        assertTrue(bare.toSites().isEmpty());

        JsonElement sparse = JsonParser.parseString("{ \"colony\": \"" + COLONY + "\", \"sites\": [ { \"kind\": "
                + "\"quarry\", \"owner\": 12345, \"reserve\": { \"origin\": [1, 60, 2], \"size_x\": 11, "
                + "\"size_z\": 11 } } ] }");
        ColonyWorkSites.Row row = ColonyWorkSites.Row.CODEC.parse(JsonOps.INSTANCE, sparse).getOrThrow();
        List<ColonyWorkSites.Site> sites = row.toSites();
        assertEquals(1, sites.size());
        ColonyWorkSites.Site site = sites.get(0);
        assertEquals(1, site.level());
        assertEquals(0, site.cursor());
        assertEquals(0, site.dressed());
        assertFalse(site.exhausted());
        assertEquals(12345L, site.owner());
        assertEquals(new BlockPos(1, 60, 2), site.reserve().origin());
    }

    @Test
    @DisplayName("a saved level above what the reserve allows loads capped; duplicates and overflow are dropped")
    void capsOnLoad() {
        ColonyConstruction.PlotRect small = new ColonyConstruction.PlotRect(new BlockPos(0, 64, 0), 7, 7);
        List<ColonyWorkSites.SiteRow> rows = new ArrayList<>();
        rows.add(new ColonyWorkSites.SiteRow(WorkSites.QUARRY, 1L, small, 3, -4, -2, false));
        rows.add(new ColonyWorkSites.SiteRow(WorkSites.QUARRY, 1L, small, 1, 0, 0, false));
        for (int i = 0; i < ColonyWorkSites.MAX_SITES + 5; i++) {
            rows.add(new ColonyWorkSites.SiteRow(WorkSites.FIELD, 100L + i, fullQuarry(), 1, 0, 0, false));
        }
        List<ColonyWorkSites.Site> sites = new ColonyWorkSites.Row(COLONY, rows).toSites();
        assertEquals(ColonyWorkSites.MAX_SITES, sites.size());
        ColonyWorkSites.Site first = sites.get(0);
        assertEquals(1, first.level(), "a small reserve holds level 1 only");
        assertEquals(0, first.cursor());
        assertEquals(0, first.dressed());
        assertEquals(WorkSites.FIELD, sites.get(1).kind(), "the duplicate quarry was dropped");
    }

    @Test
    @DisplayName("a level rise restarts the dig cursor and the fencing; a site never shrinks")
    void levelUp() {
        ColonyWorkSites.Site site = new ColonyWorkSites.Site(WorkSites.QUARRY, 7L, fullQuarry(), 1);
        site.setCursor(120);
        site.setDressed(19);
        site.setExhausted(true);
        assertEquals(5, site.activeSide());
        assertEquals(3, site.activeOffset());

        assertTrue(site.raiseTo(2));
        assertEquals(2, site.level());
        assertEquals(0, site.cursor(), "the cursor restarts for the bigger order");
        assertEquals(0, site.dressed(), "the wider ring is laid afresh");
        assertFalse(site.exhausted(), "a wider pit has fresh ground");
        assertEquals(7, site.activeSide());
        assertEquals(2, site.activeOffset());

        site.setCursor(40);
        assertFalse(site.raiseTo(1), "a building that went back to level 1 does not shrink its site");
        assertEquals(2, site.level());
        assertEquals(40, site.cursor(), "no rise, no reset");
        assertFalse(site.raiseTo(2));
        assertEquals(40, site.cursor());

        assertTrue(site.raiseTo(5));
        assertEquals(3, site.level(), "clamped to the top level");
        assertEquals(9, site.activeSide());
        assertEquals(1, site.activeOffset());
    }

    @Test
    @DisplayName("a site on a small reserve stays at level 1 whatever its building's level")
    void smallReserveNeverGrows() {
        ColonyWorkSites.Site site = new ColonyWorkSites.Site(WorkSites.FIELD, 9L,
                new ColonyConstruction.PlotRect(new BlockPos(0, 64, 0), 11, 11), 1);
        site.setCursor(3);
        assertFalse(site.raiseTo(3));
        assertEquals(1, site.level());
        assertEquals(3, site.cursor());
        assertEquals(1, site.maxLevel());
    }

    @Test
    @DisplayName("a pen round-trips with the ring it is retiring; a quarry or field never keeps one")
    void penRoundTrip() {
        ColonyConstruction.PlotRect reserve = new ColonyConstruction.PlotRect(new BlockPos(8, 64, 8), 13, 13);
        ColonyWorkSites.Site pen = new ColonyWorkSites.Site(WorkSites.PEN, 77L, reserve, 1);
        assertEquals(7, pen.activeSide());
        assertEquals(0, pen.retiring());
        assertTrue(pen.raiseTo(3));
        assertEquals(1, pen.retiring(), "the level-1 ring stays until the level-3 ring is whole");
        assertEquals(11, pen.activeSide());

        ColonyWorkSites.Row row = ColonyWorkSites.Row.of(COLONY, List.of(pen));
        JsonElement saved = ColonyWorkSites.Row.CODEC.encodeStart(JsonOps.INSTANCE, row).getOrThrow();
        ColonyWorkSites.Row read = ColonyWorkSites.Row.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(row, read);
        ColonyWorkSites.Site loaded = read.toSites().get(0);
        assertEquals(WorkSites.PEN, loaded.kind());
        assertEquals(3, loaded.level());
        assertEquals(1, loaded.retiring());

        loaded.setRetiring(0);
        assertEquals(0, loaded.retiring());
        loaded.setRetiring(9);
        assertEquals(2, loaded.retiring(), "never the current level or above");

        ColonyWorkSites.Site quarry = new ColonyWorkSites.Site(WorkSites.QUARRY, 7L, fullQuarry(), 1);
        assertTrue(quarry.raiseTo(2));
        assertEquals(0, quarry.retiring(), "a quarry takes its old ring back at once");
    }

    @Test
    @DisplayName("a pen growing twice keeps the oldest ring still standing")
    void penGrowsTwice() {
        ColonyWorkSites.Site pen = new ColonyWorkSites.Site(WorkSites.PEN, 77L,
                new ColonyConstruction.PlotRect(new BlockPos(0, 64, 0), 13, 13), 1);
        assertTrue(pen.raiseTo(2));
        assertEquals(1, pen.retiring());
        assertTrue(pen.raiseTo(3));
        assertEquals(1, pen.retiring(), "the level-1 ring is still the oldest");
        JsonElement old = JsonParser.parseString("{ \"colony\": \"" + COLONY + "\", \"sites\": [ { \"kind\": "
                + "\"pen\", \"owner\": 5, \"reserve\": { \"origin\": [0, 64, 0], \"size_x\": 13, "
                + "\"size_z\": 13 }, \"level\": 2 } ] }");
        ColonyWorkSites.Site fromOld = ColonyWorkSites.Row.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow().toSites()
                .get(0);
        assertEquals(0, fromOld.retiring(), "a row saved without one has no retiring ring");
        assertEquals(2, fromOld.level());
    }
}
