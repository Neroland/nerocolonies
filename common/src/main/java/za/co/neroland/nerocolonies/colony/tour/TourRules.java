package za.co.neroland.nerocolonies.colony.tour;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

/**
 * Where a tour goes (since 2.0.0): which of a colony's places are shown, which are shown together, and in what order
 * they are walked to. Plain Java, so the tests work it out without a world.
 */
public final class TourRules {

    /** The most stops a tour has after the Colony Beacon. */
    public static final int MAX_STOPS = 24;

    /** On a tour of one trade or one mod, buildings of a kind this close together are one stop. */
    public static final int TOGETHER = 24;

    /** How often the way is looked over again for a shorter one. */
    private static final int PASSES = 12;

    private TourRules() {
    }

    /** What a tour shows. */
    public enum Kind {
        FULL, TRADE, MOD;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        @Nullable
        public static Kind byId(String id) {
            for (Kind kind : values()) {
                if (kind.id().equals(id)) {
                    return kind;
                }
            }
            return null;
        }
    }

    /**
     * What was asked for.
     *
     * @param what a trade's id, or a mod's id; empty for the whole colony
     */
    public record Choice(Kind kind, String what) {

        public static final Choice FULL = new Choice(Kind.FULL, "");
    }

    /**
     * One place in the colony.
     *
     * @param kind      what it is, without its level: two Mills are of one kind
     * @param mod       the mod it comes from
     * @param trades    the trades that work in it
     * @param level     a higher level shows more, so it is the one that is shown
     * @param attention something is wrong here
     * @param weight    how much it is worth seeing; 0 and up
     */
    public record Site(String kind, String mod, List<String> trades, int level, int x, int z, boolean attention,
            int weight) {

        public Site {
            trades = List.copyOf(trades);
        }
    }

    /**
     * One stop of a tour.
     *
     * @param site  index of the place that is walked to
     * @param alike how many places of its kind it stands for, itself included
     */
    public record Stop(int site, int alike) {
    }

