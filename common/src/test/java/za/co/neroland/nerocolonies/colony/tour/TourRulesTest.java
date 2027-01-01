package za.co.neroland.nerocolonies.colony.tour;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.tour.TourRules.Choice;
import za.co.neroland.nerocolonies.colony.tour.TourRules.Kind;
import za.co.neroland.nerocolonies.colony.tour.TourRules.Site;
import za.co.neroland.nerocolonies.colony.tour.TourRules.Stop;

/** Which places a tour shows, and in what order. */
class TourRulesTest {

    private static Site site(String kind, String mod, String trade, int level, int x, int z, boolean attention) {
        return new Site(kind, mod, trade.isEmpty() ? List.of() : List.of(trade), level, x, z, attention,
                trade.isEmpty() ? 0 : 40);
    }

    private static List<String> kinds(List<Site> sites, List<Stop> stops) {
        return stops.stream().map(stop -> sites.get(stop.site()).kind()).collect(Collectors.toList());
    }

    @Test
    @DisplayName("A full tour shows one of each kind, the highest level of it, and says how many there are")
    void oneOfEachKind() {
        List<Site> sites = List.of(site("home", "a", "", 1, 5, 0, false), site("home", "a", "", 3, 40, 0, false),
                site("home", "a", "", 2, 8, 0, false), site("mill", "a", "miller", 1, 20, 0, false));
        List<Stop> stops = TourRules.stops(sites, Choice.FULL, 0, 0, TourRules.MAX_STOPS);
        assertEquals(List.of(new Stop(3, 1), new Stop(1, 3)), stops);
    }

    @Test
    @DisplayName("Of a kind, the one where something is wrong is shown")
    void troubleFirst() {
        List<Site> sites = List.of(site("mill", "a", "miller", 3, 5, 0, false),
                site("mill", "a", "miller", 1, 40, 0, true));
        assertEquals(List.of(new Stop(1, 2)), TourRules.stops(sites, Choice.FULL, 0, 0, 24));
    }

    @Test
    @DisplayName("A tour of one trade shows every workplace of it, but close ones only once")
    void oneTrade() {
        List<Site> sites = List.of(site("farm", "a", "farmer", 1, 0, 10, false),
                site("farm", "a", "farmer", 1, 0, 20, false), site("farm", "a", "farmer", 1, 0, 90, false),
                site("mill", "a", "miller", 1, 0, 15, false));
        assertEquals(List.of(new Stop(0, 2), new Stop(2, 1)),
                TourRules.stops(sites, new Choice(Kind.TRADE, "farmer"), 0, 0, 24));
        assertEquals(List.of(), TourRules.stops(sites, new Choice(Kind.TRADE, "guard"), 0, 0, 24));
    }

    @Test
    @DisplayName("A tour of one mod shows everything that mod adds")
    void oneMod() {
        List<Site> sites = List.of(site("farm", "a", "farmer", 1, 0, 10, false), site("dock", "b", "", 1, 0, 20, false),
                site("port", "b", "", 1, 0, 30, false));
        assertEquals(List.of("dock", "port"),
                kinds(sites, TourRules.stops(sites, new Choice(Kind.MOD, "b"), 0, 0, 24)));
        assertEquals(List.of("a", "b"), TourRules.mods(sites));
        assertEquals(List.of("farmer"), TourRules.trades(sites));
    }

    @Test
    @DisplayName("A big colony's tour stays short, and what needs attention is never left out")
    void capped() {
        List<Site> sites = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            sites.add(site("kind" + i, "a", i % 2 == 0 ? "t" + i : "", 1, i * 7 % 101, i * 13 % 97, i == 59));
        }
        List<Stop> stops = TourRules.stops(sites, Choice.FULL, 0, 0, 24);
        assertEquals(24, stops.size());
        assertTrue(stops.stream().anyMatch(stop -> stop.site() == 59));
        assertEquals(24, stops.stream().map(Stop::site).distinct().count());
    }

    @Test
    @DisplayName("The walk is never longer than going to the places in the order they were built, and always the same")
    void sensibleWalk() {
        Random random = new Random(7);
        for (int round = 0; round < 50; round++) {
            List<Site> sites = new ArrayList<>();
            List<Stop> built = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                sites.add(site("kind" + i, "a", "", 1, random.nextInt(160) - 80, random.nextInt(160) - 80, false));
                built.add(new Stop(i, 1));
            }
            List<Stop> stops = TourRules.stops(sites, Choice.FULL, 0, 0, 24);
            assertEquals(20, stops.size());
            assertTrue(TourRules.length(sites, stops, 0, 0) <= TourRules.length(sites, built, 0, 0));
            assertEquals(stops, TourRules.stops(sites, Choice.FULL, 0, 0, 24));
        }
    }

    @Test
    @DisplayName("Places in a row are visited in that row")
    void row() {
        List<Site> sites = new ArrayList<>();
        for (int x : new int[] {50, 10, 40, 20, 30}) {
            sites.add(site("at" + x, "a", "", 1, x, 0, false));
        }
        assertEquals(List.of("at10", "at20", "at30", "at40", "at50"),
                kinds(sites, TourRules.stops(sites, Choice.FULL, 0, 0, 24)));
    }

    @Test
    @DisplayName("The guide waits for a guest who falls behind, until they are close again")
    void waiting() {
        assertFalse(TourRules.waits(false, 10.0D, 40.0D, 30.0D));
        assertTrue(TourRules.waits(false, 13.0D, 40.0D, 30.0D));
        assertTrue(TourRules.waits(true, 9.0D, 40.0D, 30.0D), "still too far");
        assertFalse(TourRules.waits(true, 6.0D, 40.0D, 30.0D));
        assertFalse(TourRules.waits(false, 30.0D, 5.0D, 30.0D), "a guest who is ahead is not waited for");
    }
}
