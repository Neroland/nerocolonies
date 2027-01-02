package za.co.neroland.nerocolonies.colony.visitors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.Morale;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.Professions;
import za.co.neroland.nerocolonies.colony.WorkNotices;
import za.co.neroland.nerocolonies.colony.school.SchoolCycle;
import za.co.neroland.nerocolonies.colony.streets.Trams;
import za.co.neroland.nerocolonies.colony.trade.ColonyTrade;
import za.co.neroland.nerocolonies.colony.trade.Expedition;
import za.co.neroland.nerocolonies.colony.trade.Expeditions;
import za.co.neroland.nerocolonies.colony.trade.TradeCycle;
import za.co.neroland.nerocolonies.colony.walls.Alarm;
import za.co.neroland.nerocolonies.colony.walls.Shelter;
import za.co.neroland.nerocolonies.colony.walls.Walls;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.AttractionDefinition;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ProfessionDefinition;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.VisitorEntity;
import za.co.neroland.nerocolonies.entity.ai.DayCycle;
import za.co.neroland.nerocolonies.entity.ai.nav.TargetResolver;
import za.co.neroland.nerocolonies.progression.ColonyGates;
import za.co.neroland.nerocolonies.registry.NeroColoniesEntityTypes;

/**
 * The visitors of a colony (since 2.0.0). Once a colony cycle {@link #tick} lets them come, counts the visits nobody
 * saw and sends them home; in between {@link #call} tells the ones in the world where to be and {@link #done} counts
 * what they did. A visit counts in exactly one of the two, because only {@link Guest#visited} moves the next one on.
 */
public final class VisitorCycle {

    /** A visitor on the way out is gone after this many ticks, wherever it got to. */
    public static final int LONGEST_WAY_HOME = 1_800;

    /** What a visitor in the world is asked to do. */
    public enum Want {
        ARRIVE, STROLL, VISIT, SLEEP, COVER, LEAVE
    }

    /**
     * Where a visitor should be and why.
     *
     * @param building the blueprint it visits, or null for a walk round
     * @param at       what it looks at there
     */
    public record Call(Want want, BlockPos where, @Nullable Identifier building, AttractionDefinition.Does does,
            BlockPos at) {

        static Call to(Want want, BlockPos where) {
            return new Call(want, where, null, AttractionDefinition.Does.SEE, where);
        }
    }

    /** One place worth a visit: a finished building with an attraction file. */
    private record Sight(ColonyBuildings.Placed placed, AttractionDefinition attraction) {
        Identifier building() {
            return this.placed.blueprint().id();
        }

        int level() {
            return Math.max(1, this.placed.blueprint().level());
        }
    }

    /** What one colony remembers until the server stops. */
    private static final class Session {
        final Map<UUID, Call> errands = new HashMap<>();
        final Map<UUID, Integer> missed = new HashMap<>();
        /** Guests whose body has reached the Inn. */
        final Set<UUID> here = new HashSet<>();
        final Set<UUID> frightened = new HashSet<>();
        boolean hadEnough;
        boolean night;
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private VisitorCycle() {
    }

    public static void clear() {
        SESSIONS.clear();
        Inn.clear();
    }

    /** Drops everything about a colony that is no more. Bodies notice at their next step. */
    public static void forget(MinecraftServer server, UUID colony) {
        SESSIONS.remove(colony);
        Inn.forget(colony);
        ColonyVisitors.get(server).remove(colony);
    }

    private static Session session(UUID colony) {
        return SESSIONS.computeIfAbsent(colony, id -> new Session());
    }

    // --- the colony cycle -------------------------------------------------------------

