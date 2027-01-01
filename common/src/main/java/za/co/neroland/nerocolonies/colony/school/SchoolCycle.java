package za.co.neroland.nerocolonies.colony.school;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.progression.ColonyGates;

/**
 * The School's half of a colony cycle (since 2.0.0), and the one place a Neran's schooling changes.
 *
 * <p>Nerans walk to class, sit down and learn for real ({@code entity/ai/LearnGoal}); the cycle calls them,
 * decides who learns beside whom, and after the morning counts the day's lesson for everybody who could not get
 * there (nobody near, no way through). A lesson or a visit counts once a day either way: the row remembers when the
 * last one was.
 */
public final class SchoolCycle {

    public static final Identifier TEACHER = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "teacher");

    /** How often the classroom is looked at again, in ticks. */
    private static final long LOOK_AGAIN = 600L;
    /** An apprentice walks over to watch about once in this many cycles. */
    private static final int WATCH_ONE_IN = 14;
    /** How near a mentor works for its apprentice to learn from it. */
    private static final double BESIDE_SQR = 24.0D * 24.0D;
    /** How long after the teacher last taught a class is still one. */
    private static final long TAUGHT_RECENTLY = 300L;

    /** Why somebody walks off to learn. */
    public enum Errand {
        LESSON, VISIT, WATCH
    }

    /** One errand: a chair for a lesson, somebody at work for the others. */
    public record Call(Errand errand, @Nullable SchoolSites.Seat seat, @Nullable UUID at) {
    }

    /** What is only worth knowing while the server runs. */
    private static final class Session {
        @Nullable
        SchoolSites.Room room;
        long looked = Long.MIN_VALUE / 2;
        long taughtAt = Long.MIN_VALUE / 2;
        boolean teacher;
        final Map<UUID, Call> calls = new HashMap<>();
        /** Apprentice to mentor. */
        final Map<UUID, UUID> mentors = new HashMap<>();
        /** Who could not get there, until when it is left alone. */
        final Map<UUID, Long> gaveUp = new HashMap<>();
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private SchoolCycle() {
    }

    private static Session session(UUID colony) {
        return SESSIONS.computeIfAbsent(colony, id -> new Session());
    }

    public static void clear() {
        SESSIONS.clear();
    }

    /** The colony is gone, and so is what its School knew. */
    public static void forget(MinecraftServer server, UUID colony) {
        SESSIONS.remove(colony);
        ColonySchool.get(server).remove(colony);
    }

    private static boolean on(MinecraftServer server, @Nullable UUID colony) {
        return colony != null && NeroColoniesConfig.SCHOOL.get() && !ColonyLife.isSandbox(server, colony);
    }

    /** The clock a school day goes by: the game's own where the sun stands still. */
    static long clock(ServerLevel level) {
        return level.dimensionType().hasFixedTime() ? level.getGameTime() : VersionCompat.clockTime(level);
    }

    // --- the cycle --------------------------------------------------------------

    public static void tick(ServerLevel level, Colony colony) {
        Session session = session(colony.colonyId());
        Map<UUID, Call> before = new HashMap<>(session.calls); // whoever is on the way or sits stays where it is
        session.calls.clear();
        session.mentors.clear();
        if (!on(level.getServer(), colony.colonyId())) {
            return;
        }
        ColonySchool store = ColonySchool.get(level.getServer());
        List<ColonistEntity> roster = Population.colonistsOf(level, colony);
        long now = level.getGameTime();
        int school = SchoolSites.level(level, colony);
        session.teacher = roster.stream().anyMatch(SchoolCycle::teaches);
        if (school == 0) {
            session.room = null;
        } else if (now - session.looked >= LOOK_AGAIN || now < session.looked) {
            session.looked = now;
            session.room = SchoolSites.find(level, colony);
        }
        boolean changed = false;
        for (ColonistEntity neran : roster) {
            changed |= keep(store, colony, neran, now);
        }
        if (school > 0) {
            changed |= day(level, colony, store, session, before, roster, now);
            changed |= masters(level, colony, store, roster, school);
        }
        pair(level, colony, store, session, before, roster);
        if (changed) {
            store.setDirty();
        }
    }

    private static boolean teaches(ColonistEntity neran) {
        return !neran.isChildNeran() && TEACHER.equals(neran.professionId());
    }

    /** Brings a row up to date with the Neran it is about. */
    private static boolean keep(ColonySchool store, Colony colony, ColonistEntity neran, long now) {
        Pupil row = store.peek(colony.colonyId(), neran.getUUID());
        if (row == null) {
            return false;
        }
        String name = Pupil.generated(neran.nameToKeep());
        boolean changed = !name.equals(row.name) || row.child != neran.isChildNeran()
                || row.level != neran.professionLevel()
                || !java.util.Objects.equals(row.trade, neran.professionId()) || now - row.seen > 24_000L;
        if (changed) {
            row.name = name;
            row.child = neran.isChildNeran();
            row.trade = neran.professionId();
            row.level = neran.professionLevel();
            row.seen = now;
        }
        return changed;
    }

    /** Whether somebody has lessons: every child, and a grown-up who is to learn another trade. */
    private static boolean learns(ColonistEntity neran, @Nullable Pupil row) {
        return neran.isChildNeran()
                || (row != null && row.wish != null && !row.wish.equals(neran.professionId()));
    }

    private static boolean day(ServerLevel level, Colony colony, ColonySchool store, Session session,
            Map<UUID, Call> before, List<ColonistEntity> roster, long now) {
        long clock = clock(level);
        SchoolRules.Hour hour = SchoolRules.hour(clock);
        List<SchoolSites.Seat> free = new ArrayList<>(session.room == null ? List.of() : session.room.seats());
        for (Call call : before.values()) {
            free.remove(call.seat());
        }
        boolean changed = false;
        List<ColonistEntity> order = new ArrayList<>(roster);
        order.sort(Comparator.comparing(ColonistEntity::isChildNeran).reversed()
                .thenComparing(ColonistEntity::getUUID));
        for (ColonistEntity neran : order) {
            Pupil row = store.peek(colony.colonyId(), neran.getUUID());
            if (!learns(neran, row)) {
                continue;
            }
            if (row == null) {
                row = store.account(colony.colonyId()).row(neran.getUUID(), now);
                keep(store, colony, neran, now);
                changed = true;
            }
            boolean waits = session.gaveUp.getOrDefault(neran.getUUID(), 0L) > now;
            if (session.teacher && SchoolRules.due(clock, now, row.lessonAt)) {
                if (SchoolRules.lessonMissed(clock, now, row.lessonAt)) {
                    lesson(level, colony, neran);
                    changed = true;
                } else if (hour == SchoolRules.Hour.LESSON && session.room != null && !waits) {
                    Call held = before.get(neran.getUUID());
                    if (held != null && held.seat() != null && session.room.seats().contains(held.seat())) {
                        session.calls.put(neran.getUUID(), held);
                    } else if (!free.isEmpty()) {
                        session.calls.put(neran.getUUID(), new Call(Errand.LESSON, free.remove(0), null));
                    }
                }
            }
            if (neran.isChildNeran() && SchoolRules.due(clock, now, row.visitAt)) {
                if (SchoolRules.visitMissed(clock, now, row.visitAt)) {
                    ColonistEntity host = host(level, roster, row, neran);
                    visit(level, colony, neran, host == null ? null : host.professionId());
                    changed = true;
                } else if (hour == SchoolRules.Hour.VISIT && !waits) {
                    ColonistEntity host = host(level, roster, row, neran);
                    if (host != null) {
                        session.calls.put(neran.getUUID(), new Call(Errand.VISIT, null, host.getUUID()));
                    }
                }
            }
        }
        return changed;
    }

    /** Who a child visits: somebody of the trade it is to learn, else anybody at work, another one each day. */
    @Nullable
    private static ColonistEntity host(ServerLevel level, List<ColonistEntity> roster, Pupil row,
            ColonistEntity child) {
        List<ColonistEntity> hosts = roster.stream()
                .filter(n -> !n.isChildNeran() && n.professionId() != null && !teaches(n) && above(level, n))
                .sorted(Comparator.comparing(ColonistEntity::getUUID)).toList();
        List<ColonistEntity> wanted = hosts.stream().filter(n -> n.professionId().equals(row.wish)).toList();
        List<ColonistEntity> from = wanted.isEmpty() ? hosts : wanted;
        long day = Math.floorDiv(row.visitAt, 24_000L) + child.getUUID().hashCode();
        return from.isEmpty() ? null : from.get((int) Math.floorMod(day, (long) from.size()));
    }

    private static boolean above(ServerLevel level, ColonistEntity neran) {
        Colony colony = neran.colony();
        return colony != null && colony.contains(neran.blockPosition())
                && !za.co.neroland.nerocolonies.entity.ai.profession.MineWork.below(neran, colony);
    }

    // --- what the goal asks and tells -------------------------------------------

    /** Where a Neran is called to, or null. */
    @Nullable
    public static Call call(ColonistEntity neran) {
        Session session = neran.colonyId() == null ? null : SESSIONS.get(neran.colonyId());
        return session == null ? null : session.calls.get(neran.getUUID());
    }

    /** Somebody could not get there: the colony cycle counts it later, and nobody tries again for a while. */
    public static void giveUp(ServerLevel level, ColonistEntity neran) {
        Session session = session(neran.colonyId());
        session.calls.remove(neran.getUUID());
        session.gaveUp.put(neran.getUUID(), level.getGameTime() + 2_400L);
    }

    /** The teacher is at the board and speaks to the class. */
    public static void taught(ServerLevel level, Colony colony) {
        session(colony.colonyId()).taughtAt = level.getGameTime();
    }

    /** Whether the teacher is teaching just now. */
    public static boolean inClass(ServerLevel level, Colony colony) {
        long ago = level.getGameTime() - session(colony.colonyId()).taughtAt;
        return ago >= 0L && ago < TAUGHT_RECENTLY;
    }

    /** The classroom, while it has somebody to teach; null otherwise. */
    @Nullable
    public static SchoolSites.Room lessonRoom(Colony colony) {
        Session session = SESSIONS.get(colony.colonyId());
        return session != null && session.calls.values().stream().anyMatch(c -> c.errand() == Errand.LESSON)
                ? session.room : null;
    }

    @Nullable
    public static SchoolSites.Room room(Colony colony) {
        Session session = SESSIONS.get(colony.colonyId());
        return session == null ? null : session.room;
    }

    /** An errand is done: count it. */
    public static void done(ServerLevel level, ColonistEntity neran, Call call, @Nullable Identifier seen) {
        Colony colony = neran.colony();
        if (colony == null || !on(level.getServer(), colony.colonyId())) {
            return;
        }
        session(colony.colonyId()).calls.remove(neran.getUUID());
        switch (call.errand()) {
            case LESSON -> lesson(level, colony, neran);
            case VISIT -> visit(level, colony, neran, seen);
            case WATCH -> {
                // Being beside the mentor is what teaches (see gain).
            }
        }
        ColonySchool.get(level.getServer()).setDirty();
    }

    private static void lesson(ServerLevel level, Colony colony, ColonistEntity neran) {
        long now = level.getGameTime();
        Pupil row = ColonySchool.get(level.getServer()).account(colony.colonyId()).row(neran.getUUID(), now);
        if (!SchoolRules.due(clock(level), now, row.lessonAt)) {
            return;
        }
        row.lessonAt = now;
        row.lessons++;
        if (neran.isChildNeran()) {
            Identifier towards = row.wish != null ? row.wish : SchoolRules.talent(row.lean);
            if (towards != null) {
                row.leanTowards(towards, SchoolRules.LESSON_LEAN);
            }
        } else if (row.wish != null) {
            row.known.merge(row.wish, SchoolRules.studied(0), (known, first) -> SchoolRules.studied(known));
        }
    }

    private static void visit(ServerLevel level, Colony colony, ColonistEntity neran, @Nullable Identifier trade) {
        long now = level.getGameTime();
        Pupil row = ColonySchool.get(level.getServer()).account(colony.colonyId()).row(neran.getUUID(), now);
        row.visitAt = now;
        if (trade != null && neran.isChildNeran()) {
            row.leanTowards(trade, SchoolRules.VISIT_LEAN);
        }
    }

    // --- growing up, trades and experience --------------------------------------

    /** A child has grown up: what it leaned towards most becomes its talent, for good. */
    public static void grownUp(ServerLevel level, ColonistEntity neran) {
        ColonySchool store = ColonySchool.get(level.getServer());
        Pupil row = store.peek(neran.colonyId(), neran.getUUID());
        if (row == null) {
            return;
        }
        row.child = false;
        if (row.talent == null) {
            row.talent = SchoolRules.talent(row.lean);
        }
        row.lean.clear();
        store.setDirty();
    }

    /**
     * A Neran changes its trade: what it knew of the old one is kept for when it comes back to it.
     *
     * @return the experience it starts the new trade with
     */
    public static int tradeChanged(ColonistEntity neran, @Nullable Identifier from, int xp,
            @Nullable Identifier to) {
        if (!(neran.level() instanceof ServerLevel level) || neran.colonyId() == null
                || ColonyLife.isSandbox(level.getServer(), neran.colonyId())) {
            return 0;
        }
        ColonySchool store = ColonySchool.get(level.getServer());
        Pupil row = store.peek(neran.colonyId(), neran.getUUID());
        if (from != null && xp > 0) {
            if (row == null) {
                row = store.account(neran.colonyId()).row(neran.getUUID(), level.getGameTime());
            }
            row.known.merge(from, xp, Math::max);
            store.setDirty();
        }
        if (row == null || to == null) {
            return 0;
        }
        Integer known = row.known.remove(to);
        if (to.equals(row.wish)) {
            row.wish = null; // it has learned what it was to learn
            store.setDirty();
        }
        if (known == null) {
            return 0;
        }
        store.setDirty();
        return known;
    }

    /** A Neran died: its row goes with it. */
    public static void gone(MinecraftServer server, @Nullable UUID colony, UUID neran) {
        ColonySchool store = ColonySchool.get(server);
        ColonySchool.Account account = store.peek(colony);
        if (account != null && account.remove(neran)) {
            store.setDirty();
        }
    }

    /** Somebody came home from an expedition under a new entity id. */
    public static void cameHome(ServerLevel level, Colony colony, UUID before, ColonistEntity neran) {
        ColonySchool store = ColonySchool.get(level.getServer());
        ColonySchool.Account account = store.peek(colony.colonyId());
        if (account != null && account.peek(before) != null) {
            account.move(before, neran.getUUID(), level.getGameTime());
            store.setDirty();
        }
    }

    /**
     * What a piece of work teaches.
     *
     * @param stroke whether the Neran did it itself just now; the mentor has to be near for that one
     */
    public static int gain(ColonistEntity neran, int points, boolean stroke) {
        if (!(neran.level() instanceof ServerLevel level) || !on(level.getServer(), neran.colonyId())) {
            return points;
        }
        Pupil row = ColonySchool.get(level.getServer()).peek(neran.colonyId(), neran.getUUID());
        boolean talent = row != null && row.talent != null && row.talent.equals(neran.professionId());
        Session session = SESSIONS.get(neran.colonyId());
        UUID mentorId = session == null ? null : session.mentors.get(neran.getUUID());
        boolean mentor = mentorId != null;
        boolean master = false;
        if (mentor) {
            net.minecraft.world.entity.Entity found = level.getEntity(mentorId);
            mentor = found instanceof ColonistEntity
                    && (!stroke || found.distanceToSqr(neran) <= BESIDE_SQR);
            Pupil teacher = ColonySchool.get(level.getServer()).peek(neran.colonyId(), mentorId);
            master = teacher != null && teacher.master(neran.professionId());
        }
        return SchoolRules.points(points, SchoolRules.pace(talent, mentor, master), neran.getRandom().nextInt(100));
    }

    // --- apprentices and masters ------------------------------------------------

    private static boolean master(ColonySchool store, ColonistEntity neran) {
        Pupil row = store.peek(neran.colonyId(), neran.getUUID());
        return row != null && row.master(neran.professionId());
    }

    /** Who learns beside whom: each new worker with the best of its trade who still has room for one. */
    private static void pair(ServerLevel level, Colony colony, ColonySchool store, Session session,
            Map<UUID, Call> before, List<ColonistEntity> roster) {
        Map<Identifier, List<ColonistEntity>> trades = new HashMap<>();
        for (ColonistEntity neran : roster) {
            if (!neran.isChildNeran() && neran.professionId() != null) {
                trades.computeIfAbsent(neran.professionId(), id -> new ArrayList<>()).add(neran);
            }
        }
        long now = level.getGameTime();
        SchoolRules.Hour hour = SchoolRules.hour(clock(level));
        for (List<ColonistEntity> trade : trades.values()) {
            if (trade.size() < 2) {
                continue;
            }
            trade.sort(Comparator.comparing((ColonistEntity n) -> !master(store, n))
                    .thenComparing(Comparator.comparingInt(ColonistEntity::professionXp).reversed())
                    .thenComparing(ColonistEntity::getUUID));
            Map<UUID, Integer> taken = new HashMap<>();
            for (int i = trade.size() - 1; i > 0; i--) {
                ColonistEntity apprentice = trade.get(i);
                for (ColonistEntity mentor : trade.subList(0, i)) {
                    boolean master = master(store, mentor);
                    int room = master ? SchoolRules.MASTER_APPRENTICES : SchoolRules.APPRENTICES;
                    if (!SchoolRules.canTeach(mentor.professionLevel(), master, apprentice.professionLevel())
                            || taken.getOrDefault(mentor.getUUID(), 0) >= room) {
                        continue;
                    }
                    taken.merge(mentor.getUUID(), 1, Integer::sum);
                    session.mentors.put(apprentice.getUUID(), mentor.getUUID());
                    Call watch = new Call(Errand.WATCH, null, mentor.getUUID());
                    if (hour != SchoolRules.Hour.FREE && !session.calls.containsKey(apprentice.getUUID())
                            && session.gaveUp.getOrDefault(apprentice.getUUID(), 0L) <= now
                            && above(level, mentor) && above(level, apprentice)
                            && (watch.equals(before.get(apprentice.getUUID()))
                                    || level.getRandom().nextInt(WATCH_ONE_IN) == 0)) {
                        session.calls.put(apprentice.getUUID(), watch);
                    }
                    break;
                }
            }
        }
    }

    /** Who a Neran learns from just now, or null. */
    @Nullable
    static UUID mentor(UUID colony, UUID neran) {
        Session session = SESSIONS.get(colony);
        return session == null ? null : session.mentors.get(neran);
    }

    static boolean hasTeacher(UUID colony) {
        Session session = SESSIONS.get(colony);
        return session != null && session.teacher;
    }

    /** Somebody who is about to move in has a talent: kept under its id until {@link #cameHome} (since 2.0.0). */
    public static void gifted(MinecraftServer server, UUID colony, UUID newcomer, Identifier talent) {
        ColonySchool store = ColonySchool.get(server);
        store.account(colony).row(newcomer, server.overworld().getGameTime()).talent = talent;
        store.setDirty();
    }

    /** The experience that makes a master in a trade. */
    static int masterXp(ProfessionDefinition trade) {
        int top = trade.xpPerLevel() * trade.maxLevel() * (trade.maxLevel() - 1) / 2;
        return SchoolRules.masterXp(top, NeroColoniesConfig.MASTERY_PRACTICE.get());
    }

    private static boolean masters(ServerLevel level, Colony colony, ColonySchool store,
            List<ColonistEntity> roster, int school) {
        if (school < SchoolRules.MASTER_SCHOOL) {
            return false;
        }
        boolean changed = false;
        for (ColonistEntity neran : roster) {
            ProfessionDefinition trade = neran.isChildNeran() ? null : neran.profession();
            if (trade == null || neran.professionXp() < masterXp(trade) || master(store, neran)) {
                continue;
            }
            Pupil row = store.account(colony.colonyId()).row(neran.getUUID(), level.getGameTime());
            row.masteries.add(trade.id());
            keep(store, colony, neran, level.getGameTime());
            changed = true;
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, neran.getX(), neran.getY() + 1.6D, neran.getZ(), 16,
                    0.5D, 0.5D, 0.5D, 0.0D);
            level.playSound(null, neran.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.6F, 1.2F);
            ColonyGates.recordForOwner(level.getServer(), colony, ColonyGates.FIRST_MASTER);
        }
        return changed;
    }

    /**
     * The master whose name goes on what was made: the worker itself, or for what the colony cycle did, a master
     * who works in the trade now. Null when none did.
     */
    @Nullable
    public static String signer(ServerLevel level, Colony colony, @Nullable ColonistEntity worker,
            Identifier trade) {
        if (!on(level.getServer(), colony.colonyId())) {
            return null;
        }
        ColonySchool.Account account = ColonySchool.get(level.getServer()).peek(colony.colonyId());
        if (account == null) {
            return null;
        }
        if (worker != null) {
            Pupil row = account.peek(worker.getUUID());
            return trade.equals(worker.professionId()) && row != null && row.master(trade)
                    ? Pupil.generated(worker.nameToKeep()) : null;
        }
        return account.pupils().stream().filter(row -> trade.equals(row.trade) && row.master(trade))
                .min(Comparator.comparing(Pupil::neran)).map(row -> row.name).orElse(null);
    }

    /** What a colony wants somebody to learn or what they are gifted for: the trades to try first. */
    public static List<Identifier> preferred(ServerLevel level, Colony colony, ColonistEntity neran) {
        if (!on(level.getServer(), colony.colonyId())) {
            return List.of();
        }
        Pupil row = ColonySchool.get(level.getServer()).peek(colony.colonyId(), neran.getUUID());
        if (row == null) {
            return List.of();
        }
        List<Identifier> out = new ArrayList<>(2);
        if (row.wish != null) {
            out.add(row.wish);
        }
        if (row.talent != null && !row.talent.equals(row.wish)) {
            out.add(row.talent);
        }
        return out;
    }

    /** Whether somebody with a trade has had enough lessons in another one to change to it. */
    public static boolean readyFor(ServerLevel level, ColonistEntity neran, Identifier trade) {
        Pupil row = ColonySchool.get(level.getServer()).peek(neran.colonyId(), neran.getUUID());
        return row != null && trade.equals(row.wish) && row.known.getOrDefault(trade, 0) > 0;
    }

    /**
     * Who makes room for somebody who has learned a trade when all its places are taken: the least practised one
     * there, but never a master, nor anybody who has a talent for it. Null when nobody does.
     */
    @Nullable
    public static ColonistEntity changesPlaces(ServerLevel level, List<ColonistEntity> adults, Identifier trade) {
        ColonySchool store = ColonySchool.get(level.getServer());
        return adults.stream().filter(n -> trade.equals(n.professionId()) && !master(store, n)).filter(n -> {
            Pupil row = store.peek(n.colonyId(), n.getUUID());
            return row == null || !trade.equals(row.talent);
        }).min(Comparator.comparingInt(ColonistEntity::professionXp).thenComparing(ColonistEntity::getUUID))
                .orElse(null);
    }

    /** A trade as the datapacks have it, or null for one that is gone. */
    @Nullable
    static ProfessionDefinition trade(ServerLevel level, @Nullable Identifier id) {
        return id == null ? null : ColonyDefinitions.professionsForServer(level.getServer()).get(id);
    }

}