    /** The stops of a tour in walking order, from where the tour starts. */
    public static List<Stop> stops(List<Site> sites, Choice choice, int startX, int startZ, int max) {
        List<Stop> chosen = new ArrayList<>();
        boolean[] taken = new boolean[sites.size()];
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < sites.size(); i++) {
            if (shows(sites.get(i), choice)) {
                order.add(i);
            }
        }
        // The best of a kind is the one that is shown: first one with trouble, then the highest level, then the nearest.
        order.sort(Comparator.<Integer>comparingInt(i -> sites.get(i).attention() ? 0 : 1)
                .thenComparingInt(i -> -sites.get(i).level())
                .thenComparingLong(i -> away(sites.get(i), startX, startZ))
                .thenComparingInt(i -> i));
        for (int i : order) {
            if (taken[i]) {
                continue;
            }
            Site site = sites.get(i);
            int alike = 0;
            for (int j : order) {
                Site other = sites.get(j);
                if (!taken[j] && other.kind().equals(site.kind()) && (choice.kind() == Kind.FULL
                        || Math.max(Math.abs(other.x() - site.x()), Math.abs(other.z() - site.z())) <= TOGETHER)) {
                    taken[j] = true;
                    alike++;
                }
            }
            chosen.add(new Stop(i, alike));
        }
        if (chosen.size() > max) {
            chosen.sort(Comparator.<Stop>comparingInt(stop -> sites.get(stop.site()).attention() ? 0 : 1)
                    .thenComparingInt(stop -> -sites.get(stop.site()).weight())
                    .thenComparingInt(Stop::site));
            chosen = new ArrayList<>(chosen.subList(0, max));
        }
        return walk(sites, chosen, startX, startZ);
    }

    /** Whether a tour shows a place at all. */
    public static boolean shows(Site site, Choice choice) {
        return switch (choice.kind()) {
            case FULL -> true;
            case TRADE -> site.trades().contains(choice.what());
            case MOD -> site.mod().equals(choice.what());
        };
    }

    /** The trades a tour can be asked for, sorted. */
    public static List<String> trades(Collection<Site> sites) {
        Set<String> found = new HashSet<>();
        sites.forEach(site -> found.addAll(site.trades()));
        return found.stream().sorted().toList();
    }

    /** The mods a tour can be asked for, sorted. */
    public static List<String> mods(Collection<Site> sites) {
        return sites.stream().map(Site::mod).distinct().sorted().toList();
    }

    // --- the way ------------------------------------------------------------------

    /** The nearest place next, and then every detour that can be walked the other way round is. */
    private static List<Stop> walk(List<Site> sites, List<Stop> stops, int startX, int startZ) {
        List<Stop> left = new ArrayList<>(stops);
        left.sort(Comparator.comparingInt(Stop::site));
        List<Stop> way = new ArrayList<>(left.size());
        int x = startX;
        int z = startZ;
        while (!left.isEmpty()) {
            int best = 0;
            for (int i = 1; i < left.size(); i++) {
                if (away(sites.get(left.get(i).site()), x, z) < away(sites.get(left.get(best).site()), x, z)) {
                    best = i;
                }
            }
            Stop next = left.remove(best);
            way.add(next);
            x = sites.get(next.site()).x();
            z = sites.get(next.site()).z();
        }
        for (int pass = 0; pass < PASSES; pass++) {
            boolean shorter = false;
            for (int i = 0; i < way.size() - 1; i++) {
                for (int j = i + 1; j < way.size(); j++) {
                    double before = i == 0 ? step(sites, way.get(0), startX, startZ) : step(sites, way.get(i - 1), way.get(i));
                    double after = i == 0 ? step(sites, way.get(j), startX, startZ) : step(sites, way.get(i - 1), way.get(j));
                    if (j + 1 < way.size()) {
                        before += step(sites, way.get(j), way.get(j + 1));
                        after += step(sites, way.get(i), way.get(j + 1));
                    }
                    if (after < before - 0.01D) {
                        java.util.Collections.reverse(way.subList(i, j + 1));
                        shorter = true;
                    }
                }
            }
            if (!shorter) {
                break;
            }
        }
        return List.copyOf(way);
    }

    /** How long a way is, from its start to its last stop. */
    public static double length(List<Site> sites, List<Stop> way, int startX, int startZ) {
        double sum = 0.0D;
        for (int i = 0; i < way.size(); i++) {
            sum += i == 0 ? step(sites, way.get(0), startX, startZ) : step(sites, way.get(i - 1), way.get(i));
        }
        return sum;
    }

    private static double step(List<Site> sites, Stop from, Stop to) {
        Site at = sites.get(from.site());
        return step(sites, to, at.x(), at.z());
    }

    private static double step(List<Site> sites, Stop to, int x, int z) {
        return Math.sqrt(away(sites.get(to.site()), x, z));
    }

    private static long away(Site site, int x, int z) {
        long dx = (long) site.x() - x;
        long dz = (long) site.z() - z;
        return dx * dx + dz * dz;
    }

    // --- walking together ---------------------------------------------------------

    /** The guide stops for a guest farther behind than this, and goes on once they are this near. */
    public static final double WAIT_AT = 12.0D;
    public static final double GO_ON_AT = 7.0D;
    /** Nobody is waited for who is farther from the guide and the next stop than this for {@link #LOST_TICKS}. */
    public static final double LOST_AT = 72.0D;
    public static final int LOST_TICKS = 600;
    /** A tour that nobody moves on for this long is over. */
    public static final int IDLE_TICKS = 6_000;

    /** Whether the guide stands and waits, given that it did or did not a moment ago. */
    public static boolean waits(boolean waiting, double guest, double guestToStop, double guideToStop) {
        // A guest who is ahead is not behind.
        if (guestToStop < guideToStop) {
            return false;
        }
        return guest > (waiting ? GO_ON_AT : WAIT_AT);
    }
}
