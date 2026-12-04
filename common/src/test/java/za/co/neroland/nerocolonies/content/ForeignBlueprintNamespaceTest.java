package za.co.neroland.nerocolonies.content;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.function.Predicate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Which blueprint namespaces this version loads: its own, Minecraft's and any datapack namespace that is
 * not a mod id. Building files a loaded mod ships for NeroColonies 1.0.0 are skipped.
 */
class ForeignBlueprintNamespaceTest {

    /** The mods "loaded" for these cases; Forge and NeoForge also report Minecraft as a mod. */
    private static final Predicate<String> LOADED =
            Set.of("nerocolonies", "minecraft", "nerolandcore", "nerospace")::contains;

    @Test
    @DisplayName("NeroColonies' own blueprints are kept")
    void ownNamespaceKept() {
        assertTrue(ColonyDefinitions.keepsBlueprintNamespace("nerocolonies", LOADED));
    }

    @Test
    @DisplayName("Blueprints in the minecraft namespace are kept")
    void minecraftKept() {
        assertTrue(ColonyDefinitions.keepsBlueprintNamespace("minecraft", LOADED));
    }

    @Test
    @DisplayName("A datapack namespace that is not a mod id is kept")
    void datapackNamespaceKept() {
        assertTrue(ColonyDefinitions.keepsBlueprintNamespace("mypack", LOADED));
    }

    @Test
    @DisplayName("A loaded mod's own blueprints are skipped")
    void loadedModNamespaceSkipped() {
        assertFalse(ColonyDefinitions.keepsBlueprintNamespace("nerospace", LOADED));
        assertFalse(ColonyDefinitions.keepsBlueprintNamespace("nerolandcore", LOADED));
    }
}
