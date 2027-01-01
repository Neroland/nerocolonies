package za.co.neroland.nerocolonies.colony;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * A short, rare word to the colony's members when work is stuck for a reason they can fix: no tool
 * left in storage, or storage with no room. The needs list (the panel kept in Neroland Core's
 * notification stack) carries the same fact for as long as it lasts. The chat line is only the
 * nudge, and it is not repeated inside {@link #COOLDOWN_TICKS}.
 *
 * <p>Session memory only. Nothing player-shaped is stored: the maps are keyed by colony id.
 */
public final class WorkNotices {

    /** Five minutes between chat lines of one kind for one colony. */
    public static final long COOLDOWN_TICKS = 6_000L;

    private static final int TOOL = 0;
    private static final int STORAGE = 1;

    /** Last chat time per colony, {@code [tool, storage]}. */
    private static final ConcurrentHashMap<UUID, long[]> LAST = new ConcurrentHashMap<>();

    /** Colonies whose last deposit did not fit. Read by the needs list, cleared when a deposit fits. */
    private static final Set<UUID> FULL = ConcurrentHashMap.newKeySet();

    private WorkNotices() {
    }

    /** Forgets every notice. Called when the server stops, so the next world starts clean. */
    public static void clear() {
        LAST.clear();
        FULL.clear();
    }

    /** Whether this colony's storage refused a deposit and has not accepted one since. */
    public static boolean storageFull(UUID colonyId) {
        return colonyId != null && FULL.contains(colonyId);
    }

    /** A deposit did not fit. The needs list asks for another crate until one fits again. */
    public static void markStorageFull(ServerLevel level, Colony colony) {
        if (colony == null || ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
            return;
        }
        FULL.add(colony.colonyId());
        tell(level, colony, STORAGE, "message.nerocolonies.work.storage_full");
    }

    /** A deposit fitted. The full-storage need goes away. */
    public static void clearStorageFull(UUID colonyId) {
        if (colonyId != null) {
            FULL.remove(colonyId);
        }
    }

    /** A Neran needed a tool and storage had none. */
    public static void missingTool(ServerLevel level, Colony colony) {
        tell(level, colony, TOOL, "message.nerocolonies.work.no_tool");
    }

    private static void tell(ServerLevel level, Colony colony, int kind, String key) {
        if (colony == null || ColonyLife.isSandbox(level.getServer(), colony.colonyId())) {
            return;
        }
        long now = level.getGameTime();
        long[] stamps = LAST.computeIfAbsent(colony.colonyId(), id -> new long[] {Long.MIN_VALUE, Long.MIN_VALUE});
        if (now >= stamps[kind] && now - stamps[kind] < COOLDOWN_TICKS) {
            return;
        }
        stamps[kind] = now;
        tellMembers(level, colony, Component.translatable(key));
    }

    /** Tells every member near the colony something, in chat. */
    public static void tellMembers(ServerLevel level, Colony colony, Component text) {
        int radius = NeroColoniesConfig.AI_ACTIVE_RADIUS.get();
        int reach = radius <= 0 ? 64 : radius;
        double reachSqr = (double) reach * reach;
        for (ServerPlayer player : level.players()) {
            if (!colony.isMember(player.getUUID())) {
                continue;
            }
            if (player.distanceToSqr(colony.beaconPos().getX() + 0.5D, colony.beaconPos().getY(),
                    colony.beaconPos().getZ() + 0.5D) > reachSqr) {
                continue;
            }
            player.sendSystemMessage(text);
        }
    }
}
