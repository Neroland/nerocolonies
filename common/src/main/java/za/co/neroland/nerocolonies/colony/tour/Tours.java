package za.co.neroland.nerocolonies.colony.tour;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.Population;
import za.co.neroland.nerocolonies.colony.walls.Alarm;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.TourMarkerEntity;
import za.co.neroland.nerocolonies.entity.ai.DayCycle;
import za.co.neroland.nerocolonies.entity.ai.LearnGoal;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkLedger;
import za.co.neroland.nerocolonies.network.TourViewPayload;
import za.co.neroland.nerocolonies.platform.Services;
import za.co.neroland.nerocolonies.progression.ColonyGates;

/**
 * The tours that are going on (since 2.0.0): one guest and at most one guide each. Everything here is memory only: it
 * goes when the tour ends, when the guest leaves and when the server stops, and nothing of it is saved or logged.
 */
public final class Tours {

    /** How a tour ended; what the guest is told. */
    public enum End {
        DONE, STOPPED, LOST, ALARM, IDLE, CLOSED;

        public String key() {
            return "message.nerocolonies.tour.end_" + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** What a guide has to do right now. */
    public record Job(BlockPos stand, BlockPos look, double top, @Nullable Entity guest, boolean waiting, boolean here) {
    }

    private static final class Tour {

        final UUID guest;
        final UUID colony;
        final List<TourPlaces.Place> places;
        final List<Integer> alike;
        final TourRules.Choice choice;
        final boolean sandbox;
        int index;
        @Nullable
        UUID guide;
        boolean guided;
        @Nullable
        TourMarkerEntity pin;
        boolean here;
        boolean waiting;
        double leg;
        int pressed = Integer.MIN_VALUE / 2;
        int far;
        int idle;
        int walked;
        @Nullable
        Job job;
        @Nullable
        TourViewPayload sent;

        Tour(UUID guest, Colony colony, boolean sandbox, List<TourPlaces.Place> places, List<Integer> alike,
                TourRules.Choice choice) {
            this.guest = guest;
            this.colony = colony.colonyId();
            this.sandbox = sandbox;
            this.places = places;
            this.alike = alike;
            this.choice = choice;
        }

        TourPlaces.Place place() {
            return this.places.get(this.index);
        }
    }

    /** How often a tour is looked at, and how often the guest is sent what has changed, in ticks. */
    private static final int STEP = 5;
    private static final int SEND = 20;

    /** How long a guide may need for one stop before the tour goes on without, in ticks. */
    private static final int GUIDE_PATIENCE = 2_400;

    private static final Map<UUID, Tour> TOURS = new HashMap<>();
    /** Guide to guest. Asked by every Neran in every tick. */
    private static final Map<UUID, UUID> GUIDES = new ConcurrentHashMap<>();

    private Tours() {
    }

    // --- starting, going on, ending ---------------------------------------------------

    /** Starts a tour. The caller has checked that this player may have one. Returns how many stops it has; 0 = none. */
    static int start(ServerPlayer player, ServerLevel level, Colony colony, TourRules.Choice choice) {
        stop(player, End.STOPPED);
        boolean member = ColonyPermissions.effectiveRole(player, colony).member();
        List<TourPlaces.Place> all = TourPlaces.all(level, colony, member);
        BlockPos beacon = colony.beaconPos();
        List<TourRules.Stop> stops = TourRules.stops(all.stream().map(TourPlaces.Place::site).toList(), choice,
                beacon.getX(), beacon.getZ(), TourRules.MAX_STOPS - 1);
        if (stops.isEmpty()) {
            return 0;
        }
        List<TourPlaces.Place> places = new ArrayList<>();
        List<Integer> alike = new ArrayList<>();
        if (choice.kind() == TourRules.Kind.FULL) {
            places.add(TourPlaces.beacon(level, colony));
            alike.add(1);
        }
        for (TourRules.Stop stop : stops) {
            places.add(all.get(stop.site()));
            alike.add(stop.alike());
        }
        Tour tour = new Tour(player.getUUID(), colony, ColonyLife.isSandbox(level.getServer(), colony.colonyId()),
                List.copyOf(places), List.copyOf(alike), choice);
        ColonistEntity guide = findGuide(level, colony, player.blockPosition());
        if (guide != null) {
            tour.guide = guide.getUUID();
            tour.guided = true;
            GUIDES.put(guide.getUUID(), tour.guest);
        }
        TOURS.put(tour.guest, tour);
        arrive(tour, player);
        step(level.getServer(), tour);
        return places.size();
    }

    /** A guest goes on at most this often, in ticks. */
    private static final int NEXT_EVERY = 5;

    private static void arrive(Tour tour, ServerPlayer player) {
        tour.here = false;
        tour.waiting = false;
        tour.far = 0;
        tour.idle = 0;
        tour.walked = 0;
        tour.leg = flat(player.position(), tour.place().look());
        dropPin(tour);
    }

    /** On to the next stop, or the end. Returns false when this player has no tour. */
    static boolean next(ServerPlayer player) {
        Tour tour = TOURS.get(player.getUUID());
        if (tour == null) {
            return false;
        }
        int now = VersionCompat.level(player).getServer().getTickCount();
        if (now - tour.pressed >= 0 && now - tour.pressed < NEXT_EVERY) {
            return true;
        }
        tour.pressed = now;
        if (tour.index + 1 >= tour.places.size()) {
            if (tour.choice.kind() == TourRules.Kind.FULL && !tour.sandbox) {
                ColonyGates.record(VersionCompat.level(player).getServer(), player.getUUID(), ColonyGates.FIRST_TOUR);
            }
            stop(player, End.DONE);
            return true;
        }
        tour.index++;
        arrive(tour, player);
        step(VersionCompat.level(player).getServer(), tour);
        return true;
    }

    /** Ends a player's tour and tells them why. Returns false when there was none. */
    static boolean stop(ServerPlayer player, End end) {
        Tour tour = TOURS.remove(player.getUUID());
        if (tour == null) {
            return false;
        }
        release(tour, player);
        Services.NETWORK.sendToPlayer(player, TourViewPayload.ended(end.key()));
        return true;
    }

    private static void release(Tour tour, @Nullable ServerPlayer player) {
        dropPin(tour);
        if (tour.guide != null) {
            GUIDES.remove(tour.guide);
            if (player != null && VersionCompat.level(player).getEntity(tour.guide) instanceof ColonistEntity guide) {
                guide.getLookControl().setLookAt(player, 30.0F, 30.0F);
            }
            tour.guide = null;
        }
    }

    private static void dropPin(Tour tour) {
        if (tour.pin != null) {
            tour.pin.discard();
            tour.pin = null;
        }
    }

    /** The guest has left, or wants their data gone. */
    public static void forget(UUID player) {
        Tour tour = TOURS.remove(player);
        if (tour != null) {
            release(tour, null);
        }
    }

    public static void clear() {
        TOURS.clear();
        GUIDES.clear();
    }

    /** Whether a player is on a tour. */
    public static boolean touring(UUID player) {
        return TOURS.containsKey(player);
    }

    // --- guides -----------------------------------------------------------------------

    /** Whether a Neran is showing somebody around. */
    public static boolean guiding(ColonistEntity neran) {
        return !GUIDES.isEmpty() && !neran.level().isClientSide() && GUIDES.containsKey(neran.getUUID());
    }

    /** What a guide does now, or null. */
    @Nullable
    public static Job job(ColonistEntity neran) {
        UUID guest = GUIDES.get(neran.getUUID());
        Tour tour = guest == null ? null : TOURS.get(guest);
        return tour == null ? null : tour.job;
    }

    /** A player used a Neran. Their own guide goes on to the next stop, or ends the tour when they sneak. */
    public static boolean used(ServerPlayer player, ColonistEntity neran) {
        if (!player.getUUID().equals(GUIDES.get(neran.getUUID()))) {
            return false;
        }
        if (player.isShiftKeyDown()) {
            stop(player, End.STOPPED);
        } else {
            next(player);
        }
        return true;
    }

    /** Somebody who can be spared: best without a trade, then whoever is not busy, then the nearest. */
    @Nullable
    private static ColonistEntity findGuide(ServerLevel level, Colony colony, BlockPos near) {
        return Population.colonistsOf(level, colony).stream().filter(neran -> !GUIDES.containsKey(neran.getUUID())
                        && !neran.isNoAi() && !neran.isChildNeran() && !neran.isGuard()
                        && Math.abs(neran.getY() - near.getY()) < 24.0D
                        && !neran.workMemory().carriesLoad() && mayGuide(neran, colony)
                        && LearnGoal.called(neran) == null && neran.distanceToSqr(Vec3.atCenterOf(near)) < 96 * 96)
                .min(Comparator.<ColonistEntity>comparingInt(neran -> neran.professionId() == null ? 0 : 1)
                        .thenComparingInt(neran -> neran.task() == WorkLedger.Task.IDLE ? 0 : 1)
                        .thenComparingDouble(neran -> neran.distanceToSqr(Vec3.atCenterOf(near))))
                .orElse(null);
    }

    private static boolean mayGuide(ColonistEntity neran, Colony colony) {
        DayCycle.Phase phase = neran.phase();
        return neran.isAlive() && colony.colonyId().equals(neran.colonyId()) && !neran.isSleeping()
                && !neran.isPassenger() && phase != DayCycle.Phase.SLEEP;
    }

    // --- the tick ---------------------------------------------------------------------

    public static void tick(MinecraftServer server) {
        if (TOURS.isEmpty() || server.getTickCount() % STEP != 0) {
            return;
        }
        for (Tour tour : List.copyOf(TOURS.values())) {
            step(server, tour);
        }
    }

    private static void step(MinecraftServer server, Tour tour) {
        ServerPlayer player = server.getPlayerList().getPlayer(tour.guest);
        Colony colony = ColonyState.get(server).colony(tour.colony);
        if (player == null) {
            forget(tour.guest);
            return;
        }
        ServerLevel level = VersionCompat.level(player);
        if (colony == null || !player.isAlive() || !level.dimension().equals(colony.dimension())
                || !TourDesk.may(player, colony)) {
            stop(player, End.CLOSED);
            return;
        }
        if (Alarm.ringing(tour.colony)) {
            stop(player, End.ALARM);
            return;
        }
        TourPlaces.Place place = tour.place();
        ColonistEntity guide = guide(level, colony, tour);
        double guestToStop = flat(player.position(), place.look());
        boolean here = tour.here;
        tour.here |= Math.max(Math.abs(player.getX() - place.look().getX() - 0.5D),
                Math.abs(player.getZ() - place.look().getZ() - 0.5D)) <= place.reach() + 2
                || flat(player.position(), place.stand()) <= 5.0D;
        if (guide != null) {
            double behind = Math.sqrt(guide.distanceToSqr(player));
            tour.waiting = !tour.here && TourRules.waits(tour.waiting, behind, guestToStop,
                    flat(guide.position(), place.look()));
            tour.job = new Job(place.stand(), place.look(), place.top(), player, tour.waiting, tour.here);
            tour.walked += tour.waiting || tour.here ? 0 : STEP;
            if (tour.walked > GUIDE_PATIENCE) {
                letGo(tour);
            }
        }
        // Too far: from the guide, or, when nobody guides, from the way to the next stop.
        double away = guide != null ? Math.sqrt(guide.distanceToSqr(player)) : guestToStop - tour.leg;
        tour.far = Math.min(away, guestToStop) > TourRules.LOST_AT ? tour.far + STEP : 0;
        tour.idle = tour.here ? tour.idle + STEP : 0;
        if (tour.far > TourRules.LOST_TICKS) {
            stop(player, End.LOST);
            return;
        }
        if (tour.idle > TourRules.IDLE_TICKS) {
            stop(player, End.IDLE);
            return;
        }
        pin(level, player, tour, place);
        if (tour.here != here || tour.sent == null || server.getTickCount() % SEND < STEP) {
            send(level, colony, player, tour, place);
        }
    }

    @Nullable
    private static ColonistEntity guide(ServerLevel level, Colony colony, Tour tour) {
        if (tour.guide == null) {
            return null;
        }
        if (level.getEntity(tour.guide) instanceof ColonistEntity neran && mayGuide(neran, colony)) {
            return neran;
        }
        letGo(tour);
        return null;
    }

    private static void letGo(Tour tour) {
        if (tour.guide != null) {
            GUIDES.remove(tour.guide);
            tour.guide = null;
            tour.job = null;
        }
    }

    private static void pin(ServerLevel level, ServerPlayer player, Tour tour, TourPlaces.Place place) {
        if (tour.pin == null || tour.pin.isRemoved()) {
            // Over a tall building the pin would be out of sight for whoever stands in front of it.
            tour.pin = TourMarkerEntity.create(level, player.getUUID(), place.look().getX() + 0.5D,
                    place.look().getY() + Math.min(place.top(), 9.0D), place.look().getZ() + 0.5D);
            if (level.isLoaded(place.look())) {
                level.addFreshEntity(tour.pin);
            } else {
                tour.pin = null;
                return;
            }
        }
        tour.pin.keep();
    }

    private static void send(ServerLevel level, Colony colony, ServerPlayer player, Tour tour,
            TourPlaces.Place place) {
        boolean member = ColonyPermissions.effectiveRole(player, colony).member();
        TourPlaces.Place next = tour.index + 1 < tour.places.size() ? tour.places.get(tour.index + 1) : null;
        TourViewPayload view = new TourViewPayload(tour.here ? TourViewPayload.HERE : TourViewPayload.ON_THE_WAY,
                tour.index + 1, tour.places.size(), place.name(), tour.alike.get(tour.index), place.line(),
                tour.here ? TourPlaces.work(level, colony, place) : List.of(),
                tour.here && member ? TourPlaces.trouble(level, colony, place) : List.of(),
                next == null ? Words.NONE : next.name(),
                tour.guide != null ? tour.waiting ? TourViewPayload.WAITS : TourViewPayload.GUIDED
                        : tour.guided ? TourViewPayload.GUIDE_LEFT : TourViewPayload.ALONE);
        if (!view.equals(tour.sent)) {
            tour.sent = view;
            Services.NETWORK.sendToPlayer(player, view);
        }
    }

    private static double flat(Vec3 at, BlockPos to) {
        double dx = at.x - to.getX() - 0.5D;
        double dz = at.z - to.getZ() - 0.5D;
        return Math.sqrt(dx * dx + dz * dz);
    }

    // --- for the checks ---------------------------------------------------------------

    /** What a tour looks like right now, for the real-game check. */
    public record Glance(int index, int total, boolean here, @Nullable UUID guide, boolean waiting, Identifier kind,
            BlockPos stand, BlockPos look, int trouble) {
    }

    @Nullable
    public static Glance glance(UUID guest) {
        Tour tour = TOURS.get(guest);
        return tour == null ? null : new Glance(tour.index, tour.places.size(), tour.here, tour.guide, tour.waiting,
                Identifier.parse(tour.place().site().kind()), tour.place().stand(), tour.place().look(),
                tour.sent == null ? 0 : tour.sent.trouble().size());
    }
}
