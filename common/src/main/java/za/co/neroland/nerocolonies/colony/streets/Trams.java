package za.co.neroland.nerocolonies.colony.streets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.TramEntity;
import za.co.neroland.nerocolonies.platform.VersionCompat;

import net.minecraft.network.chat.Component;

/**
 * Runs each colony's tram car (since 2.0.0). One car per line goes from stop to stop while somebody waits or rides,
 * and rests at a stop while nobody does. The car carries riders and never goods. Everything here is session memory:
 * after a restart the car stands at a stop again. Who rides is never stored, logged or sent.
 */
public final class Trams {

    private static final double PULL = 0.02D;
    private static final double CREEP = 0.03D;
    /** How long a call for the tram holds. */
    private static final int CALL_TICKS = 1_200;
    /** How long a car waits for somebody who stands on the track. */
    private static final int PATIENCE = 60;
    private static final int STALE_TICKS = 600;
    /** How near to the car somebody has to be to get on. */
    private static final double REACH = 4.5D;

    /** A ride for a Neran: from one stop to another. */
    public record Trip(int from, int to, BlockPos platform) {
    }

    private static final class Car {
        final UUID colony;
        final ResourceKey<Level> dimension;
        final List<TramRules.Rail> rails;
        final int[] stopAt;
        final List<Long> stops;
        final List<BlockPos> platforms;
        double s;
        double v;
        int at;
        int to;
        int heading = 1;
        int dwell;
        int held;
        long seen;
        @Nullable
        TramEntity entity;
        final Map<Integer, Long> calls = new HashMap<>();
        final Map<UUID, Integer> waiting = new HashMap<>();
        final Map<UUID, Integer> riding = new HashMap<>();

        Car(UUID colony, ResourceKey<Level> dimension, List<TramRules.Rail> rails, int[] stopAt, List<Long> stops,
                List<BlockPos> platforms) {
            this.colony = colony;
            this.dimension = dimension;
            this.rails = rails;
            this.stopAt = stopAt;
            this.stops = stops;
            this.platforms = platforms;
            this.s = stopAt[0];
        }

        boolean standing() {
            return this.at == this.to;
        }
    }

    private static final Map<UUID, Car> CARS = new ConcurrentHashMap<>();

    private Trams() {
    }

    /** Whether a colony at this stage builds a tram line of its own accord. */
    static boolean wantsLine(ColonyStage stage) {
        return NeroColoniesConfig.TRAMS_ENABLED.get() && stage.atLeast(ColonyStage.THRIVING);
    }

    /** Takes a colony's car off its line; whoever sits in it gets off beside the track. */
    static void forget(UUID colony) {
        Car car = CARS.remove(colony);
        if (car != null) {
            park(car);
        }
    }

    /** Everything about a colony that is gone. */
    static void forgetAll(UUID colony) {
        forget(colony);
        TramLines.forget(colony);
    }

    static void clearCaches() {
        CARS.clear();
        TramLines.clearCaches();
    }

    static void broken(UUID colony) {
        TramLines.broken(colony);
    }

    private static void park(Car car) {
        if (car.entity != null && !car.entity.isRemoved()) {
            car.entity.ejectPassengers();
            car.entity.discard();
        }
        car.entity = null;
    }

    /** One colony cycle: the line, and whether a car can run on it. */
    static boolean cycle(ServerLevel level, Colony colony, ColonyStreets.Account account, ColonyStage stage) {
        UUID id = colony.colonyId();
        if (!NeroColoniesConfig.TRAMS_ENABLED.get()) {
            forget(id);
            return false;
        }
        boolean changed = TramLines.cycle(level, colony, account, stage);
        if (!ready(account)) {
            forget(id);
            return changed;
        }
        Car car = CARS.get(id);
        if (car == null || !car.stops.equals(account.stops)) {
            forget(id);
            int[] stopAt = new int[account.stops.size()];
            List<BlockPos> platforms = new ArrayList<>();
            for (int i = 0; i < stopAt.length; i++) {
                stopAt[i] = TramLines.indexOf(account, account.stops.get(i));
                platforms.add(platform(level, account, account.stops.get(i), stopAt[i]));
            }
            car = new Car(id, colony.dimension(), TramLines.rails(account), stopAt, List.copyOf(account.stops), platforms);
            CARS.put(id, car);
        }
        car.seen = level.getGameTime();
        return changed;
    }

