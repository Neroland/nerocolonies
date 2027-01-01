package za.co.neroland.nerocolonies.colony.designs;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.plan.Plan;
import za.co.neroland.nerocolonies.platform.VersionCompat;
import za.co.neroland.nerocolonies.registry.NeroColoniesItems;

/**
 * What a player has marked with the Design Book and not added yet (since 1.16.0).
 *
 * <p><b>Privacy (POPIA/GDPR):</b> in memory only, under the player's id, for as long as they are on the server.
 * Never saved, logged or shown to anybody else.
 */
public final class DesignSessions {

    /** A ceiling on what is remembered, so the map cannot grow without limit. */
    private static final int MAX_SESSIONS = 256;

    /** The longest side of a marked box. Far more than a design may have, so that the screen can say so. */
    private static final int MAX_MARKED = 128;

    private static final int OUTLINE_TICKS = 15;

    /** One player's marks, what they filled in, and the drawing they read. */
    static final class Session {
        @Nullable
        UUID colony;
        @Nullable
        ResourceKey<Level> dimension;
        @Nullable
        BlockPos min;
        @Nullable
        BlockPos max;
        /** Which way the front looks: 0 south, 1 west, 2 north, 3 east; -1 while it is not marked. */
        int front = -1;
        @Nullable
        BlockPos frontAt;

        String name = "";
        Design.Purpose purpose = Design.Purpose.HOME;
        @Nullable
        Identifier trade;
        /** The design the drawing becomes a level of, or 0 for a new one. */
        long after;

        /** The drawing as it was read, one plan for each level, all facing south. */
        List<Plan> read = List.of();
        int leftOut;
        /** {@link #read} fitted onto each other, and what is wrong with it. Null until it is worked out. */
        DesignDesk.@Nullable Report report;

        /** The design whose materials are shown, or 0 for the drawing's. */
        long chosen;
        int level = 1;

        void clearMarks() {
            this.dimension = null;
            this.min = null;
            this.max = null;
            this.front = -1;
            this.frontAt = null;
        }

        void clearDraft() {
            this.read = List.of();
            this.leftOut = 0;
            this.report = null;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private DesignSessions() {
    }

    /** Forgets everything. Called when the server stops. */
    public static void reset() {
        SESSIONS.clear();
    }

    /** Forgets one player's marks. Called when they leave and when their data is erased. */
    public static void forget(UUID player) {
        SESSIONS.remove(player);
    }

    static Session of(ServerPlayer player) {
        if (SESSIONS.size() >= MAX_SESSIONS && !SESSIONS.containsKey(player.getUUID())) {
            SESSIONS.clear();
        }
        return SESSIONS.computeIfAbsent(player.getUUID(), id -> new Session());
    }

    /** Makes the marked box large enough to hold {@code pos}. Returns whether it could. */
    static boolean mark(Session session, ResourceKey<Level> dimension, BlockPos pos) {
        if (session.min == null || session.max == null || !dimension.equals(session.dimension)) {
            session.clearMarks();
            session.dimension = dimension;
            session.min = pos.immutable();
            session.max = pos.immutable();
            return true;
        }
        BlockPos min = new BlockPos(Math.min(session.min.getX(), pos.getX()), Math.min(session.min.getY(), pos.getY()),
                Math.min(session.min.getZ(), pos.getZ()));
        BlockPos max = new BlockPos(Math.max(session.max.getX(), pos.getX()), Math.max(session.max.getY(), pos.getY()),
                Math.max(session.max.getZ(), pos.getZ()));
        if (max.getX() - min.getX() >= MAX_MARKED || max.getY() - min.getY() >= MAX_MARKED
                || max.getZ() - min.getZ() >= MAX_MARKED) {
            return false;
        }
        session.min = min;
        session.max = max;
        if (session.frontAt != null) {
            session.front = front(min, max, session.frontAt, session.frontAt);
        }
        return true;
    }

    /**
     * The side of a box that the front door is on: the side nearest to it, and the one {@code viewer} stands on when
     * two are as near.
     */
    static int front(BlockPos min, BlockPos max, BlockPos door, BlockPos viewer) {
        int[] away = {max.getZ() - door.getZ(), door.getX() - min.getX(), door.getZ() - min.getZ(),
            max.getX() - door.getX()};
        int[] out = {viewer.getZ() - max.getZ(), min.getX() - viewer.getX(), min.getZ() - viewer.getZ(),
            viewer.getX() - max.getX()};
        int best = 0;
        for (int side = 1; side < 4; side++) {
            if (away[side] < away[best] || away[side] == away[best] && out[side] > out[best]) {
                best = side;
            }
        }
        return best;
    }

    /** Shows every player who holds a Design Book what they have marked. Once a tick. */
    public static void tick(MinecraftServer server) {
        if (SESSIONS.isEmpty() || server.getTickCount() % OUTLINE_TICKS != 0) {
            return;
        }
        for (Map.Entry<UUID, Session> entry : SESSIONS.entrySet()) {
            Session session = entry.getValue();
            ServerPlayer player = session.min == null ? null : server.getPlayerList().getPlayer(entry.getKey());
            if (player != null && session.max != null
                    && VersionCompat.level(player).dimension().equals(session.dimension)
                    && (player.getMainHandItem().is(NeroColoniesItems.DESIGN_BOOK.get())
                            || player.getOffhandItem().is(NeroColoniesItems.DESIGN_BOOK.get()))) {
                outline(VersionCompat.level(player), player, session.min, session.max, session.front);
            }
        }
    }

    private static void outline(ServerLevel level, ServerPlayer player, BlockPos min, BlockPos max, int front) {
        double x0 = min.getX();
        double y0 = min.getY();
        double z0 = min.getZ();
        double x1 = max.getX() + 1.0D;
        double y1 = max.getY() + 1.0D;
        double z1 = max.getZ() + 1.0D;
        for (int i = 0; i < 4; i++) {
            double y = (i & 1) == 0 ? y0 : y1;
            line(level, player, x0, y, (i & 2) == 0 ? z0 : z1, x1 - x0, 0, 0, front == ((i & 2) == 0 ? 2 : 0));
            line(level, player, (i & 2) == 0 ? x0 : x1, y, z0, 0, 0, z1 - z0, front == ((i & 2) == 0 ? 1 : 3));
            line(level, player, (i & 1) == 0 ? x0 : x1, y0, (i & 2) == 0 ? z0 : z1, 0, y1 - y0, 0, false);
        }
    }

    private static void line(ServerLevel level, ServerPlayer player, double x, double y, double z, double dx,
            double dy, double dz, boolean front) {
        ParticleOptions particle = front ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.END_ROD;
        double length = Math.max(dx, Math.max(dy, dz));
        int steps = Math.max(1, (int) Math.min(48, length * (front ? 2 : 1)));
        for (int i = 0; i <= steps; i++) {
            double at = (double) i / steps;
            //? if >=1.21.4 {
            level.sendParticles(player, particle, true, false, x + dx * at, y + dy * at, z + dz * at, 1, 0.0D, 0.0D,
                    0.0D, 0.0D);
            //?} else {
            /*level.sendParticles(player, particle, true, x + dx * at, y + dy * at, z + dz * at, 1, 0.0D, 0.0D,
                    0.0D, 0.0D);
            *///?}
        }
    }
}
