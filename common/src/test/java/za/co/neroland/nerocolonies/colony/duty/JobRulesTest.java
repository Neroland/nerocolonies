package za.co.neroland.nerocolonies.colony.duty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The jobs' own arithmetic, their saved state, and what is read from other mods' answers. */
class JobRulesTest {

    @Test
    @DisplayName("A done job waits its full time, one that failed is tried again sooner")
    void nextTime() {
        assertEquals(1_000L + 60 * 100, JobRules.next(1_000L, 60, true, 100));
        assertEquals(1_000L + JobRules.RETRY_CYCLES * 100, JobRules.next(1_000L, 60, false, 100));
        assertEquals(1_000L + 3 * 100, JobRules.next(1_000L, 3, false, 100), "never later than usual");
    }

    @Test
    @DisplayName("The colony steps in only after the Neran had its turn")
    void fallback() {
        assertFalse(JobRules.cycleSteps(1_000L, 1_000L, 100));
        assertFalse(JobRules.cycleSteps(1_199L, 1_000L, 100));
        assertTrue(JobRules.cycleSteps(1_200L, 1_000L, 100));
    }

    @Test
    @DisplayName("Morale adds up, but never past the cap")
    void morale() {
        assertEquals(5, JobRules.mood(List.of(2, 3), 8));
        assertEquals(8, JobRules.mood(List.of(5, 5), 8));
        assertEquals(0, JobRules.mood(List.of(), 8));
        assertEquals(0, JobRules.trophyMorale(0, 3));
        assertEquals(1, JobRules.trophyMorale(1, 3));
        assertEquals(3, JobRules.trophyMorale(20, 3));
        assertEquals(3, JobRules.trophyMorale(500, 3));
        assertEquals(0, JobRules.trophyMorale(5, 0));
    }

    @Test
    @DisplayName("The day's notices are different lines, and the same all day")
    void notices() {
        List<Integer> weights = List.of(1, 5, 1, 2, 9);
        List<Integer> today = JobRules.pick(weights, 3, 42L);
        assertEquals(3, new HashSet<>(today).size());
        assertEquals(today, JobRules.pick(weights, 3, 42L));
        assertEquals(5, JobRules.pick(weights, 9, 1L).size(), "never more than there are");
        assertTrue(JobRules.pick(List.of(), 3, 1L).isEmpty());
        assertEquals(List.of(2, 3, 4, 4), List.of(JobRules.notices(1), JobRules.notices(2), JobRules.notices(3),
                JobRules.notices(9)));
        assertEquals(List.of(2, 4, 6), List.of(JobRules.deliveries(1), JobRules.deliveries(2),
                JobRules.deliveries(3)));
    }

    @Test
    @DisplayName("A tournament has one winner, and practice helps without deciding it")
    void tournament() {
        assertEquals(-1, JobRules.champion(List.of(), () -> 0.5D));
        assertEquals(0, JobRules.champion(List.of(7), () -> 0.5D));
        Random random = new Random(7L);
        int[] won = new int[5];
        for (int i = 0; i < 2_000; i++) {
            won[JobRules.champion(List.of(0, 0, 200, 0, 0), random::nextDouble)]++;
        }
        assertTrue(won[2] > 800, "the practised one wins most");
        assertTrue(won[0] > 50 && won[4] > 50, "everybody wins sometimes");
    }

