package za.co.neroland.nerocolonies.colony.duty;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.DutyDefinition;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * The jobs that finished buildings give a colony (since 1.15.0). A job is done once when it is due: by the Neran
 * whose trade it is, or by the colony cycle when nobody came in time, so it never depends on a Neran or a player
 * being there and is never done twice.
 *
 * <p>When each job is due, how it went and the morale it gives are session memory. What must survive a restart is
 * in {@link ColonyJobs}. Nothing here knows a player.
 */
public final class Duties {

    /** A building that gives a job: the best one of its kind. */
    public record Post(ColonyBuildings.Placed placed, DutyDefinition duty, int level) {
    }

    /** Something a job lacks. */
    public record Shortfall(ItemTarget target, int needed, int have) {
    }

    /**
     * How a try went.
     *
     * @param state the last part of the language key that says so
     */
    public record Outcome(boolean worked, String state, List<Shortfall> lacks) {

        public static Outcome done(String state) {
            return new Outcome(true, state, List.of());
        }

        public static Outcome not(String state) {
            return new Outcome(false, state, List.of());
        }

        public static Outcome lacks(String state, ItemTarget target, int needed, int have) {
            return new Outcome(false, state, List.of(new Shortfall(target, needed, have)));
        }
    }

    /** One kind of job. {@code neran} is null when the colony cycle does it. */
    @FunctionalInterface
    interface Work {
        Outcome run(ServerLevel level, Colony colony, Post post, @Nullable ColonistEntity neran);
    }

    private record Mood(int points, long until) {
    }

    private static final class Session {
        @Nullable
        private List<ColonyBuildings.Placed> from;
        private int generation = -1;
        private Map<Duty, Post> posts = Map.of();
        private final Map<Duty, Long> next = new EnumMap<>(Duty.class);
        private final Map<Duty, Outcome> last = new EnumMap<>(Duty.class);
        private final Map<Duty, Mood> moods = new EnumMap<>(Duty.class);
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<Duty, Work> WORK = new EnumMap<>(Duty.class);

    static {
        WORK.put(Duty.RELICS, RelicDuty::run);
        WORK.put(Duty.WATCH, WatchDuty::run);
        WORK.put(Duty.NOTICES, NoticeDuty::run);
        WORK.put(Duty.PATTERNS, PatternDuty::run);
        WORK.put(Duty.CHARTS, ChartDuty::run);
        WORK.put(Duty.MUSIC, MusicDuty::run);
        WORK.put(Duty.DELIVERIES, DeliveryDuty::run);
        WORK.put(Duty.TROPHIES, TrophyDuty::run);
        WORK.put(Duty.GAMES, GameDuty::run);
        WORK.put(Duty.ROBOTS, RobotDuty::run);
    }

    private Duties() {
    }

    // --- what there is ------------------------------------------------------------

    /** The jobs this colony's finished buildings give, whether or not they are switched on. */
    public static Map<Duty, Post> posts(ServerLevel level, Colony colony) {
        if (ColonyDefinitions.duties().isEmpty()) {
            return Map.of();
        }
        Session session = SESSIONS.computeIfAbsent(colony.colonyId(), key -> new Session());
        List<ColonyBuildings.Placed> placed = ColonyBuildings.placed(level, colony);
        if (session.from != placed || session.generation != ColonyDefinitions.generation()) {
            Map<Duty, Post> posts = new EnumMap<>(Duty.class);
            for (ColonyBuildings.Placed building : placed) {
                for (DutyDefinition duty : ColonyDefinitions.dutiesOf(building.structure().blueprint())) {
                    Post post = new Post(building, duty, building.blueprint().level());
                    posts.merge(duty.kind(), post, (old, other) -> other.level() > old.level() ? other : old);
                }
            }
            session.posts = posts;
            session.from = placed;
            session.generation = ColonyDefinitions.generation();
        }
        return session.posts;
    }

    @Nullable
    public static Post post(ServerLevel level, Colony colony, Duty duty) {
        return posts(level, colony).get(duty);
    }

    /** Whether a job may be done here: the server allows it, the colony has not switched it off, no sandbox. */
    public static boolean on(MinecraftServer server, Colony colony, Duty duty) {
        if (!duty.allowed() || ColonyLife.isSandbox(server, colony.colonyId())) {
            return false;
        }
        ColonyJobs.Account account = ColonyJobs.get(server).peek(colony.colonyId());
        return account == null || !account.isOff(duty);
    }

    /** The building of a job that is there and on, or null. */
    @Nullable
    public static Post active(ServerLevel level, Colony colony, Duty duty) {
        Post post = post(level, colony, duty);
        return post != null && on(level.getServer(), colony, duty) ? post : null;
    }

    /** The jobs a trade does in this colony. */
    public static List<Duty> of(ServerLevel level, Colony colony, @Nullable Identifier trade) {
        List<Duty> out = new ArrayList<>();
        posts(level, colony).forEach((duty, post) -> {
            if (post.duty().worker().equals(trade)) {
                out.add(duty);
            }
        });
        return out;
    }

    /** How the last try went, or null when there was none since the server started. */
    @Nullable
    public static Outcome last(UUID colony, Duty duty) {
        Session session = SESSIONS.get(colony);
        return session == null ? null : session.last.get(duty);
    }