    /** Whether the whole line and all its stops stand. */
    static boolean ready(ColonyStreets.Account account) {
        if (account.stops.size() < 2 || account.line.isEmpty()) {
            return false;
        }
        for (Piece piece : account.line) {
            if (!piece.equals(account.built.get(piece.pos()))) {
                return false;
            }
        }
        int last = -1;
        for (Long stop : account.stops) {
            int index = TramLines.indexOf(account, stop);
            if (index <= last || !account.built.containsKey(stop)) {
                return false;
            }
            last = index;
        }
        return true;
    }

    /** Where people wait: the lane between the stop and the track, or beside the stop. */
    private static BlockPos platform(ServerLevel level, ColonyStreets.Account account, long stop, int index) {
        int turn = TramLines.facing(level, account, stop);
        BlockPos pos = BlockPos.of(stop);
        BlockPos front = pos.offset(Turn.dx(turn), 0, Turn.dz(turn));
        Piece track = account.line.get(index);
        if (track.column() != za.co.neroland.nerocolonies.colony.Paths.pack(front.getX(), front.getZ())) {
            return front;
        }
        int side = (turn + 1) & 3;
        for (int way : new int[] {side, Turn.opposite(side)}) {
            BlockPos beside = pos.offset(Turn.dx(way), 0, Turn.dz(way));
            if (level.isLoaded(beside) && level.getBlockState(beside).getCollisionShape(level, beside).isEmpty()
                    && !level.getBlockState(beside.below()).getCollisionShape(level, beside.below()).isEmpty()) {
                return beside;
            }
        }
        return pos;
    }

    // --- every tick -------------------------------------------------------------------------------------

    /** Called at the end of every server tick. */
    public static void tick(@Nullable MinecraftServer server) {
        if (server == null || CARS.isEmpty()) {
            return;
        }
        for (Car car : CARS.values()) {
            ServerLevel level = server.getLevel(car.dimension);
            if (level == null || level.getGameTime() - car.seen > STALE_TICKS) {
                forget(car.colony); // its colony no longer ticks
                continue;
            }
            try {
                drive(level, car);
            } catch (RuntimeException e) {
                NeroColoniesCommon.LOGGER.warn("NeroColonies: a tram could not run; it starts again later", e);
                forget(car.colony);
            }
        }
    }

    private static void drive(ServerLevel level, Car car) {
        TramRules.Place place = TramRules.place(car.rails, car.s);
        BlockPos here = BlockPos.containing(place.x(), place.y(), place.z());
        if (!level.isPositionEntityTicking(here)) {
            return; // it stands still while nobody is near; its riders, if any, are kept with it
        }
        TramEntity tram = car.entity;
        if (tram == null || tram.isRemoved()) {
            // A new car always starts at a stop.
            car.s = car.stopAt[car.at];
            car.to = car.at;
            car.v = 0.0D;
            car.riding.clear();
            place = TramRules.place(car.rails, car.s);
            if (!level.isPositionEntityTicking(BlockPos.containing(place.x(), place.y(), place.z()))) {
                return;
            }
            tram = TramEntity.create(level);
            tram.drive(place);
            level.addFreshEntity(tram);
            car.entity = tram;
        }
        if (car.standing()) {
            stand(level, car, tram);
        } else {
            roll(level, car, tram);
        }
        tram.drive(TramRules.place(car.rails, car.s));
    }