    public static void tick(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        UUID id = colony.colonyId();
        if (ColonyLife.isSandbox(server, id)) {
            return;
        }
        ColonyVisitors store = ColonyVisitors.get(server);
        int inn = NeroColoniesConfig.VISITORS.get() ? Inn.level(level, colony) : 0;
        ColonyVisitors.Account account = store.peek(id);
        if (account == null) {
            if (inn == 0) {
                return;
            }
            account = store.account(id);
        }
        long now = ColonyTrade.now(server);
        if (inn == 0) {
            if (!account.guests.isEmpty()) {
                for (Guest guest : List.copyOf(account.guests)) {
                    sendHome(level, colony, account, guest);
                }
                store.setDirty();
            }
            account.nextArrival = 0L;
            if (VisitorTakings.settle(level, colony, account)) {
                store.setDirty();
            }
            return;
        }
        Session session = session(id);
        boolean alarm = alarm(level, colony, account, session, now);
        for (Guest guest : List.copyOf(account.guests)) {
            catchUp(level, colony, account, guest, inn, now);
            if (!alarm && now >= guest.leaves) {
                endOfStay(level, colony, account, guest, inn, now);
            }
        }
        if (!alarm) {
            arrivals(level, colony, account, inn, now);
        }
        VisitorTakings.settle(level, colony, account);
        for (Guest guest : account.guests) {
            if (body(level, guest.id) == null) {
                appear(level, colony, guest, false);
            }
        }
        store.setDirty();
    }

    /** Whether the bell rings. It frightens each guest once, and one that rings for long sends them all home. */
    private static boolean alarm(ServerLevel level, Colony colony, ColonyVisitors.Account account, Session session,
            long now) {
        if (Alarm.ringing(colony.colonyId())) {
            for (Guest guest : account.guests) {
                if (session.frightened.add(guest.id)) {
                    guest.joy = VisitorRules.frightened(guest.joy);
                }
            }
            session.hadEnough |= Alarm.rungFor(level, colony.colonyId()) > VisitorRules.BELL_TOO_LONG;
            return true;
        }
        session.frightened.clear();
        if (session.hadEnough) {
            session.hadEnough = false;
            for (Guest guest : account.guests) {
                guest.asked = true;
                guest.asks = null;
                guest.leaves = Math.min(guest.leaves, now);
            }
        }
        return false;
    }

    /** Counts the visits no body made in time. */
    private static void catchUp(ServerLevel level, Colony colony, ColonyVisitors.Account account, Guest guest, int inn,
            long now) {
        boolean seen = body(level, guest.id) != null;
        if (seen && session(colony.colonyId()).night) {
            return; // asleep: the day's visits wait for the morning
        }
        long grace = seen ? VisitorRules.GRACE_WALKING : VisitorRules.GRACE_AWAY;
        for (int i = 0; i < 64 && VisitorRules.owed(guest.next, now, guest.leaves, grace) > 0; i++) {
            if (!VisitorRules.mayVisit(guest.day, guest.visits, guest.next)) {
                guest.next = (guest.next / VisitorRules.DAY + 1L) * VisitorRules.DAY + 1_000L;
                continue;
            }
            count(level, colony, account, guest, pick(level, colony, guest), inn, guest.next, now);
        }
    }

    private static void arrivals(ServerLevel level, Colony colony, ColonyVisitors.Account account, int inn, long now) {
        long gap = VisitorRules.arrivalGap(NeroColoniesConfig.VISITOR_INTERVAL.get(), account.fame);
        if (account.nextArrival <= 0L) {
            account.nextArrival = now + gap / 4L;
        }
        if (now < account.nextArrival) {
            return;
        }
        if (account.guests.size() >= VisitorRules.room(inn) || Morale.workStopped(colony)) {
            account.nextArrival = now + gap / 4L;
            return;
        }
        account.nextArrival = now + gap;
        RandomSource random = level.getRandom();
        VisitorKind kind = VisitorRules.kind(account.fame, random::nextInt);
        Guest guest = new Guest(UUID.randomUUID(), random.nextInt(64), kind, way(level, colony, kind, random), now,
                VisitorRules.stay(random.nextInt(2)), VisitorRules.firstJoy((int) colony.morale()));
        account.guests.add(guest);
        account.came++;
        ColonyGates.recordForOwner(level.getServer(), colony, ColonyGates.FIRST_GUEST);
        appear(level, colony, guest, true);
    }