    @Test
    @DisplayName("A job account survives saving, and a new day clears the counts")
    void account() {
        ColonyJobs.Account account = new ColonyJobs.Account(new UUID(3L, 4L));
        account.turn(9L);
        account.faction = Identifier.fromNamespaceAndPath("nerofactions", "space_guild");
        account.delivered = 3;
        account.done.add(2);
        account.off.add(Duty.MUSIC.id());
        account.nextTrip = 77L;
        var saved = ColonyJobs.Account.CODEC.encodeStart(JsonOps.INSTANCE, account).result().orElseThrow();
        ColonyJobs.Account back = ColonyJobs.Account.CODEC.parse(JsonOps.INSTANCE, saved).result().orElseThrow();
        assertEquals(account.colony(), back.colony());
        assertEquals(account.faction(), back.faction());
        assertEquals(3, back.delivered());
        assertEquals(List.of(2), back.done);
        assertEquals(77L, back.nextTrip);
        assertTrue(back.isOff(Duty.MUSIC));
        assertFalse(back.isOff(Duty.WATCH));
        assertFalse(back.turn(9L), "still the same day");
        assertTrue(back.turn(10L));
        assertEquals(0, back.delivered());
        assertTrue(back.done.isEmpty());
        assertTrue(back.isOff(Duty.MUSIC), "a switch is no count");
        for (String word : List.of("player", "owner", "name", "pos")) {
            assertFalse(saved.toString().contains(word), word);
        }
    }

    @Test
    @DisplayName("The watch reads public events of its own world, and drops the place")
    void watch() {
        JsonObject section = JsonParser.parseString("""
                {"events": [
                  {"instanceId": "a", "name": "Meteor shower", "whatToDo": "Stay inside.", "severity": "high",
                   "dimension": "minecraft:overworld", "startsAt": 120000, "x": 12, "z": 90},
                  {"instanceId": "b", "title": "Far away", "dimension": "minecraft:the_nether"},
                  {"instanceId": "", "name": "No number"}, 7, {"instanceId": "c"}
                ]}""").getAsJsonObject();
        List<WatchDuty.Warning> seen = WatchDuty.read(section, "minecraft:overworld", false);
        assertEquals(1, seen.size());
        assertEquals("Meteor shower", seen.get(0).name());
        assertEquals("Stay inside.", seen.get(0).advice());
        assertEquals(2L, seen.get(0).minutes(1_000L));
        assertEquals(0L, seen.get(0).minutes(500_000L));
        assertTrue(WatchDuty.read(null, "minecraft:overworld", true).isEmpty());
        assertTrue(WatchDuty.read(new JsonObject(), "minecraft:overworld", true).isEmpty());
    }

    @Test
    @DisplayName("A chart covers the chunks of the claim and nothing else")
    void chart() {
        long[] cover = ChartDuty.cover(8, 8, 16, -16, -16);
        int bits = 0;
        for (long part : cover) {
            bits += Long.bitCount(part);
        }
        assertEquals(9, bits, "a claim of 16 blocks round the middle of a chunk touches 3 x 3");
        assertEquals(1L, cover[16 * 32 + 16 >>> 6] >>> (16 * 32 + 16 & 63) & 1L);
        assertEquals(0L, cover[0]);
    }

    @Test
    @DisplayName("A disk's notes come out in order, in time and within bounds")
    void disk() {
        Tune tune = Tune.read(new Dynamic<>(JsonOps.INSTANCE, JsonParser.parseString("""
                {"tempo": 150, "tpb": 4, "title": "Mine", "layers": [
                  {"voice": "neronotes:void_bass", "notes": [8, 40, 127, 2, 0, 500, 64, 2]},
                  {"voice": "neronotes:pulse_lead", "notes": [4, 72, 100, 1, 999999, 60, 90, 1, 5]}]}""")));
        assertNotNull(tune);
        assertEquals(List.of(0, 8, 16), tune.notes().stream().map(Tune.Note::at).toList());
        assertEquals(127, tune.notes().get(0).key(), "a wild key is held to what a note can be");
        assertEquals("void_bass", tune.notes().get(2).voice());
        assertNull(Tune.read(new Dynamic<>(JsonOps.INSTANCE, JsonParser.parseString("{}"))));
        assertFalse(Tune.OWN.notes().isEmpty());
        for (int key = 0; key < 128; key++) {
            assertTrue(Tune.blockPitch(key) >= 0.5F && Tune.blockPitch(key) <= 2.0F);
            assertTrue(Tune.pitch("void_bass", key) >= 0.5F && Tune.pitch("void_bass", key) <= 2.0F);
        }
        assertEquals(1.0F, Tune.blockPitch(66), 0.001F);
    }
}