    private static void stand(ServerLevel level, Car car, TramEntity tram) {
        tram.setBoarding(true);
        long now = level.getGameTime();
        if (car.dwell > 0) {
            car.dwell--;
            return;
        }
        if (now % 10L != 0L) {
            return;
        }
        car.calls.remove(car.at);
        car.calls.values().removeIf(until -> until < now || until > now + CALL_TICKS);
        boolean[] wanted = new boolean[car.stopAt.length];
        for (int stop : car.calls.keySet()) {
            mark(wanted, stop);
        }
        car.waiting.entrySet().removeIf(entry -> !(level.getEntity(entry.getKey()) instanceof ColonistEntity neran)
                || neran.isRemoved());
        for (int stop : car.waiting.values()) {
            mark(wanted, stop);
        }
        boolean roam = false;
        Set<UUID> aboard = new HashSet<>();
        for (Entity rider : tram.getPassengers()) {
            aboard.add(rider.getUUID());
            roam |= rider instanceof Player;
            Integer stop = car.riding.get(rider.getUUID());
            if (stop != null) {
                mark(wanted, stop);
            }
        }
        car.riding.keySet().retainAll(aboard);
        int way = TramRules.next(car.at, car.heading, wanted, roam);
        if (way == 0) {
            return; // nobody needs it: it rests here
        }
        car.heading = way;
        car.to = car.at + way;
        car.held = 0;
        tram.setBoarding(false);
        bell(level, tram);
    }

    private static void mark(boolean[] wanted, int stop) {
        if (stop >= 0 && stop < wanted.length) {
            wanted[stop] = true;
        }
    }

    private static void roll(ServerLevel level, Car car, TramEntity tram) {
        double target = car.stopAt[car.to];
        double left = Math.abs(target - car.s);
        double way = Math.signum(target - car.s);
        TramRules.Place ahead = TramRules.place(car.rails, car.s + way * 3.0D);
        if (!level.isPositionEntityTicking(BlockPos.containing(ahead.x(), ahead.y(), ahead.z()))) {
            car.v = 0.0D; // the way on is not there now: wait
            return;
        }
        double most = Math.min(TramRules.SPEED, Math.sqrt(2.0D * PULL * left) + CREEP);
        if (car.held < PATIENCE && somebodyAhead(level, car, tram, way)) {
            if (car.held++ == 0) {
                bell(level, tram);
            }
            most = 0.0D;
        }
        car.v = Math.max(0.0D, Math.min(most, car.v + PULL));
        if (left <= car.v + 1.0E-3D) {
            car.s = target;
            car.v = 0.0D;
            car.at = car.to;
            car.dwell = TramRules.DWELL;
            arrive(level, car, tram);
            return;
        }
        car.s += way * car.v;
    }

    private static boolean somebodyAhead(ServerLevel level, Car car, TramEntity tram, double way) {
        TramRules.Place front = TramRules.place(car.rails, car.s + way * 2.8D);
        AABB box = new AABB(front.x() - 0.7D, front.y(), front.z() - 0.7D, front.x() + 0.7D, front.y() + 1.8D,
                front.z() + 0.7D);
        return !level.getEntitiesOfClass(LivingEntity.class, box, living -> living.isAlive() && !living.isSpectator()
                && living.getVehicle() != tram).isEmpty();
    }

    private static void arrive(ServerLevel level, Car car, TramEntity tram) {
        tram.setBoarding(true);
        bell(level, tram);
        for (Entity rider : List.copyOf(tram.getPassengers())) {
            if (rider instanceof Player) {
                continue; // players get off when they like
            }
            Integer stop = car.riding.get(rider.getUUID());
            if (stop == null || stop == car.at) {
                car.riding.remove(rider.getUUID());
                rider.stopRiding();
            }
        }
    }

