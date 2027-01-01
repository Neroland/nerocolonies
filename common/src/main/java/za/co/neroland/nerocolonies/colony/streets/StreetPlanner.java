package za.co.neroland.nerocolonies.colony.streets;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyPermissions;
import za.co.neroland.nerocolonies.colony.ColonyState;
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * The Colony Planner's other three jobs (since 2.0.0): drawing streets, placing tram stops and giving a street up.
 * Sneak-use on a block goes round the modes. A street takes two clicks, its start and its end; using the end again
 * confirms, and the next street starts there.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> the mode and the last clicks are memory only, as in the Planner's own selection.
 */
public final class StreetPlanner {

    /** What the Colony Planner does on a click. */
    public enum Mode {
        BUILDINGS,
        STREET,
        TRAM,
        REMOVE,
        /** Since 2.0.0, like all but the first: see {@link za.co.neroland.nerocolonies.colony.walls.WallPlanner}. */
        WALL,
        WALL_REMOVE;

        Mode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    private static final class Session {
        Mode mode = Mode.BUILDINGS;
        @Nullable
        BlockPos start;
        @Nullable
        BlockPos end;
        long at;
    }

    private static final String KEY = "message.nerocolonies.streets.";
    private static final long CONFIRM_WINDOW = 600L;
    private static final int MAX_SESSIONS = 256;

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    private StreetPlanner() {
    }

    static void clearCaches() {
        SESSIONS.clear();
    }

    /** Forgets one player's clicks. Called when they leave. */
    public static void forget(UUID player) {
        SESSIONS.remove(player);
        za.co.neroland.nerocolonies.colony.walls.WallPlanner.forget(player);
    }

    /** Whether the Planner places buildings for this player now, as it always did. */
    public static boolean buildings(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session == null || session.mode == Mode.BUILDINGS;
    }

    /** Sneak-use on a block: the next mode. */
    public static void nextMode(ServerPlayer player) {
        if (SESSIONS.size() >= MAX_SESSIONS && !SESSIONS.containsKey(player.getUUID())) {
            SESSIONS.clear();
        }
        Session session = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Session());
        session.mode = session.mode.next();
        session.start = null;
        session.end = null;
        za.co.neroland.nerocolonies.colony.walls.WallPlanner.forget(player.getUUID());
        VersionCompat.overlayMessage(player, Component.translatable(
                KEY + "mode." + session.mode.name().toLowerCase(java.util.Locale.ROOT)));
    }

    /** Use in the air, in any mode but buildings: forgets the clicks made so far. */
    public static void reset(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null) {
            session.start = null;
            session.end = null;
            za.co.neroland.nerocolonies.colony.walls.WallPlanner.forget(player.getUUID());
            VersionCompat.overlayMessage(player, Component.translatable(
                    KEY + "mode." + session.mode.name().toLowerCase(java.util.Locale.ROOT)));
        }
    }

    /** Use on a block, in any mode but buildings. {@code ground} is the block itself. */
    public static void click(ServerLevel level, ServerPlayer player, BlockPos ground) {
        Session session = SESSIONS.get(player.getUUID());
        Colony colony = ColonyState.get(level.getServer()).colonyAt(level.dimension(), ground);
        if (session == null) {
            return;
        }
        if (colony == null) {
            VersionCompat.overlayMessage(player, Component.translatable("message.nerocolonies.plan.outside"));
            return;
        }
        if (!ColonyPermissions.check(player, colony, ColonyPermissions.Action.PLAN)) {
            return;
        }
        if (session.mode == Mode.WALL || session.mode == Mode.WALL_REMOVE) {
            za.co.neroland.nerocolonies.colony.walls.WallPlanner.click(level, player, colony, ground,
                    session.mode == Mode.WALL_REMOVE);
            return;
        }
        long now = level.getGameTime();
        boolean again = session.end != null && now - session.at <= CONFIRM_WINDOW
                && TramLines.far(session.end, ground) <= 1;
        if (session.mode == Mode.TRAM) {
            stop(level, player, colony, session, ground, again);
        } else if (session.start == null) {
            session.start = ground.immutable();
            session.end = null;
            post(level, ground, true);
            say(player, KEY + "start");
        } else if (again) {
            String answer = session.mode == Mode.STREET ? StreetDesk.draw(player, colony, session.start, session.end)
                    : StreetDesk.remove(player, colony, session.start, session.end);
            session.start = session.mode == Mode.STREET && StreetDesk.good(answer) ? session.end : null;
            session.end = null;
            say(player, answer);
        } else {
            preview(level, player, colony, session, ground);
        }
        session.at = now;
    }

    private static void preview(ServerLevel level, ServerPlayer player, Colony colony, Session session, BlockPos ground) {
        int blocks = 0;
        int bridge = 0;
        if (session.mode == Mode.STREET) {
            List<Crossings.Cell> way = StreetDesk.way(level, colony, session.start, ground);
            for (Crossings.Cell cell : way) {
                dot(level, cell.bridge() ? ParticleTypes.END_ROD : ParticleTypes.HAPPY_VILLAGER, cell.x(), cell.walk(),
                        cell.z());
                bridge += cell.bridge() ? 1 : 0;
            }
            blocks = way.size();
        } else {
            ColonyStreets.Account account = ColonyStreets.get(level.getServer()).peek(colony.colonyId());
            List<Long> stretch = account == null ? List.of() : StreetDesk.stretch(account, session.start, ground);
            for (Long column : stretch) {
                dot(level, ParticleTypes.FLAME, Paths.unpackX(column), ground.getY() + 1, Paths.unpackZ(column));
            }
            blocks = stretch.size();
        }
        if (blocks == 0) {
            post(level, ground, false);
            say(player, session.mode == Mode.STREET ? StreetDesk.NO_WAY : StreetDesk.NO_STREET);
            return;
        }
        session.end = ground.immutable();
        VersionCompat.overlayMessage(player, Component.translatable(KEY + (session.mode == Mode.STREET
                ? bridge > 0 ? "preview.bridge" : "preview" : "preview.remove"), blocks, bridge));
    }

    private static void stop(ServerLevel level, ServerPlayer player, Colony colony, Session session, BlockPos ground,
            boolean again) {
        if (again) {
            say(player, StreetDesk.addStop(player, colony, session.end));
            session.end = null;
            return;
        }
        TramLines.Spot spot = StreetDesk.spot(level, colony, ground);
        if (spot == null) {
            session.end = null;
            post(level, ground, false);
            say(player, StreetDesk.NO_SPOT);
            return;
        }
        session.end = ground.immutable();
        post(level, spot.pos().below(), true);
        dot(level, ParticleTypes.END_ROD, spot.pos().getX() + Turn.dx(spot.turn()), spot.pos().getY(),
                spot.pos().getZ() + Turn.dz(spot.turn()));
        say(player, "message.nerocolonies.tram.preview");
    }

    private static void say(ServerPlayer player, String key) {
        VersionCompat.overlayMessage(player, Component.translatable(key));
    }

    private static void post(ServerLevel level, BlockPos ground, boolean fits) {
        for (int dy = 1; dy <= 3; dy++) {
            dot(level, fits ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.FLAME, ground.getX(), ground.getY() + dy,
                    ground.getZ());
        }
    }

    private static void dot(ServerLevel level, ParticleOptions particle, int x, int y, int z) {
        level.sendParticles(particle, x + 0.5D, y + 0.2D, z + 0.5D, 2, 0.1D, 0.0D, 0.1D, 0.0D);
    }
}
