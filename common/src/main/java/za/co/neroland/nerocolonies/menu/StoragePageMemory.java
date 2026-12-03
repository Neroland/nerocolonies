package za.co.neroland.nerocolonies.menu;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

/**
 * Which page of colony storage each player last looked at, so a Storage Crate or Colony Depot opens
 * where the player left it instead of always on page 1.
 *
 * <p>Memory only, like the Colony Planner's selection: nothing here is saved, exported or logged. A
 * player has at most one entry (the colony whose storage they opened last), it is dropped when they
 * leave the server, and the whole map goes when the server stops. Opening another colony's storage
 * starts that colony on page 1.
 */
public final class StoragePageMemory {

    record Entry(UUID colonyId, int page) {
    }

    private static final Map<UUID, Entry> PAGES = new ConcurrentHashMap<>();

    private StoragePageMemory() {
    }

    /** The page {@code player} last viewed in {@code colonyId}'s storage, or 0. */
    public static int recall(@Nullable UUID player, @Nullable UUID colonyId) {
        return player == null ? 0 : recall(PAGES.get(player), colonyId);
    }

    /** Pure lookup, for tests. */
    static int recall(@Nullable Entry entry, @Nullable UUID colonyId) {
        return entry != null && colonyId != null && entry.colonyId().equals(colonyId)
                ? Math.max(0, entry.page()) : 0;
    }

    /** Records the page {@code player} is now looking at. */
    public static void remember(@Nullable UUID player, @Nullable UUID colonyId, int page) {
        if (player == null || colonyId == null) {
            return;
        }
        PAGES.put(player, new Entry(colonyId, Math.max(0, page)));
    }

    /** Drops one player's entry. Called when the player leaves the server. */
    public static void forget(UUID player) {
        PAGES.remove(player);
    }

    /** Drops everything. Called when the server stops. */
    public static void clear() {
        PAGES.clear();
    }
}
