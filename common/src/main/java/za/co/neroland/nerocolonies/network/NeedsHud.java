package za.co.neroland.nerocolonies.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyNeeds;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.platform.Services;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * The server side of the "Show colony needs" overlay. Since 1.0.0.
 *
 * <p>A player switches the overlay on for one colony from the beacon's Needs tab. While it is on, the
 * colony's beacon pushes that player the top of the needs list every {@value #PUSH_INTERVAL_TICKS}
 * ticks ({@link #push}), and once at once when something changes it ({@link #refresh}). The beacon
 * drives it, so a colony whose beacon is not loaded sends nothing new, which is right: it is not
 * changing either.
 *
 * <p>Since 1.0.3 the overlay survives leaving and rejoining. The client remembers the colony ids on
 * its own computer; when a player joins, the server sends them an "overlay off" payload ({@link
 * #joined}), which also tells the client this server runs NeroColonies, and the client answers once
 * with its list ({@link #resume}). The server keeps nothing between sessions.
 *
 * <h2>Privacy (POPIA/GDPR)</h2>
 *
 * <p>Who is watching which colony is held in memory only: never saved, exported or logged. A player
 * has at most one entry, it is dropped when they leave the server or stop being a member, and the
 * whole map goes when the server stops. The payload carries the colony's name and needs, nothing
 * about any player. Only a member of the colony may watch it, re-checked on every push.
 */
public final class NeedsHud {

    /** How often a beacon pushes its watchers a fresh list, in ticks. */
    public static final int PUSH_INTERVAL_TICKS = 40;

    /** Watch requests closer together than this, from one player, are dropped. */
    private static final int MIN_REQUEST_GAP_TICKS = 10;

    /** Player &rarr; the colony whose needs they asked to see. */
    private static final Map<UUID, UUID> WATCHING = new ConcurrentHashMap<>();

    /** Player &rarr; the game tick of their last request, for the rate limit. */
    private static final Map<UUID, Long> LAST_REQUEST = new ConcurrentHashMap<>();

    private NeedsHud() {
    }

    /** Handles {@link NeedsWatchPayload}. Registered from {@code ColonyNetwork.init()}. */
    public static void handle(NeedsWatchPayload payload, ServerPlayer player) {
        ServerLevel level = VersionCompat.level(player);
        MinecraftServer server = level.getServer();
        if (server == null) {
            return;
        }
        long now = level.getGameTime();
        Long last = LAST_REQUEST.put(player.getUUID(), now);
        if (last != null && now - last >= 0 && now - last < MIN_REQUEST_GAP_TICKS) {
            return;
        }
        if (!payload.on()) {
            WATCHING.remove(player.getUUID());
            Services.NETWORK.sendToPlayer(player, NeedsHudPayload.STOP);
            return;
        }
        watch(server, player, parse(payload.colonyId()));
    }

    /** Called when a player joins: tells their client the overlay is off, so it may offer to resume. */
    public static void joined(ServerPlayer player) {
        Services.NETWORK.sendToPlayer(player, NeedsHudPayload.STOP);
    }

    /**
     * Handles {@link NeedsResumePayload}: switches the overlay on for the first listed colony the
     * player may watch. Does nothing if they already watch one or none qualifies; never answers with
     * "off", because the other ids may belong to other worlds.
     */
    public static void resume(NeedsResumePayload payload, ServerPlayer player) {
        ServerLevel level = VersionCompat.level(player);
        MinecraftServer server = level.getServer();
        if (server == null || WATCHING.containsKey(player.getUUID())) {
            return;
        }
        long now = level.getGameTime();
        Long last = LAST_REQUEST.put(player.getUUID(), now);
        if (last != null && now - last >= 0 && now - last < MIN_REQUEST_GAP_TICKS) {
            return;
        }
        ColonyState state = ColonyState.get(server);
        for (String id : payload.colonyIds()) {
            UUID colonyId = parse(id);
            Colony colony = colonyId == null ? null : state.colony(colonyId);
            if (colony != null && mayWatch(server, player, colony)) {
                WATCHING.put(player.getUUID(), colony.colonyId());
                send(server, player, colony);
                return;
            }
        }
    }

    /** Starts the overlay for {@code player} on {@code colonyId}, if they are a member of it. */
    public static void watch(MinecraftServer server, ServerPlayer player, @Nullable UUID colonyId) {
        Colony colony = colonyId == null ? null : ColonyState.get(server).colony(colonyId);
        if (colony == null || !mayWatch(server, player, colony)) {
            WATCHING.remove(player.getUUID());
            Services.NETWORK.sendToPlayer(player, NeedsHudPayload.STOP);
            return;
        }
        WATCHING.put(player.getUUID(), colony.colonyId());
        send(server, player, colony);
    }

    /** Called by a colony's beacon every tick; does work only every {@value #PUSH_INTERVAL_TICKS}. */
    public static void push(ServerLevel level, Colony colony) {
        if (WATCHING.isEmpty() || level.getGameTime() % PUSH_INTERVAL_TICKS != 0) {
            return;
        }
        MinecraftServer server = level.getServer();
        if (server != null) {
            refresh(server, colony.colonyId());
        }
    }

    /** Sends every watcher of one colony its current list now, e.g. after a rename. */
    public static void refresh(MinecraftServer server, UUID colonyId) {
        if (!WATCHING.containsValue(colonyId)) {
            return;
        }
        Colony colony = ColonyState.get(server).colony(colonyId);
        NeedsHudPayload payload = null;
        for (Map.Entry<UUID, UUID> entry : List.copyOf(WATCHING.entrySet())) {
            if (!entry.getValue().equals(colonyId)) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                WATCHING.remove(entry.getKey());
                continue;
            }
            if (colony == null || !mayWatch(server, player, colony)) {
                WATCHING.remove(entry.getKey());
                Services.NETWORK.sendToPlayer(player, NeedsHudPayload.STOP);
                continue;
            }
            if (payload == null) {
                payload = build(server, colony);
            }
            Services.NETWORK.sendToPlayer(player, payload);
        }
    }

    /** Drops one player. Called when they leave the server. */
    public static void forget(UUID player) {
        WATCHING.remove(player);
        LAST_REQUEST.remove(player);
    }

    /** Drops everything. Called when the server stops. */
    public static void clear() {
        WATCHING.clear();
        LAST_REQUEST.clear();
    }

    private static boolean mayWatch(MinecraftServer server, ServerPlayer player, @Nullable Colony colony) {
        return colony != null
                && !ColonyLife.isSandbox(server, colony.colonyId())
                && ColonyPermissions.can(player, colony, ColonyPermissions.Action.INTERACT);
    }

    private static void send(MinecraftServer server, ServerPlayer player, Colony colony) {
        Services.NETWORK.sendToPlayer(player, build(server, colony));
    }

    private static NeedsHudPayload build(MinecraftServer server, Colony colony) {
        List<ColonySnapshotPayload.NeedLine> lines = new ArrayList<>();
        ServerLevel home = server.getLevel(colony.dimension());
        if (home != null) {
            for (ColonyNeeds.Need need : ColonyNeeds.derive(home, colony)) {
                if (lines.size() >= NeedsHudPayload.MAX_LINES) {
                    break;
                }
                lines.add(new ColonySnapshotPayload.NeedLine(need.label(), need.nameKey(), need.have(),
                        need.needed(), need.etaSoloMinutes(), need.priority()));
            }
        }
        return new NeedsHudPayload(true, colony.colonyId().toString(), colony.name(), lines);
    }

    @Nullable
    private static UUID parse(String id) {
        try {
            return id == null || id.isEmpty() ? null : UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
