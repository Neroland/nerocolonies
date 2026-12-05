package za.co.neroland.nerocolonies.colony;

import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * The worker trace. Off unless the config is on or an operator has toggled it this session.
 * Session only: nothing is saved, and nothing player-shaped is stored.
 */
public final class WorkerDebug {

    private static volatile boolean session;

    private WorkerDebug() {
    }

    public static boolean enabled() {
        return session || NeroColoniesConfig.WORKER_DEBUG.get();
    }

    /** Flips the session toggle. The config stays as it is. */
    public static boolean toggle() {
        session = !session;
        return enabled();
    }

    public static void clear() {
        session = false;
    }
}