    private static VisitorWay way(ServerLevel level, Colony colony, VisitorKind kind, RandomSource random) {
        List<VisitorWay> ways = new ArrayList<>(List.of(VisitorWay.FOOT, VisitorWay.CART));
        if (kind == VisitorKind.MERCHANT) {
            ways.add(VisitorWay.CART);
            ways.remove(VisitorWay.FOOT);
        }
        if (!Trams.platforms(colony.colonyId()).isEmpty()) {
            ways.add(VisitorWay.TRAM);
        }
        if (TradeCycle.carrierCalls(level, colony)) {
            ways.add(VisitorWay.CARRIER);
        }
        return ways.get(random.nextInt(ways.size()));
    }

    private static void endOfStay(ServerLevel level, Colony colony, ColonyVisitors.Account account, Guest guest,
            int inn, long now) {
        if (!guest.asked && NeroColoniesConfig.VISITORS_MOVE_IN.get() && account.policy != InnPolicy.CLOSED
                && VisitorRules.asks(guest.kind, guest.joy, level.getRandom().nextInt(100))) {
            guest.asked = true;
            guest.asks = trade(level, colony);
            if (guest.asks != null) {
                guest.leaves = now + VisitorRules.WAITS;
                if (account.policy == InnPolicy.OPEN && moveIn(level, colony, account, guest, inn, now)) {
                    return;
                }
                ProfessionDefinition trade = ColonyDefinitions.professionsForServer(level.getServer())
                        .get(guest.asks);
                WorkNotices.tellMembers(level, colony, Component.translatable("message.nerocolonies.inn.asks",
                        Component.translatable(guest.name),
                        trade == null ? Component.literal(guest.asks.getPath())
                                : Component.translatable(trade.nameKey())));
                return;
            }
        }
        account.earn(Math.min(nights(guest, now) * VisitorRules.nightly(inn), left(account, now)), now);
        account.fame = VisitorRules.fameAfter(account.fame, guest.joy);
        sendHome(level, colony, account, guest);
    }

    private static int nights(Guest guest, long now) {
        return (int) Math.clamp((now - guest.came) / VisitorRules.DAY, 1L, 8L);
    }

    private static int left(ColonyVisitors.Account account, long now) {
        return account.left(now, NeroColoniesConfig.VISITOR_DAILY_COINS.get());
    }

    private static void sendHome(ServerLevel level, Colony colony, ColonyVisitors.Account account, Guest guest) {
        account.guests.remove(guest);
        Session session = session(colony.colonyId());
        session.errands.remove(guest.id);
        session.missed.remove(guest.id);
        session.here.remove(guest.id);
        VisitorEntity body = body(level, guest.id);
        if (body != null) {
            BlockPos exit = gateway(level, colony, guest.way);
            body.goHome(exit == null ? body.blockPosition() : exit, hasCart(guest));
        }
    }

    private static boolean hasCart(Guest guest) {
        return guest.way == VisitorWay.CART || guest.way == VisitorWay.FOOT && guest.kind == VisitorKind.MERCHANT;
    }

    // --- one visit ----------------------------------------------------------------------

    @Nullable
    private static Sight pick(ServerLevel level, Colony colony, Guest guest) {
        List<Sight> sights = new ArrayList<>();
        List<Integer> pulls = new ArrayList<>();
        int total = 0;
        for (ColonyBuildings.Placed placed : ColonyBuildings.placed(level, colony)) {
            AttractionDefinition attraction = ColonyDefinitions.attraction(placed.blueprint().id());
            if (attraction == null) {
                continue;
            }
            int pull = VisitorRules.pull(attraction.joy(), attraction.likes().contains(guest.kind),
                    guest.saw(placed.blueprint().id()));
            sights.add(new Sight(placed, attraction));
            pulls.add(pull);
            total += pull;
        }
        if (sights.isEmpty()) {
            return null;
        }
        int roll = level.getRandom().nextInt(total);
        for (int i = 0; i < sights.size(); i++) {
            if ((roll -= pulls.get(i)) < 0) {
                return sights.get(i);
            }
        }
        return sights.get(0);
    }