    /** How a job stands: {@code off_server}, {@code off}, {@code idle} or how the last try went. */
    public static String state(ServerLevel level, Colony colony, Duty duty) {
        if (!duty.allowed()) {
            return "off_server";
        }
        if (!on(level.getServer(), colony, duty)) {
            return ColonyLife.isSandbox(level.getServer(), colony.colonyId()) ? "idle" : "off";
        }
        Outcome last = last(colony.colonyId(), duty);
        return last == null ? "idle" : last.state();
    }

    // --- doing it -----------------------------------------------------------------

    /** Whether a job waits to be done. */
    public static boolean due(ServerLevel level, Colony colony, Duty duty) {
        Session session = SESSIONS.get(colony.colonyId());
        return session != null && active(level, colony, duty) != null
                && level.getGameTime() >= session.next.getOrDefault(duty, 0L);
    }

    /** Does a due job. Nothing happens when it is not due, so two Nerans cannot do it twice. */
    public static boolean perform(ServerLevel level, Colony colony, Duty duty, @Nullable ColonistEntity neran) {
        Post post = active(level, colony, duty);
        if (post == null || !due(level, colony, duty)) {
            return false;
        }
        Session session = SESSIONS.get(colony.colonyId());
        Outcome outcome;
        try {
            outcome = WORK.get(duty).run(level, colony, post, neran);
        } catch (RuntimeException | LinkageError e) {
            // Another mod's data or answer was at fault. The job waits its full time, the colony goes on.
            NeroColoniesCommon.LOGGER.warn("[NeroColonies] The {} job failed; it is tried again later.", duty.id(), e);
            session.last.put(duty, Outcome.not("failed"));
            session.next.put(duty, JobRules.next(level.getGameTime(), duty.cycles(), true,
                    NeroColoniesConfig.colonyTickInterval()));
            return false;
        }
        session.last.put(duty, outcome);
        session.next.put(duty, JobRules.next(level.getGameTime(), duty.cycles(), outcome.worked(),
                NeroColoniesConfig.colonyTickInterval()));
        return outcome.worked();
    }

    /** Once a colony cycle: does what no Neran did in time. */
    public static void tick(ServerLevel level, Colony colony) {
        Map<Duty, Post> posts = posts(level, colony);
        if (posts.isEmpty()) {
            return;
        }
        Session session = SESSIONS.get(colony.colonyId());
        long now = level.getGameTime();
        int cycle = NeroColoniesConfig.colonyTickInterval();
        for (Duty duty : List.copyOf(posts.keySet())) {
            if (!on(level.getServer(), colony, duty)) {
                session.next.remove(duty);
                session.last.remove(duty);
                session.moods.remove(duty);
                continue;
            }
            long next = session.next.computeIfAbsent(duty, key -> now);
            if (JobRules.cycleSteps(now, next, cycle)) {
                perform(level, colony, duty, null);
            }
        }
        session.moods.values().removeIf(mood -> now > mood.until());
        session.moods.keySet().removeIf(duty -> !posts.containsKey(duty));
    }

    /** Every tick of a loaded colony: the music, and nothing else. */
    public static void everyTick(ServerLevel level, Colony colony) {
        MusicDuty.play(level, colony);
    }

    // --- morale -------------------------------------------------------------------

    /** Lifts morale until the job is due twice over. */
    static void cheer(ServerLevel level, Colony colony, Duty duty, int points) {
        Session session = SESSIONS.computeIfAbsent(colony.colonyId(), key -> new Session());
        if (points <= 0) {
            session.moods.remove(duty);
            return;
        }
        long lasts = 2L * duty.cycles() * NeroColoniesConfig.colonyTickInterval();
        session.moods.put(duty, new Mood(points, level.getGameTime() + lasts));
    }

    /** The morale all jobs give together now. */
    public static int morale(UUID colony) {
        Session session = SESSIONS.get(colony);
        return session == null || session.moods.isEmpty() ? 0
                : JobRules.mood(session.moods.values().stream().map(Mood::points).toList(),
                        NeroColoniesConfig.JOB_MORALE_CAP.get());
    }

    /** What the jobs lack, for the needs list. */
    public static List<Shortfall> shortfalls(ServerLevel level, Colony colony) {
        Session session = SESSIONS.get(colony.colonyId());
        if (session == null) {
            return List.of();
        }
        List<Shortfall> out = new ArrayList<>();
        session.last.forEach((duty, outcome) -> {
            if (!outcome.lacks().isEmpty() && active(level, colony, duty) != null) {
                out.addAll(outcome.lacks());
            }
        });
        return out;
    }

    // --- the end ------------------------------------------------------------------

    /** Forgets a colony on every path that ends one. */
    public static void forget(@Nullable MinecraftServer server, UUID colony) {
        SESSIONS.remove(colony);
        MusicDuty.forget(colony);
        WatchDuty.forget(colony);
        PatternDuty.forget(colony);
        if (server != null) {
            ColonyJobs.get(server).remove(colony);
        }
    }

    public static void clearCaches() {
        SESSIONS.clear();
        MusicDuty.clearCaches();
        WatchDuty.clearCaches();
        PatternDuty.clearCaches();
    }
}
