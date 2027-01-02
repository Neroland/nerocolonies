package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.data.LenientCodecs;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;

/**
 * The one server-wide colony index: {@code colony id → }{@link Colony}, plus the optional
 * {@link AccessLog} rows filed under the same ids.
 *
 * <p>Persisted as vanilla {@link SavedData} on the <b>overworld</b> (so it is always loaded, even
 * while a colony's own dimension is not) under the name {@code nerocolonies:colonies}. Every
 * accessor goes through Neroland Core's {@link SavedDataRecovery}, so a corrupt file degrades to
 * Core's last-known-good backup (or, failing that, an empty index) instead of crashing the server.
 *
 * <h2>Indexes</h2>
 *
 * <p>Three, all derived and rebuilt from the colony map:
 * <ul>
 *   <li><b>by id</b> — the store itself;</li>
 *   <li><b>by dimension</b> — for "list the colonies here" and for the colony ticker's batches;</li>
 *   <li><b>by chunk</b> — a {@link ClaimIndex} per dimension, so "which colony owns this block?" is
 *       O(1) on the hot path (every block placement inside a claim asks).</li>
 * </ul>
 *
 * <h2>Threading</h2>
 *
 * <p>Server thread only — placement, interaction, commands, the tick and the erasure hook all run
 * there. Nothing here is synchronised.
 *
 * <h2>Privacy (POPIA/GDPR)</h2>
 *
 * <p>Owner UUIDs, access lists and access-log rows live here and only here. {@link ColonyApi} is
 * the boolean-only public surface over them; nothing in this class is called from a client path.
 * Erasure ({@link #forgetPlayer}) and retention ({@link #sweep}) both reach every row, and both log
 * counts only — never who.
 */
public final class ColonyState extends SavedData {

    /** Stable, non-identifying label used for the storage file and recovery logs. */
    public static final String NAME = NeroColoniesCommon.MOD_ID + ":colonies";