    private static int count(ServerLevel level, Colony colony, ColonyVisitors.Account account, Guest guest,
            @Nullable Sight sight, int inn, long when, long now) {
        boolean host = host(level, colony);
        int joy;
        Identifier building = null;
        if (sight == null) {
            joy = VisitorRules.STROLL_JOY;
        } else {
            building = sight.building();
            boolean liked = sight.attraction.likes().contains(guest.kind);
            joy = VisitorRules.joy(sight.attraction.joy(), sight.level(), liked, guest.saw(building), host);
            int coins = VisitorRules.coins(sight.attraction.coins(), sight.level(), guest.kind.purse(),
                    left(account, now));
            account.earn(coins, now);
        }
        guest.visited(building, joy, when);
        if (guest.kind == VisitorKind.SCHOLAR) {
            lesson(level, colony);
        }
        return joy;
    }

    /** Whether the colony has an Innkeeper. It makes every visit a little nicer, at the desk or not. */
    static boolean host(ServerLevel level, Colony colony) {
        return Population.colonistsOf(level, colony).stream()
                .anyMatch(neran -> INNKEEPER.equals(neran.professionId()));
    }

    /** A scholar talks shop with somebody. */
    private static void lesson(ServerLevel level, Colony colony) {
        List<ColonistEntity> nerans = Population.colonistsOf(level, colony).stream()
                .filter(neran -> neran.professionId() != null && !neran.isChildNeran()).toList();
        if (!nerans.isEmpty()) {
            ColonistEntity neran = nerans.get(level.getRandom().nextInt(nerans.size()));
            neran.addProfessionXp(SchoolCycle.gain(neran, 2, false));
        }
    }

    public static final Identifier INNKEEPER = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "innkeeper");

    // --- what the ones in the world ask ----------------------------------------------------

    /** What a visitor in the world should do now; null when it has no business here any more. */
    @Nullable
    public static Call call(ServerLevel level, VisitorEntity visitor) {
        if (visitor.exit() != null) {
            return Call.to(Want.LEAVE, visitor.exit());
        }
        Colony colony = visitor.colonyId() == null ? null : ColonyState.get(level.getServer()).colony(visitor.colonyId());
        ColonyVisitors.Account account = colony == null ? null : ColonyVisitors.get(level.getServer()).peek(colony.colonyId());
        Guest guest = account == null ? null : account.guest(visitor.getUUID());
        if (guest == null) {
            return null;
        }
        Session session = session(colony.colonyId());
        Inn.Place inn = Inn.place(level, colony);
        BlockPos home = inn == null ? colony.beaconPos() : inn.door();
        int index = account.guests.indexOf(guest);
        if (Alarm.ringing(colony.colonyId())) {
            session.errands.remove(guest.id);
            return Call.to(Want.COVER, cover(level, colony, index + session.missed.getOrDefault(guest.id, 0), home));
        }
        session.night = DayCycle.isNight(level, session.night);
        if (!session.here.contains(guest.id)) {
            return Call.to(Want.ARRIVE, inn != null && inn.front() != null ? inn.front() : home);
        }
        if (session.night) {
            session.errands.remove(guest.id);
            return inn == null || inn.beds().isEmpty() ? Call.to(Want.STROLL, home)
                    : Call.to(Want.SLEEP, inn.beds().get(index % inn.beds().size()));
        }
        Call errand = session.errands.get(guest.id);
        if (errand != null) {
            return errand;
        }
        long now = ColonyTrade.now(level.getServer());
        if (guest.next <= now && VisitorRules.mayVisit(guest.day, guest.visits, now)) {
            errand = errand(level, colony, pick(level, colony, guest), home);
            session.errands.put(guest.id, errand);
            return errand;
        }
        return Call.to(Want.STROLL, home);
    }

    private static Call errand(ServerLevel level, Colony colony, @Nullable Sight sight, BlockPos home) {
        RandomSource random = level.getRandom();
        if (sight == null || sight.placed.access() == null) {
            List<BlockPos> doors = new ArrayList<>();
            for (ColonyBuildings.Placed placed : ColonyBuildings.placed(level, colony)) {
                if (placed.access() != null) {
                    doors.add(placed.access());
                }
            }
            BlockPos to = doors.isEmpty() ? home : doors.get(random.nextInt(doors.size()));
            return new Call(Want.VISIT, to, null, AttractionDefinition.Does.SEE, to);
        }
        ColonyBuildings.Placed placed = sight.placed;
        List<Long> cells = level.isLoaded(placed.access()) ? Shelter.inside(level, placed) : List.of();
        BlockPos where = cells.isEmpty() ? placed.access() : BlockPos.of(cells.get(random.nextInt(cells.size())));
        BlockPos middle = placed.structure().origin().offset(
                placed.blueprint().width(placed.structure().rotation()) / 2, 1,
                placed.blueprint().depth(placed.structure().rotation()) / 2);
        return new Call(Want.VISIT, where, sight.building(), sight.attraction.does(), middle);
    }

