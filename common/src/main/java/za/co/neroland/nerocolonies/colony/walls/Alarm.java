package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.block.AlarmBellBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyBuildings;
import za.co.neroland.nerocolonies.colony.ColonyDefence;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyProgress;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.duty.WatchDuty;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.ai.profession.MineWork;
import za.co.neroland.nerocolonies.link.ColonyLinkEvents;
import za.co.neroland.nerocolonies.link.ColonyLinkModule;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * A colony's alarm (since 2.0.0). It starts when a member rings an Alarm Bell or when danger comes near, sends Nerans
 * indoors and Guards onto the wall, and ends by itself. It never makes anybody attack: {@link ColonyDefence} alone
 * says what a Guard may fight.
 *
 * <p>Everything here is session memory; after a restart every colony is calm. Who rang is never kept.
 */
public final class Alarm {

    /** Creatures whose coming near a colony sets off the bell: raiders and titans. */
    public static final TagKey<EntityType<?>> DANGER = TagKey.create(Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "alarm"));

    /** Why the bell rings. */
    public enum Cause {
        HAND, MOBS, RAIDERS, ENEMY, WARNING;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final int EVERY = 20;
    private static final int LOOK = 40;
    private static final int MOST_POSTS = 24;
    private static final long FEET_KEPT = 200L;

    private static final class State {
        final long since;
        final Cause cause;
        long danger = Long.MIN_VALUE;
        @Nullable
        BlockPos where;
        /** Where each Guard stands, by the Neran's own entity id. */
        final Map<UUID, Long> posts = new HashMap<>();
        final Set<Long> unreachable = new HashSet<>();
        /** Guards that have come to the steps up to their place. */
        final Set<UUID> climbing = new HashSet<>();
        /** The cell indoors each Neran goes to, and the free cells of each building. */
        final Map<UUID, Long> covers = new HashMap<>();
        final Map<BlockPos, List<Long>> rooms = new HashMap<>();
        List<Long> feet = List.of();
        long feetAt = Long.MIN_VALUE;

        State(long since, Cause cause) {
            this.since = since;
            this.cause = cause;
        }
    }

    /** What was seen around a colony. */
    private record Seen(int mobs, boolean raiders, boolean enemy, @Nullable BlockPos where) { }

    private static final Map<UUID, State> RINGING = new HashMap<>();
    private static final Map<UUID, Long> REST_UNTIL = new HashMap<>();
    private static final Map<UUID, Set<String>> RUNG_FOR = new HashMap<>();

    private Alarm() {
    }

    static void forget(UUID colony) {
        RINGING.remove(colony);
        REST_UNTIL.remove(colony);
        RUNG_FOR.remove(colony);
    }

    public static void clearCaches() {
        RINGING.clear();
        REST_UNTIL.clear();
        RUNG_FOR.clear();
    }

    public static boolean ringing(UUID colony) {
        return RINGING.containsKey(colony);
    }

    /** How long the bell has been ringing, in ticks; 0 when all is calm. */
    public static long rungFor(ServerLevel level, UUID colony) {
        State state = RINGING.get(colony);
        return state == null ? 0L : Math.max(1L, level.getGameTime() - state.since);
    }

    /** Why the bell rings now, or null when all is calm. */
    @Nullable
    public static Cause cause(UUID colony) {
        State state = RINGING.get(colony);
        return state == null ? null : state.cause;
    }

    /** Whether a Neran should be indoors now: the bell rings and it is no Guard. */
    public static boolean indoors(ColonistEntity neran) {
        Colony colony = RINGING.isEmpty() ? null : neran.colony();
        return colony != null && ringing(colony.colonyId()) && !neran.isGuard();
    }

    /** Whether a Neran has to leave whatever it does: to go indoors, or as a Guard to go up on the wall. */
    public static boolean calls(ColonistEntity neran) {
        Colony colony = RINGING.isEmpty() ? null : neran.colony();
        if (colony == null || !ringing(colony.colonyId()) || MineWork.below(neran, colony)) {
            return false; // down in the Deep Mine is as safe as indoors
        }
        return indoors(neran) || neran.isGuard() && neran.getTarget() == null && postFor(neran) != null;
    }

    // --- ringing --------------------------------------------------------------------------------

    static void start(ServerLevel level, Colony colony, Cause cause, @Nullable BlockPos where) {
        State state = new State(level.getGameTime(), cause);
        if (where != null) {
            state.danger = state.since;
            state.where = where;
        }
        RINGING.put(colony.colonyId(), state);
        showBells(level, colony, true);
        strike(level, colony, 1.0F);
        ColonyProgress.tellMembers(level.getServer(), colony,
                Component.translatable("message.nerocolonies.bell.alarm." + cause.id(), colony.name()));
        event(colony, true, cause);
        if (cause != Cause.HAND) {
            ColonyLinkEvents.colonyAlert(level.getServer(), colony, "alarm_bell", true,
                    "The alarm bell is ringing in " + colony.name());
        }
    }

    static void end(ServerLevel level, Colony colony) {
        State state = RINGING.remove(colony.colonyId());
        if (state == null) {
            return;
        }
        if (level.getGameTime() - state.since >= NeroColoniesConfig.BELL_LONGEST_TICKS.get()) {
            REST_UNTIL.put(colony.colonyId(), level.getGameTime() + AlarmRules.REST);
        }
        showBells(level, colony, false);
        strike(level, colony, 1.5F);
        ColonyProgress.tellMembers(level.getServer(), colony,
                Component.translatable("message.nerocolonies.bell.clear", colony.name()));
        event(colony, false, state.cause);
    }

    private static void event(Colony colony, boolean ringing, Cause cause) {
        JsonObject extra = new JsonObject();
        extra.addProperty("ringing", ringing);
        extra.addProperty("cause", cause.id());
        ColonyLinkEvents.colonyEvent(colony, ColonyLinkModule.TOPIC_BELL, extra);
    }

    private static void showBells(ServerLevel level, Colony colony, boolean ringing) {
        ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
        if (account == null) {
            return;
        }
        for (BlockPos bell : account.bells()) {
            if (level.isLoaded(bell) && level.getBlockState(bell).getBlock() instanceof AlarmBellBlock) {
                AlarmBellBlock.show(level, bell, ringing);
            }
        }
    }

    private static void strike(ServerLevel level, Colony colony, float pitch) {
        ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
        if (account == null) {
            return;
        }
        for (BlockPos bell : account.bells()) {
            if (level.isLoaded(bell)) {
                level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 4.0F, pitch);
            }
        }
    }

    // --- looking out -----------------------------------------------------------------------------

    /** Every server tick. */
    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % EVERY != 0) {
            return;
        }
        for (Colony colony : List.copyOf(ColonyState.get(server).colonies())) {
            ServerLevel level = server.getLevel(colony.dimension());
            if (level == null || ColonyLife.isSandbox(server, colony.colonyId())) {
                continue;
            }
            if ((server.getTickCount() / EVERY + (colony.colonyId().hashCode() & 1)) % (LOOK / EVERY) == 0) {
                look(level, colony);
            }
            State state = RINGING.get(colony.colonyId());
            if (state != null) {
                long age = level.getGameTime() - state.since;
                if (age > 0 && age % (age < 600 ? 60 : 300) < EVERY) {
                    strike(level, colony, 1.0F);
                }
            }
        }
    }

    private static void look(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        UUID id = colony.colonyId();
        ColonyWalls store = ColonyWalls.get(server);
        ColonyWalls.Account account = store.peek(id);
        State state = RINGING.get(id);
        if (state == null && (account == null || account.bells.isEmpty())) {
            return;
        }
        if (account != null) {
            for (BlockPos bell : account.bells()) {
                if (!level.isLoaded(bell)) {
                    continue;
                }
                BlockState there = level.getBlockState(bell);
                if (!(there.getBlock() instanceof AlarmBellBlock)) {
                    account.bells.remove(bell.asLong());
                    store.setDirty();
                } else if (there.getValue(AlarmBellBlock.RINGING) != (state != null)) {
                    AlarmBellBlock.show(level, bell, state != null);
                }
            }
        }
        long now = level.getGameTime();
        boolean on = NeroColoniesConfig.WALLS_ENABLED.get();
        if (state != null) {
            Seen seen = see(level, colony);
            if (seen.where() != null) {
                state.danger = now;
                if (state.where == null || state.where.distSqr(seen.where()) > 24 * 24) {
                    state.posts.clear();
                    state.climbing.clear();
                    state.where = seen.where();
                }
            }
            if (!on || AlarmRules.over(now, state.since, state.danger, state.cause == Cause.HAND,
                    NeroColoniesConfig.BELL_LONGEST_TICKS.get())) {
                end(level, colony);
            }
            return;
        }
        if (!on || !NeroColoniesConfig.BELL_RINGS_BY_ITSELF.get() || account == null || account.bells.isEmpty()
                || AlarmRules.resting(now, REST_UNTIL.getOrDefault(id, 0L))) {
            return;
        }
        if (warned(id)) {
            start(level, colony, Cause.WARNING, null);
            return;
        }
        Seen seen = see(level, colony);
        if (AlarmRules.rings(seen.mobs(), NeroColoniesConfig.BELL_MOBS.get(), seen.raiders(), seen.enemy())) {
            start(level, colony, seen.raiders() ? Cause.RAIDERS : seen.enemy() ? Cause.ENEMY : Cause.MOBS,
                    seen.where());
        }
    }

    /** Whether the colony's watch knows of a fight that has begun and the bell has not rung for yet. */
    private static boolean warned(UUID colony) {
        Set<String> rung = RUNG_FOR.computeIfAbsent(colony, id -> new HashSet<>());
        Set<String> known = new HashSet<>();
        boolean out = false;
        for (WatchDuty.Warning warning : WatchDuty.warnings(colony)) {
            if (warning.started() && ("COMBAT".equalsIgnoreCase(warning.severity())
                    || "WAR".equalsIgnoreCase(warning.severity()))) {
                known.add(warning.instance());
                out |= rung.add(warning.instance());
            }
        }
        rung.retainAll(known);
        return out;
    }

    private static Seen see(ServerLevel level, Colony colony) {
        BlockPos beacon = colony.beaconPos();
        int reach = colony.claimRadius() + AlarmRules.BEYOND;
        AABB box = new AABB(beacon.getX() - reach, level.getMinY(), beacon.getZ() - reach, beacon.getX() + reach + 1,
                VersionCompat.maxY(level) + 1, beacon.getZ() + reach + 1);
        List<WallRules.Box> built = Walls.buildings(level.getServer(), colony);
        int mobs = 0;
        boolean raiders = false;
        boolean enemy = false;
        BlockPos where = null;
        double least = Double.MAX_VALUE;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            BlockPos at = entity.blockPosition();
            boolean raider = entity.getType().builtInRegistryHolder().is(DANGER) && !ColonyDefence.isGuardian(entity);
            boolean counts = raider;
            if (raider) {
                raiders = true;
            } else if (!colony.contains(at) || !ColonyDefence.isValidTarget(level, colony, entity)) {
                continue;
            } else if (entity instanceof Player) {
                enemy = true;
                counts = true;
            } else if (!entity.hasCustomName() && AlarmRules.near(built, at.getX(), at.getZ(), AlarmRules.NEAR)
                    && outside(level, colony, at)) {
                mobs++;
                counts = true;
            }
            if (counts && at.distSqr(beacon) < least) {
                least = at.distSqr(beacon);
                where = at;
            }
        }
        return new Seen(mobs, raiders, enemy, where);
    }

    /** Whether a place is on the surface: what lives in the caves below a colony is no reason to ring. */
    private static boolean outside(ServerLevel level, Colony colony, BlockPos at) {
        if (level.dimensionType().hasCeiling()) {
            return Math.abs(at.getY() - colony.beaconPos().getY()) <= 16;
        }
        return at.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) - 2;
    }

    // --- where everybody goes ------------------------------------------------------------------------

    /** The place on the wall this Guard holds during an alarm, or null when there is none for it. */
    @Nullable
    public static BlockPos postFor(ColonistEntity guard) {
        Colony colony = RINGING.isEmpty() ? null : guard.colony();
        State state = colony == null ? null : RINGING.get(colony.colonyId());
        if (state == null || !(guard.level() instanceof ServerLevel level)) {
            return null;
        }
        Long mine = state.posts.get(guard.getUUID());
        if (mine != null) {
            return BlockPos.of(mine);
        }
        ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
        if (account == null) {
            return null;
        }
        List<Long> free = new ArrayList<>(account.posts());
        free.removeAll(state.unreachable);
        BlockPos near = state.where == null ? guard.blockPosition() : state.where;
        for (long post : WallRules.posts(free, near.getX(), near.getZ(), MOST_POSTS)) {
            if (!state.posts.containsValue(post)) {
                state.posts.put(guard.getUUID(), post);
                return BlockPos.of(post);
            }
        }
        return null;
    }

    /** Where a Guard goes next on its way to its place on the wall: first to the foot of the best steps, then up. */
    @Nullable
    public static BlockPos wayToPost(ColonistEntity guard) {
        BlockPos post = postFor(guard);
        Colony colony = post == null ? null : guard.colony();
        State state = colony == null ? null : RINGING.get(colony.colonyId());
        if (state == null || !(guard.level() instanceof ServerLevel level)
                || guard.getBlockY() >= post.getY() - 1 || state.climbing.contains(guard.getUUID())) {
            return post;
        }
        long now = level.getGameTime();
        if (state.feetAt == Long.MIN_VALUE || now - state.feetAt > FEET_KEPT) {
            ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
            state.feet = account == null ? List.of() : feetOf(account);
            state.feetAt = now;
        }
        Long foot = WallRules.shortestWay(state.feet, guard.blockPosition().asLong(), post.asLong());
        if (foot == null) {
            return post;
        }
        BlockPos at = BlockPos.of(foot);
        if (guard.blockPosition().distSqr(at) <= 5.0D) {
            state.climbing.add(guard.getUUID());
            return post;
        }
        return at.above();
    }

    /**
     * The foot of the steps by which a Guard that is still up on the wall comes down again, or null when it stands
     * anywhere else. From up there no way leads to a bed, a meal or a post on the ground until it is down.
     */
    @Nullable
    public static BlockPos wayDown(ColonistEntity guard) {
        Colony colony = guard.colony();
        if (colony == null || !(guard.level() instanceof ServerLevel level)) {
            return null;
        }
        ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
        Integer ground = account == null ? null
                : account.under().get(za.co.neroland.nerocolonies.colony.Paths.pack(guard.getBlockX(), guard.getBlockZ()));
        if (ground == null || guard.getBlockY() <= ground + 2) {
            return null;
        }
        long here = guard.blockPosition().asLong();
        Long foot = WallRules.shortestWay(feetOf(account), here, here);
        return foot == null ? null : BlockPos.of(foot).above();
    }

    private static List<Long> feetOf(ColonyWalls.Account account) {
        return WallRules.feet(account.built.values().stream().filter(piece -> piece.part() == WallPart.STEP)
                .map(WallPiece::pos).toList());
    }

    /** A Guard could not get to its place on the wall: nobody is sent there again during this alarm. */
    public static void unreachable(ColonistEntity guard) {
        Colony colony = guard.colony();
        State state = colony == null ? null : RINGING.get(colony.colonyId());
        Long post = state == null ? null : state.posts.remove(guard.getUUID());
        if (state != null) {
            state.climbing.remove(guard.getUUID());
        }
        if (post != null) {
            state.unreachable.add(post);
        }
    }

    /** Where a Neran takes cover during an alarm: its own cell under the roof of the nearest building with room. */
    @Nullable
    public static BlockPos shelter(ColonistEntity neran) {
        Colony colony = RINGING.isEmpty() ? null : neran.colony();
        State state = colony == null ? null : RINGING.get(colony.colonyId());
        if (state == null || !(neran.level() instanceof ServerLevel level)) {
            return null;
        }
        Long mine = state.covers.get(neran.getUUID());
        if (mine != null) {
            return BlockPos.of(mine);
        }
        BlockPos at = neran.blockPosition();
        List<ColonyBuildings.Placed> near = new ArrayList<>();
        for (ColonyBuildings.Placed placed : ColonyBuildings.placed(level, colony)) {
            if (placed.access() != null && (placed.blueprint().hasRole(ColonyBuildings.ROLE_SLEEP)
                    || placed.blueprint().hasRole(ColonyBuildings.ROLE_EAT)
                    || placed.blueprint().hasRole(ColonyBuildings.ROLE_SOCIAL))) {
                near.add(placed);
            }
        }
        near.sort(java.util.Comparator.comparingDouble(placed -> placed.access().distSqr(at)));
        Set<Long> taken = new HashSet<>(state.covers.values());
        for (ColonyBuildings.Placed placed : near) {
            for (long spot : state.rooms.computeIfAbsent(placed.structure().origin(), origin -> Shelter.inside(level, placed))) {
                if (!taken.contains(spot) && !state.unreachable.contains(spot)) {
                    state.covers.put(neran.getUUID(), spot);
                    return BlockPos.of(spot);
                }
            }
        }
        return neran.homePos();
    }

    /** A Neran could not get to its cover: it tries another. */
    public static void noCover(ColonistEntity neran) {
        Colony colony = neran.colony();
        State state = colony == null ? null : RINGING.get(colony.colonyId());
        Long spot = state == null ? null : state.covers.remove(neran.getUUID());
        if (spot != null) {
            state.unreachable.add(spot);
        }
    }

}
