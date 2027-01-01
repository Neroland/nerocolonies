package za.co.neroland.nerocolonies.colony.walls;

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
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * The Colony Planner's two wall modes (since 2.0.0). Clicks are session memory: two clicks show a wall, a second click
 * on the same place builds it. A click on the beacon shows a wall round the whole colony, one on a standing wall a gate.
 */
public final class WallPlanner {

    private enum Ask { NOTHING, LINE, RING, GATE, REMOVE }

    private static final class Session {
        @Nullable
        BlockPos start;
        @Nullable
        BlockPos end;
        Ask ask = Ask.NOTHING;
        long at;
    }

    private static final String KEY = "message.nerocolonies.walls.";
    private static final long CONFIRM_WINDOW = 600L;
    private static final int MAX_SESSIONS = 256;
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();

    private WallPlanner() {
    }

    static void clearCaches() {
        SESSIONS.clear();
    }

    /** Forgets one player's clicks. */
    public static void forget(UUID player) {
        SESSIONS.remove(player);
    }

    /** Use on a block. The caller checked that the player may plan for this colony. */
    public static void click(ServerLevel level, ServerPlayer player, Colony colony, BlockPos ground, boolean remove) {
        if (SESSIONS.size() >= MAX_SESSIONS && !SESSIONS.containsKey(player.getUUID())) {
            SESSIONS.clear();
        }
        Session session = SESSIONS.computeIfAbsent(player.getUUID(), id -> new Session());
        long now = level.getGameTime();
        boolean again = session.end != null && now - session.at <= CONFIRM_WINDOW
                && session.end.distManhattan(ground) <= 2;
        session.at = now;
        if (again) {
            confirm(player, colony, session);
            return;
        }
        ColonyWalls.Account account = ColonyWalls.get(level.getServer()).peek(colony.colonyId());
        if (remove) {
            Wall wall = account == null ? null : WallDesk.wallAt(account, ground);
            if (wall != null) {
                show(level, wall, ParticleTypes.FLAME);
            }
            ask(player, session, wall == null ? Ask.NOTHING : Ask.REMOVE, ground, wall == null ? WallDesk.NO_WALL
                    : KEY + "preview.remove");
            return;
        }
        if (session.start == null && ground.equals(colony.beaconPos())) {
            WallDesk.Draft draft = WallDesk.ring(level, colony);
            offer(level, player, session, draft, Ask.RING, ground);
            return;
        }
        if (session.start == null) {
            Wall wall = account == null || WallDesk.openEnd(account, ground) != null ? null
                    : account.wallAt(Paths.pack(ground.getX(), ground.getZ()));
            if (wall != null) {
                int at = WallDesk.gateSpot(wall, ground);
                if (at >= 0) {
                    Wall.Cell cell = wall.cells().get(at);
                    int y = wall.ground().getOrDefault(cell.column(0, 0), ground.getY());
                    for (int dy = 0; dy < 4; dy++) {
                        dot(level, ParticleTypes.END_ROD, cell.x(), y + dy, cell.z());
                    }
                }
                ask(player, session, at < 0 ? Ask.NOTHING : Ask.GATE, ground,
                        at < 0 ? WallDesk.NO_GATE_HERE : KEY + "preview.gate");
                return;
            }
            session.start = ground.immutable();
            session.end = null;
            for (int dy = 1; dy <= 4; dy++) {
                dot(level, ParticleTypes.HAPPY_VILLAGER, ground.getX(), ground.getY() + dy, ground.getZ());
            }
            say(player, KEY + (account != null && WallDesk.openEnd(account, ground) != null ? "start.carry_on" : "start"));
            return;
        }
        offer(level, player, session, WallDesk.line(level, colony, session.start, ground), Ask.LINE, ground);
    }

    private static void offer(ServerLevel level, ServerPlayer player, Session session, WallDesk.Draft draft, Ask ask,
            BlockPos ground) {
        Wall wall = draft.wall();
        if (wall == null) {
            ask(player, session, Ask.NOTHING, ground, draft.refusal());
            return;
        }
        show(level, wall, ParticleTypes.HAPPY_VILLAGER);
        WallLayout layout = WallLayout.of(wall);
        session.ask = ask;
        session.end = ground.immutable();
        VersionCompat.overlayMessage(player, Component.translatable(KEY + (layout.gaps > 0 ? "preview.gaps" : "preview"),
                wall.cells().size(), layout.gates.size(), layout.towers.size(), layout.pieces.size(), layout.gaps));
    }

    private static void ask(ServerPlayer player, Session session, Ask ask, BlockPos ground, String key) {
        session.ask = ask;
        session.end = ask == Ask.NOTHING ? null : ground.immutable();
        say(player, key);
    }

    private static void confirm(ServerPlayer player, Colony colony, Session session) {
        BlockPos end = session.end;
        String answer = switch (session.ask) {
            case LINE -> WallDesk.draw(player, colony, session.start, end);
            case RING -> WallDesk.around(player, colony);
            case GATE -> WallDesk.gate(player, colony, end);
            case REMOVE -> WallDesk.remove(player, colony, end);
            case NOTHING -> WallDesk.NO_WALL;
        };
        session.start = session.ask == Ask.LINE && WallDesk.good(answer) ? end : null; // carry straight on
        session.end = null;
        session.ask = Ask.NOTHING;
        say(player, answer);
    }

    private static void say(ServerPlayer player, String key) {
        VersionCompat.overlayMessage(player, Component.translatable(key));
    }

    private static void show(ServerLevel level, Wall wall, ParticleOptions particle) {
        for (Wall.Cell cell : wall.cells()) {
            Integer y = wall.ground().get(cell.column(0, 0));
            if (y == null) {
                continue;
            }
            boolean gate = wall.gates().contains(cell.column(0, 0));
            dot(level, gate ? ParticleTypes.END_ROD : particle, cell.x(), y, cell.z());
            dot(level, gate ? ParticleTypes.END_ROD : particle, cell.x(), y + WallLayout.HEIGHT, cell.z());
        }
    }

    private static void dot(ServerLevel level, ParticleOptions particle, int x, int y, int z) {
        level.sendParticles(particle, x + 0.5D, y + 0.2D, z + 0.5D, 2, 0.1D, 0.0D, 0.1D, 0.0D);
    }
}