    private static BlockPos cover(ServerLevel level, Colony colony, int index, BlockPos home) {
        for (ColonyBuildings.Placed placed : ColonyBuildings.withRole(level, colony, ColonyBuildings.ROLE_INN)) {
            List<Long> cells = Shelter.inside(level, placed);
            if (!cells.isEmpty()) {
                return BlockPos.of(cells.get(Math.floorMod(index * 3, cells.size())));
            }
        }
        return home;
    }

    /** A visitor got to the Inn. */
    public static void arrived(ServerLevel level, VisitorEntity visitor) {
        if (visitor.colonyId() != null) {
            session(visitor.colonyId()).here.add(visitor.getUUID());
            session(visitor.colonyId()).missed.remove(visitor.getUUID());
        }
        visitor.leaveCart();
        visitor.doing("");
    }

    /**
     * A visitor has looked round where it was sent. Returns whether it liked it; an errand that is no longer on the
     * list, or that the colony cycle has counted meanwhile, counts for nothing.
     */
    public static boolean done(ServerLevel level, VisitorEntity visitor, Call call) {
        Colony colony = ColonyState.get(level.getServer()).colony(visitor.colonyId());
        ColonyVisitors store = ColonyVisitors.get(level.getServer());
        ColonyVisitors.Account account = colony == null ? null : store.peek(colony.colonyId());
        Guest guest = account == null ? null : account.guest(visitor.getUUID());
        if (guest == null || !session(colony.colonyId()).errands.remove(guest.id, call)) {
            return false;
        }
        long now = ColonyTrade.now(level.getServer());
        if (guest.next > now || !VisitorRules.mayVisit(guest.day, guest.visits, now)) {
            return false;
        }
        Sight sight = null;
        for (ColonyBuildings.Placed placed : ColonyBuildings.placed(level, colony)) {
            AttractionDefinition attraction = call.building() != null && call.building().equals(placed.blueprint().id())
                    ? ColonyDefinitions.attraction(call.building()) : null;
            if (attraction != null) {
                sight = new Sight(placed, attraction);
                break;
            }
        }
        session(colony.colonyId()).missed.remove(guest.id);
        int joy = count(level, colony, account, guest, sight, Inn.level(level, colony), now, now);
        store.setDirty();
        return joy >= 6;
    }

    /** A visitor could not get where it was sent. */
    public static void failed(ServerLevel level, VisitorEntity visitor, Call call) {
        if (call.want() == Want.LEAVE) {
            visitor.discard();
            return;
        }
        Colony colony = ColonyState.get(level.getServer()).colony(visitor.colonyId());
        if (colony == null) {
            return;
        }
        Walls.routeNeeded(level, colony, visitor.blockPosition(), call.where());
        Session session = session(colony.colonyId());
        session.errands.remove(visitor.getUUID());
        int missed = session.missed.merge(visitor.getUUID(), 1, Integer::sum);
        Inn.Place inn = Inn.place(level, colony);
        if (missed >= 2 && inn != null && call.want() != Want.VISIT) {
            lift(level, visitor);
            session.missed.remove(visitor.getUUID());
            session.here.add(visitor.getUUID());
            visitor.leaveCart();
        }
    }

    /** Somebody gives it a lift to the Inn's door: a visitor is never left standing where it cannot get away. */
    public static void lift(ServerLevel level, VisitorEntity visitor) {
        Colony colony = visitor.colonyId() == null ? null : ColonyState.get(level.getServer()).colony(visitor.colonyId());
        Inn.Place inn = colony == null ? null : Inn.place(level, colony);
        if (inn == null) {
            return;
        }
        visitor.getNavigation().stop();
        BlockPos door = TargetResolver.standable(level, inn.door()) ? inn.door() : beside(level, inn.door());
        if (door != null) {
            visitor.setPos(door.getX() + 0.5D, door.getY(), door.getZ() + 0.5D);
        }
    }