    public static final Identifier ID =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "colonies");

    public static final SavedDataType<ColonyState> TYPE =
            SavedDataCompat.type(ID, ColonyState::new, codec());

    /**
     * The server whose retention sweep has already run, so the lazy check in {@link #get} fires at
     * most once per server instance rather than on every call. Written on the server thread;
     * {@code volatile} only so an integrated-server restart in the same JVM is seen promptly.
     */
    private static volatile MinecraftServer prunedFor;

    /**
     * "Is a colony beacon still standing here?" — supplied by the block registry at init so this
     * package never has to import the block package (and so the sweep is inert in any context where
     * blocks were never registered). Defaults to "assume yes", i.e. never orphan anything.
     */
    private static volatile BiPredicate<ServerLevel, BlockPos> beaconCheck = (level, pos) -> true;

    /** The same test for an outpost beacon. Same defaults, same reasoning as {@link #beaconCheck}. */
    private static volatile BiPredicate<ServerLevel, BlockPos> outpostCheck = (level, pos) -> true;

    private final Map<UUID, Colony> byId = new LinkedHashMap<>();
    private final Map<UUID, List<AccessLog.Entry>> accessLog = new LinkedHashMap<>();
    private final Map<UUID, Outpost> outposts = new LinkedHashMap<>();

    // Derived indexes — never serialised, always rebuilt from byId.
    private final Map<ResourceKey<Level>, Set<UUID>> byDimension = new LinkedHashMap<>();
    private final ClaimIndex<ResourceKey<Level>> byChunk = new ClaimIndex<>();
    private final ClaimIndex<ResourceKey<Level>> outpostByChunk = new ClaimIndex<>();

    /**
     * Whether the one-time pass that renames colonies still carrying a founder's player name has
     * run for this world. Persisted so a player who later deliberately names a colony after
     * themselves is not renamed on every restart.
     */
    private boolean namesMigrated;

    /** Wall-clock time of the next access-log retention pass on a long-running server. */
    private static volatile long nextLogSweepMillis;

    /** Interval between access-log retention passes while the server runs. */
    private static final long LOG_SWEEP_INTERVAL_MILLIS = 3_600_000L;

    public ColonyState() {
    }

    /** Installs the "beacon still there?" test. Called once from the block registry's init. */
    public static void setBeaconCheck(BiPredicate<ServerLevel, BlockPos> check) {
        if (check != null) {
            beaconCheck = check;
        }
    }

    /** Installs the "outpost beacon still there?" test. Called once from the block registry's init. */
    public static void setOutpostCheck(BiPredicate<ServerLevel, BlockPos> check) {
        if (check != null) {
            outpostCheck = check;
        }
    }

    /**
     * The one store, on the overworld so it is always loaded. Runs the retention sweep on the first
     * call for a given server instance — once per server, never per call.
     */
    public static ColonyState get(MinecraftServer server) {
        ColonyState state = SavedDataRecovery.get(server.overworld(), TYPE, ColonyState::new, NAME);
        if (prunedFor != server) {
            prunedFor = server; // set first: the sweep must never re-enter itself
            nextLogSweepMillis = System.currentTimeMillis() + LOG_SWEEP_INTERVAL_MILLIS;
            state.sweep(server);
            state.migrateNames(server);
        } else if (System.currentTimeMillis() >= nextLogSweepMillis) {
            // Retention is a promise about how long rows live, so it cannot wait for a restart.
            nextLogSweepMillis = System.currentTimeMillis() + LOG_SWEEP_INTERVAL_MILLIS;
            state.purgeExpiredLogRows();
        }
        return state;
    }

    /** Drops access-log rows older than {@code accessLogRetentionDays}. Returns the count. */
    public int purgeExpiredLogRows() {
        int days = NeroColoniesConfig.ACCESS_LOG_RETENTION_DAYS.get();
        long nowSeconds = System.currentTimeMillis() / 1000L;
        int removed = purgeLogRows(entry -> entry.expired(nowSeconds, days));
        if (removed > 0) {
            this.setDirty();
            NeroColoniesCommon.LOGGER.debug("[NeroColonies] Retention: {} access-log row(s) expired.",
                    removed);
        }
        return removed;
    }

    /**
     * A name for a new or anonymised colony that identifies nobody: {@code "Colony N"} with the
     * smallest {@code N} no other colony uses.
     */
    public String nextNeutralName() {
        Set<String> taken = new java.util.HashSet<>();
        for (Colony colony : this.byId.values()) {
            taken.add(colony.name());
        }
        for (int n = 1; ; n++) {
            String candidate = Colony.DEFAULT_NAME + " " + n;
            if (!taken.contains(candidate)) {
                return candidate;
            }
        }
    }

    /**
     * One-time pass for worlds created before 0.3: colonies used to be named
     * {@code "<founder's player name>'s Colony"}. Any colony whose name still matches its current
     * owner's cached profile name in that pattern, and any server-owned colony (the owner was
     * erased) still in that pattern, gets a neutral name. Counts are logged, names never.
     */
    void migrateNames(MinecraftServer server) {
        if (this.namesMigrated) {
            return;
        }
        int renamed = 0;
        for (Colony colony : List.copyOf(this.byId.values())) {
            if (!colony.name().endsWith(LEGACY_NAME_SUFFIX)) {
                continue;
            }
            boolean legacy;
            if (!colony.hasOwner()) {
                legacy = true;
            } else {
                legacy = VersionCompat.cachedName(server, colony.ownerId())
                        .map(name -> Colony.sanitiseName(name + LEGACY_NAME_SUFFIX)
                                .equals(colony.name()))
                        .orElse(false);
            }
            if (legacy) {
                put(colony.withName(nextNeutralName()));
                renamed++;
            }
        }
        this.namesMigrated = true;
        this.setDirty();
        if (renamed > 0) {
            NeroColoniesCommon.LOGGER.info(
                    "[NeroColonies] Renamed {} colony name(s) that contained a player name.", renamed);
        }
    }

    /** The suffix the pre-0.3 default colony name appended to the founder's player name. */
    private static final String LEGACY_NAME_SUFFIX = "'s Colony";

    // --- queries ------------------------------------------------------------

    @Nullable
    public Colony colony(UUID colonyId) {
        return colonyId == null ? null : this.byId.get(colonyId);
    }

    /** Every colony, in insertion order. */
    public Collection<Colony> colonies() {
        return List.copyOf(this.byId.values());
    }

    public int size() {
        return this.byId.size();
    }

    /** The colonies in one dimension. */
    public List<Colony> coloniesIn(ResourceKey<Level> dimension) {
        Set<UUID> ids = this.byDimension.get(dimension);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Colony> out = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            Colony colony = this.byId.get(id);
            if (colony != null) {
                out.add(colony);
            }
        }
        return out;
    }

    /**
     * The colony whose claim contains {@code pos}, or {@code null}. O(1): the chunk index answers
     * first and the exact square test only runs for the few candidates.
     */
    @Nullable
    public Colony colonyAt(ResourceKey<Level> dimension, BlockPos pos) {
        for (UUID id : this.byChunk.at(dimension, pos.getX(), pos.getZ())) {
            Colony colony = this.byId.get(id);
            if (colony != null && colony.contains(pos)) {
                return colony;
            }
        }
        return null;
    }

    /** Server-side only: how many colonies this player owns. */
    public int ownedCount(UUID player) {
        if (player == null || Colony.SERVER_OWNER.equals(player)) {
            return 0;
        }
        int total = 0;
        for (Colony colony : this.byId.values()) {
            if (colony.isOwner(player)) {
                total++;
            }
        }
        return total;
    }

    /**
     * Server-side only: the colony this player owns — the oldest, when they own several — or
     * {@code null}. The server-owner placeholder owns nothing.
     */
    @Nullable
    public Colony ownedBy(@Nullable UUID player) {
        if (player == null || Colony.SERVER_OWNER.equals(player)) {
            return null;
        }
        Colony oldest = null;
        for (Colony colony : this.byId.values()) {
            if (colony.isOwner(player) && (oldest == null || colony.createdAt() < oldest.createdAt())) {
                oldest = colony;
            }
        }
        return oldest;
    }

    /** Server-side only: the ids of the colonies this player owns or is a member of. */
    public List<UUID> memberOf(UUID player) {
        if (player == null) {
            return List.of();
        }
        List<UUID> out = new ArrayList<>();
        for (Colony colony : this.byId.values()) {
            if (colony.isMember(player)) {
                out.add(colony.colonyId());
            }
        }
        return out;
    }

    // --- outposts -----------------------------------------------------------

    /** One outpost by id, or {@code null}. */
    @Nullable
    public Outpost outpost(UUID outpostId) {
        return outpostId == null ? null : this.outposts.get(outpostId);
    }

    /** Every outpost, in insertion order. */
    public Collection<Outpost> allOutposts() {
        return List.copyOf(this.outposts.values());
    }

    /**
     * The outpost whose claim contains {@code pos}, or {@code null}. Same O(1) chunk-index shape as
     * {@link #colonyAt}; outposts have their own index because their claims are separate ground.
     */
    @Nullable
    public Outpost outpostAt(ResourceKey<Level> dimension, BlockPos pos) {
        for (UUID id : this.outpostByChunk.at(dimension, pos.getX(), pos.getZ())) {
            Outpost outpost = this.outposts.get(id);
            if (outpost != null && outpost.contains(pos)) {
                return outpost;
            }
        }
        return null;
    }

    /**
     * Inserts or replaces an outpost and links it to its parent colony's id set, so the link is
     * navigable in both directions and neither side can be updated without the other.
     */
    public void putOutpost(Outpost outpost) {
        if (outpost == null) {
            return;
        }
        Outpost previous = this.outposts.put(outpost.outpostId(), outpost);
        if (previous != null) {
            unindex(previous);
        }
        index(outpost);
        Colony parent = this.byId.get(outpost.parentColonyId());
        if (parent != null && !parent.outpostIds().contains(outpost.outpostId())) {
            Set<UUID> ids = new LinkedHashSet<>(parent.outpostIds());
            ids.add(outpost.outpostId());
            put(parent.withOutposts(ids));
        }
        this.setDirty();
    }

    /**
     * Removes an outpost and unlinks it from its parent.
     *
     * @return the removed outpost, or {@code null} if there was none
     */
    @Nullable
    public Outpost removeOutpost(UUID outpostId) {
        Outpost removed = this.outposts.remove(outpostId);
        if (removed == null) {
            return null;
        }
        unindex(removed);
        Colony parent = this.byId.get(removed.parentColonyId());
        if (parent != null && parent.outpostIds().contains(outpostId)) {
            Set<UUID> ids = new LinkedHashSet<>(parent.outpostIds());
            ids.remove(outpostId);
            put(parent.withOutposts(ids));
        }
        this.setDirty();
        return removed;
    }

    // --- edits --------------------------------------------------------------

    /** Inserts or replaces a colony and refreshes the derived indexes. */
    public void put(Colony colony) {
        if (colony == null) {
            return;
        }
        Colony previous = this.byId.put(colony.colonyId(), colony);
        if (previous != null) {
            unindex(previous);
        }
        index(colony);
        this.setDirty();
    }

    /**
     * Removes a colony (dissolve). Its access-log rows go with it — the rows only exist to explain
     * what happened to a colony that still exists.
     *
     * @return the removed colony, or {@code null} if there was none
     */
    @Nullable
    public Colony remove(UUID colonyId) {
        Colony removed = this.byId.remove(colonyId);
        if (removed == null) {
            return null;
        }
        unindex(removed);
        this.accessLog.remove(colonyId);
        // Outposts have no independent existence: their parent is gone, so they go with it.
        for (UUID outpostId : removed.outpostIds()) {
            Outpost outpost = this.outposts.remove(outpostId);
            if (outpost != null) {
                unindex(outpost);
            }
        }
        this.setDirty();
        return removed;
    }

    /**
     * Records one action against a colony, if {@code accessLogEnabled} is on. A no-op otherwise —
     * the check lives here so no call site can accidentally log while the feature is off.
     */
    public void log(UUID colonyId, UUID player, AccessLog.Action action) {
        if (colonyId == null || player == null || !NeroColoniesConfig.ACCESS_LOG_ENABLED.get()) {
            return;
        }
        List<AccessLog.Entry> rows = this.accessLog.computeIfAbsent(colonyId, key -> new ArrayList<>());
        if (rows.size() >= AccessLog.MAX_ROWS_PER_COLONY) {
            rows.removeFirst();
        }
        rows.add(AccessLog.Entry.now(player, action));
        this.setDirty();
    }

    /** The rows recorded for one colony, oldest first (empty when logging is off). */
    public List<AccessLog.Entry> logFor(UUID colonyId) {
        List<AccessLog.Entry> rows = this.accessLog.get(colonyId);
        return rows == null || rows.isEmpty() ? List.of() : List.copyOf(rows);
    }

    // --- privacy: erasure, retention, export --------------------------------

    /**
     * POPIA/GDPR erasure for one player: strips the UUID from every access list, purges its
     * access-log rows, and deals with the colonies it owns per {@code erasureOwnedColonyPolicy} —
     * either transferring them to the server (default: the colony keeps running, ownerless, so a
     * co-op server is not griefed by an erasure request) or dissolving them.
     *
     * <p>Returns counts only; callers log counts only. Never the identity.
     *
     * @return {@code [ownedHandled, accessRemoved, logRowsRemoved]}
     */
    public int[] forgetPlayer(UUID player) {
        if (player == null || Colony.SERVER_OWNER.equals(player)) {
            return new int[] {0, 0, 0};
        }
        boolean dissolve = NeroColoniesConfig.erasureDissolves();
        int owned = 0;
        int access = 0;
        List<UUID> toDissolve = new ArrayList<>();
        for (Colony colony : List.copyOf(this.byId.values())) {
            Colony updated = colony;
            if (colony.isOwner(player)) {
                owned++;
                if (dissolve) {
                    toDissolve.add(colony.colonyId());
                    continue;
                }
                // The colony outlives its owner, but nothing it carries may still point at them: a
                // name the owner chose can contain their name, so it is replaced too.
                updated = updated.withOwner(Colony.SERVER_OWNER).withName(nextNeutralName());
            }
            if (updated.accessList().contains(player)) {
                access++;
                updated = updated.revokeAccess(player);
            }
            if (updated != colony) {
                put(updated);
            }
        }
        for (UUID id : toDissolve) {
            remove(id);
        }
        int rows = purgeLogRows(entry -> player.equals(entry.player()));
        if (owned > 0 || access > 0 || rows > 0) {
            this.setDirty();
        }
        return new int[] {owned, access, rows};
    }

    /**
     * The retention pass, run once per server from {@link #get}: drops expired access-log rows and
     * colonies whose beacon block is gone. Both are bounded, both are cheap, and neither touches an
     * unloaded chunk — an unloaded colony is simply left for the next session.
     *
     * @return {@code [expiredAccessLogRows, orphanedColonies, orphanedOutposts]} — counts only, so an
     *         operator command can report what a sweep did without the caller ever seeing a record
     */
    public int[] sweep(MinecraftServer server) {
        int days = NeroColoniesConfig.ACCESS_LOG_RETENTION_DAYS.get();
        long nowSeconds = System.currentTimeMillis() / 1000L;
        int expiredRows = purgeLogRows(entry -> entry.expired(nowSeconds, days));

        int orphans = 0;
        for (Colony colony : List.copyOf(this.byId.values())) {
            ServerLevel level = server.getLevel(colony.dimension());
            if (level == null || !level.isLoaded(colony.beaconPos())) {
                continue; // unloaded: not evidence of anything
            }
            if (!beaconCheck.test(level, colony.beaconPos())) {
                remove(colony.colonyId());
                // The goods go with the colony. They cannot be dropped — a beacon that vanished
                // without a break event (an explosion, a world edit) left no place to drop them —
                // but leaving the store behind would leak it forever.
                ColonyStores.get(server).forget(colony.colonyId());
                // The build record goes the same way, for the same reason: it is keyed by a colony id
                // that no longer resolves to anything.
                ColonyConstruction.get(server).forget(colony.colonyId());
                ColonyRoles.get(server).forget(colony.colonyId());
                ColonyLife.get(server).forget(colony.colonyId());
                ColonyPaths.get(server).forget(colony.colonyId());
                ColonyWorkSites.get(server).forget(colony.colonyId());
                za.co.neroland.nerocolonies.colony.machines.MachineTags.get(server).forget(colony.colonyId());
                za.co.neroland.nerocolonies.colony.trade.TradeCycle.forget(server, colony.colonyId());
                za.co.neroland.nerocolonies.colony.orders.OrderCycle.forget(server, colony.colonyId());
                za.co.neroland.nerocolonies.colony.duty.Duties.forget(server, colony.colonyId());
                za.co.neroland.nerocolonies.colony.streets.Streets.forget(server, colony.colonyId());
                za.co.neroland.nerocolonies.colony.walls.Walls.forget(server, colony.colonyId());
                za.co.neroland.nerocolonies.colony.mine.MineCycle.forget(server, colony.colonyId());
                za.co.neroland.nerocolonies.colony.school.SchoolCycle.forget(server, colony.colonyId());
                za.co.neroland.nerocolonies.colony.visitors.VisitorCycle.forget(server, colony.colonyId());
                orphans++;
            }
        }

        int orphanedOutposts = 0;
        for (Outpost outpost : List.copyOf(this.outposts.values())) {
            if (!this.byId.containsKey(outpost.parentColonyId())) {
                removeOutpost(outpost.outpostId());
                orphanedOutposts++;
                continue;
            }
            ServerLevel level = server.getLevel(outpost.dimension());
            if (level == null || !level.isLoaded(outpost.pos())) {
                continue;
            }
            if (!outpostCheck.test(level, outpost.pos())) {
                removeOutpost(outpost.outpostId());
                orphanedOutposts++;
            }
        }

        // Build records are keyed by colony id, so any plan whose colony has gone (dissolved, erased
        // under the dissolve policy, or swept above) is dead weight. One pass, once per server.
        ColonyConstruction.get(server).retainOnly(java.util.Set.copyOf(this.byId.keySet()));
        ColonyRoles.get(server).retainOnly(java.util.Set.copyOf(this.byId.keySet()));
        ColonyLife.get(server).retainOnly(java.util.Set.copyOf(this.byId.keySet()));
        ColonyPaths.get(server).retainOnly(java.util.Set.copyOf(this.byId.keySet()));
        ColonyWorkSites.get(server).retainOnly(java.util.Set.copyOf(this.byId.keySet()));
        Wonders.retainOnly(server, java.util.Set.copyOf(this.byId.keySet()));
        za.co.neroland.nerocolonies.colony.streets.Streets.retainOnly(server, java.util.Set.copyOf(this.byId.keySet()));
        za.co.neroland.nerocolonies.colony.walls.Walls.retainOnly(server, java.util.Set.copyOf(this.byId.keySet()));

        if (expiredRows > 0 || orphans > 0 || orphanedOutposts > 0) {
            // Counts only — never which colonies or which players (POPIA/GDPR).
            NeroColoniesCommon.LOGGER.info(
                    "[NeroColonies] Retention: dropped {} expired access-log row(s), {} orphaned "
                            + "colony record(s) and {} orphaned outpost record(s).",
                    expiredRows, orphans, orphanedOutposts);
        }
        return new int[] {expiredRows, orphans, orphanedOutposts};
    }

    /**
     * A data-access export of exactly one player's own colony-related records and nothing else:
     * the ids of colonies they own or are a member of, and their own access-log rows. No other
     * player's UUID appears anywhere in the result.
     */
    public JsonObject export(UUID player) {
        JsonObject root = new JsonObject();
        JsonArray ownedIds = new JsonArray();
        JsonArray memberIds = new JsonArray();
        for (Colony colony : this.byId.values()) {
            if (colony.isOwner(player)) {
                ownedIds.add(colony.colonyId().toString());
            } else if (colony.accessList().contains(player)) {
                memberIds.add(colony.colonyId().toString());
            }
        }
        root.add("owned_colonies", ownedIds);
        root.add("member_of_colonies", memberIds);
        JsonArray rows = new JsonArray();
        this.accessLog.forEach((colonyId, entries) -> {
            for (AccessLog.Entry entry : entries) {
                if (player.equals(entry.player())) {
                    JsonObject row = new JsonObject();
                    row.addProperty("colony", colonyId.toString());
                    row.addProperty("action", entry.action().key());
                    row.addProperty("at", entry.epochSeconds());
                    rows.add(row);
                }
            }
        });
        root.add("access_log", rows);
        return root;
    }

    // --- internals ----------------------------------------------------------

    private int purgeLogRows(java.util.function.Predicate<AccessLog.Entry> doomed) {
        int removed = 0;
        for (Map.Entry<UUID, List<AccessLog.Entry>> entry : List.copyOf(this.accessLog.entrySet())) {
            List<AccessLog.Entry> rows = entry.getValue();
            int before = rows.size();
            rows.removeIf(doomed);
            removed += before - rows.size();
            if (rows.isEmpty()) {
                this.accessLog.remove(entry.getKey());
            }
        }
        if (removed > 0) {
            this.setDirty();
        }
        return removed;
    }

    private void index(Colony colony) {
        this.byDimension.computeIfAbsent(colony.dimension(), key -> new LinkedHashSet<>())
                .add(colony.colonyId());
        this.byChunk.add(colony.dimension(), colony.beaconPos().getX(), colony.beaconPos().getZ(),
                colony.claimRadius(), colony.colonyId());
    }

    private void unindex(Colony colony) {
        Set<UUID> ids = this.byDimension.get(colony.dimension());
        if (ids != null) {
            ids.remove(colony.colonyId());
            if (ids.isEmpty()) {
                this.byDimension.remove(colony.dimension());
            }
        }
        this.byChunk.remove(colony.dimension(), colony.beaconPos().getX(), colony.beaconPos().getZ(),
                colony.claimRadius(), colony.colonyId());
    }

    private void index(Outpost outpost) {
        this.outpostByChunk.add(outpost.dimension(), outpost.pos().getX(), outpost.pos().getZ(),
                outpost.claimRadius(), outpost.outpostId());
    }

    private void unindex(Outpost outpost) {
        this.outpostByChunk.remove(outpost.dimension(), outpost.pos().getX(), outpost.pos().getZ(),
                outpost.claimRadius(), outpost.outpostId());
    }

    private void rebuildIndexes() {
        this.byDimension.clear();
        this.byChunk.clear();
        this.outpostByChunk.clear();
        for (Colony colony : this.byId.values()) {
            index(colony);
        }
        for (Outpost outpost : this.outposts.values()) {
            index(outpost);
        }
    }

    // --- persistence (same SavedDataType + Codec pattern as Core) -----------

    private record LogRows(UUID colony, List<AccessLog.Entry> rows) {
        static final Codec<LogRows> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(LogRows::colony),
                LenientCodecs.list(AccessLog.Entry.CODEC, "access-log row").optionalFieldOf("rows", List.of()).forGetter(LogRows::rows)
        ).apply(instance, LogRows::new));
    }

    private static Codec<ColonyState> codec() {
        return RecordCodecBuilder.create(instance -> instance.group(
                LenientCodecs.list(Colony.CODEC, "colony").optionalFieldOf("colonies", List.of())
                        .forGetter(ColonyState::colonyList),
                LenientCodecs.list(LogRows.CODEC, "access-log group").optionalFieldOf("access_log", List.of())
                        .forGetter(ColonyState::logRows),
                LenientCodecs.list(Outpost.CODEC, "outpost").optionalFieldOf("outposts", List.of())
                        .forGetter(ColonyState::outpostList),
                Codec.BOOL.optionalFieldOf("names_migrated", false)
                        .forGetter(state -> state.namesMigrated)
        ).apply(instance, ColonyState::fromParts));
    }

    private List<Outpost> outpostList() {
        return List.copyOf(this.outposts.values());
    }

    private List<Colony> colonyList() {
        return List.copyOf(this.byId.values());
    }

    private List<LogRows> logRows() {
        List<LogRows> out = new ArrayList<>(this.accessLog.size());
        this.accessLog.forEach((colony, rows) -> out.add(new LogRows(colony, List.copyOf(rows))));
        return out;
    }

    private static ColonyState fromParts(List<Colony> colonies, List<LogRows> log,
            List<Outpost> outposts, boolean namesMigrated) {
        ColonyState state = new ColonyState();
        state.namesMigrated = namesMigrated;
        for (Colony colony : colonies) {
            state.byId.put(colony.colonyId(), colony);
        }
        for (LogRows rows : log) {
            if (state.byId.containsKey(rows.colony()) && !rows.rows().isEmpty()) {
                state.accessLog.put(rows.colony(), new ArrayList<>(rows.rows()));
            }
        }
        for (Outpost outpost : outposts) {
            // An outpost whose parent did not survive the load is dropped here rather than being
            // re-parented: an outpost that silently attached itself to a neighbour would be a claim
            // exploit. The retention sweep reports the same case for records that orphan later.
            if (state.byId.containsKey(outpost.parentColonyId())) {
                state.outposts.put(outpost.outpostId(), outpost);
            }
        }
        state.rebuildIndexes();
        return state;
    }
}
