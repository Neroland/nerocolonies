package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Mod buildings (0.18.0): which blueprints are one, and the purity rule they keep. */
class ModBuildingRulesTest {

    /** Mods "loaded" in these tests. */
    private static final Predicate<String> LOADED = Set.of("examplemod", "nerolandcore", "nerospace")::contains;

    private static Blueprint blueprint(String ns, String path, String body) {
        String json = "{ " + body + " }";
        return Blueprint.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()
                .withId(Identifier.fromNamespaceAndPath(ns, path));
    }

    private static Blueprint mod(String palette, String materials, String extra) {
        return blueprint("examplemod", "post", "\"stage\": \"settled\", \"palette\": { " + palette
                + " }, \"layers\": [ [ \"#\" ] ]" + (materials.isEmpty() ? "" : ", \"materials\": [ " + materials + " ]")
                + extra);
    }

    private static final String CORE_MATERIAL = "{ \"item\": \"nerolandcore:starsteel_block\", \"count\": 4 }";

    @Test
    @DisplayName("a mod building is a loaded mod's namespace, never nerocolonies, minecraft or a plain datapack")
    void derivation() {
        assertTrue(ModBuildingRules.isModNamespace("examplemod", LOADED));
        assertTrue(ModBuildingRules.isModNamespace("nerospace", LOADED));
        assertFalse(ModBuildingRules.isModNamespace("nerocolonies", ns -> true), "never NeroColonies' own");
        assertFalse(ModBuildingRules.isModNamespace("minecraft", ns -> true), "never vanilla");
        assertFalse(ModBuildingRules.isModNamespace("my_server_pack", LOADED), "a datapack keeps today's rules");
        assertFalse(ModBuildingRules.isModNamespace("", LOADED));
        assertFalse(ModBuildingRules.isModNamespace(null, LOADED));
        assertTrue(ModBuildingRules.isModBuilding(Identifier.fromNamespaceAndPath("examplemod", "a/b"), LOADED));
        assertFalse(ModBuildingRules.isModBuilding(null, LOADED));
    }

    @Test
    @DisplayName("its own blocks, Neroland Core blocks and the three airs are allowed")
    void pureAccepted() {
        Blueprint pure = mod("\"#\": \"examplemod:relay_core[facing=north]\", \"C\": \"nerolandcore:starsteel_block\", "
                + "\"_\": \"minecraft:air\", \"c\": \"minecraft:cave_air\", \"v\": \"void_air\", \"a\": \"air\"",
                CORE_MATERIAL + ", { \"item\": \"examplemod:relay_core\", \"count\": 1 }, "
                        + "{ \"tag\": \"examplemod:frames\", \"count\": 2 }, "
                        + "{ \"tag\": \"nerolandcore:materials/starsteel\", \"count\": 2 }, "
                        + "{ \"tag\": \"neroland:materials/void_crystal\", \"count\": 1 }",
                ", \"upgrade_to\": \"examplemod:post_2\"");
        assertNull(ModBuildingRules.violation(pure));
        assertTrue(ModBuildingRules.pure(pure));
    }

    @Test
    @DisplayName("a vanilla or another mod's block is refused, naming the block")
    void foreignBlocks() {
        String vanilla = ModBuildingRules.violation(mod("\"#\": \"minecraft:oak_planks\"", CORE_MATERIAL, ""));
        assertNotNull(vanilla);
        assertTrue(vanilla.contains("minecraft:oak_planks"), vanilla);
        String bare = ModBuildingRules.violation(mod("\"#\": \"stone\"", CORE_MATERIAL, ""));
        assertNotNull(bare);
        assertTrue(bare.contains("minecraft:stone"), "a bare id is vanilla: " + bare);
        String sibling = ModBuildingRules.violation(mod("\"#\": \"nerospace:hull\"", CORE_MATERIAL, ""));
        assertNotNull(sibling);
        assertTrue(sibling.contains("nerospace:hull"), sibling);
        assertNotNull(ModBuildingRules.violation(mod("\"#\": \"NotAnId\"", CORE_MATERIAL, "")), "unparseable");
    }

    @Test
    @DisplayName("the first offending palette entry is named, in key order")
    void firstOffender() {
        String reason = ModBuildingRules.violation(mod(
                "\"#\": \"examplemod:core\", \"b\": \"minecraft:bricks\", \"a\": \"minecraft:andesite\"",
                CORE_MATERIAL, ""));
        assertNotNull(reason);
        assertTrue(reason.contains("minecraft:andesite"), "key 'a' sorts before 'b': " + reason);
    }

    @Test
    @DisplayName("materials: own and Core items; own, Core and neroland tags; never vanilla or c: tags")
    void materials() {
        String palette = "\"#\": \"examplemod:core\"";
        assertNotNull(ModBuildingRules.violation(mod(palette, "{ \"item\": \"minecraft:iron_ingot\", \"count\": 1 }", "")));
        assertNotNull(ModBuildingRules.violation(mod(palette, "{ \"tag\": \"c:ingots/iron\", \"count\": 1 }", "")));
        assertNotNull(ModBuildingRules.violation(mod(palette, "{ \"tag\": \"minecraft:planks\", \"count\": 1 }", "")));
        String none = ModBuildingRules.violation(mod(palette, "", ""));
        assertNotNull(none);
        assertTrue(none.contains("no materials"), none);
    }

    @Test
    @DisplayName("never a Starter Works, and never an upgrade into another namespace")
    void starterAndUpgrade() {
        Blueprint starter = blueprint("examplemod", "camp", "\"stage\": \"founding\", \"palette\": { \"#\": "
                + "\"examplemod:core\" }, \"layers\": [ [ \"#\" ] ], \"materials\": [ " + CORE_MATERIAL + " ]");
        String reason = ModBuildingRules.violation(starter);
        assertNotNull(reason);
        assertTrue(reason.contains("Starter Works"), reason);
        assertNotNull(ModBuildingRules.violation(mod("\"#\": \"examplemod:core\"", CORE_MATERIAL,
                ", \"upgrade_to\": \"nerocolonies:neran_cottage_2\"")));
    }

    @Test
    @DisplayName("the load drops an impure mod building with a reason, keeps a pure one, and leaves datapacks alone")
    void loadRule() {
        List<ValidationIssue> issues = new ArrayList<>();
        Set<Identifier> recorded = new HashSet<>();
        Blueprint impure = mod("\"#\": \"minecraft:oak_planks\"", CORE_MATERIAL, "");
        Blueprint pure = mod("\"#\": \"examplemod:core\"", CORE_MATERIAL, "");
        Blueprint pack = blueprint("my_server_pack", "hut", "\"palette\": { \"#\": \"minecraft:oak_planks\" }, "
                + "\"layers\": [ [ \"#\" ] ]");

        assertFalse(ColonyDefinitions.acceptModBuilding(impure, LOADED, issues, recorded));
        assertEquals(1, issues.size());
        assertEquals(ValidationIssue.Severity.DROPPED, issues.get(0).severity());
        assertTrue(issues.get(0).detail().contains("minecraft:oak_planks"));

        assertTrue(ColonyDefinitions.acceptModBuilding(pure, LOADED, issues, recorded));
        assertTrue(ColonyDefinitions.acceptModBuilding(pack, LOADED, issues, recorded), "a datapack: unchanged");
        assertEquals(Set.of(pure.id()), recorded);
        assertEquals(1, issues.size());
    }
}