    /** What a visitor answers when somebody talks to it. */
    public static Component says(ServerLevel level, VisitorEntity visitor) {
        ColonyVisitors.Account account = visitor.colonyId() == null ? null
                : ColonyVisitors.get(level.getServer()).peek(visitor.colonyId());
        Guest guest = account == null ? null : account.guest(visitor.getUUID());
        String mood = visitor.exit() != null || guest == null ? "bye" : guest.asks != null ? "asks"
                : Alarm.ringing(visitor.colonyId()) ? "afraid"
                : guest.joy >= VisitorRules.STAY_JOY ? "happy" : guest.joy >= 40 ? "fine" : "bored";
        return Component.translatable("message.nerocolonies.visitor." + mood, visitor.getDisplayName(),
                Component.translatable(visitor.kind().key()));
    }

    // --- bodies ------------------------------------------------------------------------------

    @Nullable
    static VisitorEntity body(ServerLevel level, UUID guest) {
        return level.getEntity(guest) instanceof VisitorEntity visitor && !visitor.isRemoved() ? visitor : null;
    }

    /** Puts a guest into the world where that part of it is loaded: on the way in, or at the Inn. */
    private static void appear(ServerLevel level, Colony colony, Guest guest, boolean fresh) {
        Inn.Place inn = Inn.place(level, colony);
        if (inn == null || !level.isPositionEntityTicking(inn.door())) {
            return;
        }
        Session session = session(colony.colonyId());
        BlockPos at = fresh ? gateway(level, colony, guest.way) : null;
        boolean walksIn = at != null;
        if (at == null) {
            at = TargetResolver.standable(level, inn.door()) ? inn.door() : beside(level, inn.door());
        }
        if (at == null) {
            return;
        }
        VisitorEntity body = VersionCompat.create(NeroColoniesEntityTypes.VISITOR.get(), level, EntitySpawnReason.EVENT);
        if (body == null) {
            return;
        }
        body.become(guest.id, colony.colonyId(), guest.name, guest.kind, walksIn && hasCart(guest));
        body.setPos(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D);
        session.missed.remove(guest.id);
        if (walksIn) {
            session.here.remove(guest.id);
        } else {
            session.here.add(guest.id);
        }
        level.addFreshEntity(body);
    }

    /** Where visitors of a way come into the world and leave it, or null when that place is not loaded. */
    @Nullable
    private static BlockPos gateway(ServerLevel level, Colony colony, VisitorWay way) {
        RandomSource random = level.getRandom();
        if (way == VisitorWay.TRAM) {
            List<BlockPos> stops = Trams.platforms(colony.colonyId());
            BlockPos stop = stops.isEmpty() ? null : stops.get(random.nextInt(stops.size()));
            if (stop != null && level.isPositionEntityTicking(stop)) {
                return TargetResolver.standable(level, stop) ? stop : beside(level, stop);
            }
        } else if (way == VisitorWay.CARRIER) {
            ColonyTrade.Account trade = ColonyTrade.get(level.getServer()).peek(colony.colonyId());
            ColonyTrade.Dock dock = trade == null ? null : trade.dock();
            if (dock != null && dock.dimension() == level.dimension() && level.isPositionEntityTicking(dock.pos())) {
                BlockPos front = dock.pos().relative(dock.facing(), 2);
                return TargetResolver.standable(level, front) ? front : beside(level, dock.pos().relative(dock.facing()));
            }
        }
        Inn.Place inn = Inn.place(level, colony);
        if (inn == null) {
            return null;
        }
        int reach = Math.clamp(colony.claimRadius(), 16, 40);
        for (int tries = 0; tries < 24; tries++) {
            double turn = random.nextDouble() * Math.PI * 2.0D;
            int far = reach - random.nextInt(Math.max(1, reach / 3));
            int x = inn.door().getX() + (int) Math.round(Math.cos(turn) * far);
            int z = inn.door().getZ() + (int) Math.round(Math.sin(turn) * far);
            BlockPos column = new BlockPos(x, inn.door().getY(), z);
            if (!level.isPositionEntityTicking(column)) {
                continue;
            }
            BlockPos ground = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (Math.abs(ground.getY() - inn.door().getY()) <= 8 && TargetResolver.standable(level, ground)
                    && level.getFluidState(ground.below()).isEmpty()) {
                return ground;
            }
        }
        return null;
    }