    private static void bell(ServerLevel level, TramEntity tram) {
        level.playSound(null, tram.getX(), tram.getY() + 1.0D, tram.getZ(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL,
                0.35F, 1.7F);
    }

    // --- riders -----------------------------------------------------------------------------------------------

    /** A player used the car: they get on when it stands. */
    public static void boardPlayer(ServerPlayer player, TramEntity tram) {
        if (!tram.boarding()) {
            VersionCompat.overlayMessage(player, Component.translatable("message.nerocolonies.tram.moving"));
        } else if (!tram.hasRoom()) {
            VersionCompat.overlayMessage(player, Component.translatable("message.nerocolonies.tram.full"));
        } else {
            player.startRiding(tram);
        }
    }

    /** Whether this colony's tram runs now. */
    public static boolean running(UUID colony) {
        return CARS.containsKey(colony);
    }

    /** Where people stand at the stops of a running line; empty when none runs. */
    public static List<BlockPos> platforms(UUID colony) {
        Car car = CARS.get(colony);
        return car == null ? List.of() : car.platforms.stream().filter(java.util.Objects::nonNull).toList();
    }

    /** Calls the car to a stop. Returns whether the line runs and has that stop; 0 blocks means it stands there. */
    static int call(ServerLevel level, UUID colony, BlockPos stop) {
        Car car = CARS.get(colony);
        int index = car == null ? -1 : car.stops.indexOf(stop.asLong());
        if (index < 0) {
            return -1;
        }
        if (car.standing() && car.at == index) {
            car.dwell = Math.max(car.dwell, TramRules.DWELL);
            return 0;
        }
        car.calls.put(index, level.getGameTime() + CALL_TICKS);
        return (int) Math.max(1.0D, Math.abs(car.s - car.stopAt[index]));
    }

    /** A ride that brings a Neran to its goal quicker than walking, or null. */
    @Nullable
    public static Trip trip(UUID colony, BlockPos from, BlockPos goal) {
        Car car = CARS.get(colony);
        if (car == null || car.entity == null || car.entity.isRemoved() || !car.entity.hasRoom()) {
            return null;
        }
        int walk = TramLines.far(from, goal);
        Trip best = null;
        double most = 40.0D; // for less than two seconds nobody waits
        for (int a = 0; a < car.stopAt.length; a++) {
            int toStop = TramLines.far(from, car.platforms.get(a));
            if (toStop >= walk) {
                continue;
            }
            for (int b = 0; b < car.stopAt.length; b++) {
                if (a == b) {
                    continue;
                }
                double saved = TramRules.saved(walk, toStop, Math.abs(car.s - car.stopAt[a]),
                        Math.abs(car.stopAt[b] - car.stopAt[a]), Math.abs(a - b) - 1,
                        TramLines.far(car.platforms.get(b), goal));
                if (saved > most) {
                    most = saved;
                    best = new Trip(a, b, car.platforms.get(a));
                }
            }
        }
        return best;
    }

    /** A Neran waits at a stop for its ride. Returns false when the line no longer runs. */
    public static boolean await(ColonistEntity neran, UUID colony, Trip trip) {
        Car car = CARS.get(colony);
        if (car == null || trip.from() >= car.stopAt.length || trip.to() >= car.stopAt.length
                || !car.platforms.get(trip.from()).equals(trip.platform())) {
            return false;
        }
        car.waiting.put(neran.getUUID(), trip.from());
        return true;
    }

    /** It no longer waits. */
    public static void leave(ColonistEntity neran, UUID colony) {
        Car car = CARS.get(colony);
        if (car != null) {
            car.waiting.remove(neran.getUUID());
        }
    }

    /** Gets a waiting Neran on when the car stands at its stop with a seat free. */
    public static boolean board(ColonistEntity neran, UUID colony, Trip trip) {
        Car car = CARS.get(colony);
        if (car == null || car.entity == null || car.entity.isRemoved() || !car.standing() || car.at != trip.from()
                || !car.entity.hasRoom() || neran.distanceToSqr(car.entity) > REACH * REACH) {
            return false;
        }
        if (!neran.startRiding(car.entity)) {
            return false;
        }
        car.waiting.remove(neran.getUUID());
        car.riding.put(neran.getUUID(), trip.to());
        car.dwell = Math.max(car.dwell, 20);
        return true;
    }

    /** Where the car stands now, for the checks that watch it; null while none runs. */
    @Nullable
    public static TramEntity car(UUID colony) {
        Car car = CARS.get(colony);
        return car == null ? null : car.entity;
    }
}
