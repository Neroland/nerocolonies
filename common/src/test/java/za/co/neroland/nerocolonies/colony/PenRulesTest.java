package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Which animals a Beastkeeper may herd, breed and cull, and when the pen gate stands open. */
class PenRulesTest {

    private static final PenRules.Animal COW = new PenRules.Animal(true, false, false, false, false, false);

    @Test
    @DisplayName("only an unclaimed animal of a penned kind is handled: no pet, guardian, lead, name or rider")
    void handled() {
        assertTrue(COW.handled());
        assertFalse(new PenRules.Animal(false, false, false, false, false, false).handled(), "not a penned kind");
        assertFalse(new PenRules.Animal(true, true, false, false, false, false).handled(), "somebody's pet");
        assertFalse(new PenRules.Animal(true, false, true, false, false, false).handled(), "a guardian");
        assertFalse(new PenRules.Animal(true, false, false, true, false, false).handled(), "on a lead");
        assertFalse(new PenRules.Animal(true, false, false, false, true, false).handled(), "named");
        assertFalse(new PenRules.Animal(true, false, false, false, false, true).handled(), "ridden");
    }

    @Test
    @DisplayName("an untamed, ownerless tamable animal is nobody's pet; a tame or owned one always is")
    void claimedPet() {
        assertFalse(PenRules.claimedPet(false, false, false), "cannot be tamed");
        assertFalse(PenRules.claimedPet(false, true, true), "not tamable: never a pet");
        assertFalse(PenRules.claimedPet(true, false, false), "untamed and ownerless");
        assertTrue(PenRules.claimedPet(true, true, false), "tame");
        assertTrue(PenRules.claimedPet(true, false, true), "owned");
        assertTrue(PenRules.claimedPet(true, true, true), "tame and owned");
        PenRules.Animal untamed = new PenRules.Animal(true, PenRules.claimedPet(true, false, false), false, false,
                false, false);
        assertTrue(untamed.handled(), "an untamed tamable animal of a penned kind is penned like any other");
        assertTrue(PenRules.mayHerd(untamed, true, false, true, 0, 6));
        assertTrue(PenRules.mayCull(untamed, false));
        assertTrue(PenRules.mayTend(untamed, false));
        PenRules.Animal pet = new PenRules.Animal(true, PenRules.claimedPet(true, true, false), false, false, false,
                false);
        assertFalse(PenRules.mayHerd(pet, true, false, true, 0, 6), "a tame animal is never herded");
        assertFalse(PenRules.mayCull(pet, false), "a tame animal is never culled");
        assertFalse(PenRules.mayTend(pet, false), "a tame animal is never tended");
    }

    @Test
    @DisplayName("pen-less breeding takes any animal but a pet, and a tamable one only of a penned kind")
    void breedLoose() {
        assertTrue(PenRules.mayBreedLoose(false, false, false), "a cow outside the tag breeds as before");
        assertTrue(PenRules.mayBreedLoose(false, false, true));
        assertTrue(PenRules.mayBreedLoose(true, false, true), "untamed tamable of a penned kind");
        assertFalse(PenRules.mayBreedLoose(true, false, false), "untamed tamable of another kind");
        assertFalse(PenRules.mayBreedLoose(true, true, true), "somebody's pet");
        assertFalse(PenRules.mayBreedLoose(true, true, false));
    }

    @Test
    @DisplayName("an animal is herded only from inside the claim, outside the pen, in range, while its kind is under the cap")
    void herd() {
        assertTrue(PenRules.mayHerd(COW, true, false, true, 5, 6));
        assertFalse(PenRules.mayHerd(COW, false, false, true, 5, 6), "outside the claim");
        assertFalse(PenRules.mayHerd(COW, true, true, true, 5, 6), "already in the pen");
        assertFalse(PenRules.mayHerd(COW, true, false, false, 5, 6), "out of range");
        assertFalse(PenRules.mayHerd(COW, true, false, true, 6, 6), "the kind is at the cap");
        assertFalse(PenRules.mayHerd(new PenRules.Animal(true, false, false, false, true, false), true, false, true,
                0, 6), "named");
    }

    @Test
    @DisplayName("a kind breeds while under the cap, young included")
    void breed() {
        assertTrue(PenRules.mayBreed(0, 6));
        assertTrue(PenRules.mayBreed(5, 6));
        assertFalse(PenRules.mayBreed(6, 6));
        assertFalse(PenRules.mayBreed(9, 6));
    }

    @Test
    @DisplayName("a cull is due only over the cap, and never takes a kind below two grown animals")
    void cull() {
        assertFalse(PenRules.cullDue(6, 0, 6), "at the cap is not over it");
        assertTrue(PenRules.cullDue(7, 0, 6));
        assertTrue(PenRules.cullDue(3, 4, 6), "young count towards the cap");
        assertFalse(PenRules.cullDue(2, 9, 6), "never below two grown animals");
        assertFalse(PenRules.cullDue(1, 9, 6));
        assertEquals(2, PenRules.MIN_ADULTS);
        assertTrue(PenRules.mayCull(COW, false));
        assertFalse(PenRules.mayCull(COW, true), "never a young one");
        assertFalse(PenRules.mayCull(new PenRules.Animal(true, false, false, false, true, false), false), "named");
    }

    @Test
    @DisplayName("the gate stands open only while a herded animal is within four blocks of it")
    void gate() {
        assertTrue(PenRules.gateOpen(true, 0.0D));
        assertTrue(PenRules.gateOpen(true, 16.0D));
        assertFalse(PenRules.gateOpen(true, 16.5D));
        assertFalse(PenRules.gateOpen(false, 0.0D), "nothing herded: shut");
    }

    @Test
    @DisplayName("the penned tag ships with the four farm animals")
    void pennedTag() throws IOException {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null && !Files.isDirectory(dir.resolve("common").resolve("src").resolve("main"))) {
            dir = dir.getParent();
        }
        assertNotNull(dir, "repository root not found");
        Path file = dir.resolve("common/src/main/resources/data/nerocolonies/tags/entity_type/penned.json");
        assertTrue(Files.isRegularFile(file), "missing tag nerocolonies:penned");
        JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        Set<String> values = new HashSet<>();
        for (JsonElement value : json.getAsJsonArray("values")) {
            values.add(value.isJsonObject() ? value.getAsJsonObject().get("id").getAsString() : value.getAsString());
        }
        assertEquals(Set.of("minecraft:cow", "minecraft:sheep", "minecraft:pig", "minecraft:chicken"), values);
    }

    @Test
    @DisplayName("a Rancher tends only grown animals the colony may handle")
    void tend() {
        assertTrue(PenRules.mayTend(COW, false));
        assertFalse(PenRules.mayTend(COW, true), "a young animal is left alone");
        assertFalse(PenRules.mayTend(new PenRules.Animal(true, false, false, false, true, false), false), "named");
        assertFalse(PenRules.mayTend(new PenRules.Animal(false, false, false, false, false, false), false),
                "not a penned kind");
        assertFalse(PenRules.mayTend(new PenRules.Animal(true, false, false, true, false, false), false), "on a lead");
    }

    @Test
    @DisplayName("a cow is milked at most once per cooldown; a new world starts the clock again")
    void milk() {
        assertTrue(PenRules.milkDue(WorkAccounting.NEVER, 0L), "never milked");
        assertFalse(PenRules.milkDue(1000L, 1000L + PenRules.MILK_COOLDOWN - 1));
        assertTrue(PenRules.milkDue(1000L, 1000L + PenRules.MILK_COOLDOWN));
        assertTrue(PenRules.milkDue(5000L, 100L), "a clock that went back");
    }
}