    /** Somewhere to stand next to a block. */
    @Nullable
    public static BlockPos beside(Level level, BlockPos pos) {
        for (int up : new int[] {0, -1, 1}) {
            for (Direction way : Direction.Plane.HORIZONTAL) {
                BlockPos at = pos.relative(way).above(up);
                if (TargetResolver.standable(level, at)) {
                    return at;
                }
            }
        }
        return null;
    }

    // --- moving in -----------------------------------------------------------------------------

    @Nullable
    private static Identifier trade(ServerLevel level, Colony colony) {
        List<Identifier> all = ColonyDefinitions.professionsForServer(level.getServer()).keySet().stream()
                .toList();
        Map<Identifier, Integer> workers = new HashMap<>();
        for (ColonistEntity neran : Population.colonistsOf(level, colony)) {
            if (neran.professionId() != null) {
                workers.merge(neran.professionId(), 1, Integer::sum);
            }
        }
        List<Identifier> open = new ArrayList<>();
        Professions.places(level, colony).forEach((trade, places) -> {
            if (places > 0) {
                open.add(trade);
            }
        });
        return VisitorRules.trade(all, workers, open, level.getRandom()::nextInt);
    }

    /** Whether there is a bed for one more. */
    static boolean bedFree(ServerLevel level, Colony colony) {
        return Population.growthStatus(level, colony) == Population.GrowthStatus.GROWING
                && Population.colonistsOf(level, colony).size() + Expeditions.away(level.getServer(), colony.colonyId())
                        < colony.housingCapacity();
    }

    /** Makes a guest who asked one of the colony's own, with its trade, its skill and a talent for it. */
    static boolean moveIn(ServerLevel level, Colony colony, ColonyVisitors.Account account, Guest guest, int inn,
            long now) {
        if (guest.asks == null || !bedFree(level, colony)) {
            return false;
        }
        MinecraftServer server = level.getServer();
        ProfessionDefinition trade = ColonyDefinitions.professionsForServer(server).get(guest.asks);
        if (trade == null) {
            return false;
        }
        VisitorEntity body = body(level, guest.id);
        BlockPos near = body == null ? null : body.blockPosition();
        if (near == null) {
            Inn.Place place = Inn.place(level, colony);
            near = place == null ? null : place.door();
        }
        int xp = VisitorRules.xpFor(VisitorRules.skill(guest.kind, trade.maxLevel()), trade.xpPerLevel());
        SchoolCycle.gifted(server, colony.colonyId(), guest.id, guest.asks);
        if (!Population.comeHome(level, colony, new Expedition.Traveller(Optional.of(guest.asks), xp, false,
                level.getGameTime(), guest.name, Optional.of(guest.id)), near)) {
            SchoolCycle.gone(server, colony.colonyId(), guest.id);
            return false;
        }
        account.earn(Math.min(nights(guest, now) * VisitorRules.nightly(inn), left(account, now)), now);
        account.fame = VisitorRules.fameAfter(account.fame, guest.joy);
        account.stayed++;
        account.guests.remove(guest);
        Session session = session(colony.colonyId());
        session.errands.remove(guest.id);
        session.here.remove(guest.id);
        if (body != null) {
            body.discard();
        }
        WorkNotices.tellMembers(level, colony, Component.translatable("message.nerocolonies.inn.moved_in",
                Component.translatable(guest.name), Component.translatable(trade.nameKey())));
        return true;
    }

    /** Somebody said no. The guest goes home at once, a little less happy. */
    static void turnAway(ServerLevel level, Colony colony, ColonyVisitors.Account account, Guest guest, int inn,
            long now) {
        guest.asks = null;
        guest.asked = true;
        guest.joy = Math.max(0, guest.joy - 10);
        endOfStay(level, colony, account, guest, inn, now);
    }

}
