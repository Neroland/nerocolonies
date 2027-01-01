package za.co.neroland.nerocolonies.colony;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.platform.VersionCompat;

/**
 * Shows one player the edge of a colony's claim as a row of lights, for a minute. Since 2.0.0.
 *
 * <p>Switched on and off from the beacon's screen. Only the player who asked sees the lights, and only
 * the stretch near them; no chunk is ever loaded for it. Who is looking at which border is held in
 * memory until the minute is over, and never saved or logged.
 */
public final class ClaimBorder {

    /** How long the border stays, in ticks. */
    public static final int SHOWN_TICKS = 1_200;

    private static final int INTERVAL_TICKS = 20;

    /** Further than this above or below the ground, the lights are drawn at the player's own height. */
    private static final int GROUND_REACH = 10;

    private record Viewing(UUID colony, int until) {
    }

    private static final Map<UUID, Viewing> VIEWING = new ConcurrentHashMap<>();

    private ClaimBorder() {
    }

    /** Shows the border, or hides it again if it is this colony's that is showing. The caller checked the player. */
    public static void toggle(MinecraftServer server, ServerPlayer player, Colony colony) {
        Viewing now = VIEWING.get(player.getUUID());
        if (now != null && now.colony().equals(colony.colonyId())) {
            VIEWING.remove(player.getUUID());
            VersionCompat.overlayMessage(player, Component.translatable("message.nerocolonies.border.hidden"));
            return;
        }
        VIEWING.put(player.getUUID(), new Viewing(colony.colonyId(), server.getTickCount() + SHOWN_TICKS));
        VersionCompat.overlayMessage(player, Component.translatable("message.nerocolonies.border.shown",
                SHOWN_TICKS / 20));
    }

    /** Called once a server tick. */
    public static void tick(MinecraftServer server) {
        if (VIEWING.isEmpty() || server.getTickCount() % INTERVAL_TICKS != 0) {
            return;
        }
        for (Map.Entry<UUID, Viewing> entry : VIEWING.entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Colony colony = ColonyState.get(server).colony(entry.getValue().colony());
            if (player == null || colony == null || server.getTickCount() > entry.getValue().until()
                    || !ColonyPermissions.can(player, colony, ColonyPermissions.Action.INTERACT)) {
                VIEWING.remove(entry.getKey());
                continue;
            }
            ServerLevel level = VersionCompat.level(player);
            if (level.dimension().equals(colony.dimension())) {
                draw(level, player, colony);
            }
        }
    }

    private static void draw(ServerLevel level, ServerPlayer player, Colony colony) {
        int feet = player.blockPosition().getY();
        for (BorderLayout.Column column : BorderLayout.near(colony.beaconPos().getX(), colony.beaconPos().getZ(),
                colony.claimRadius(), player.blockPosition().getX(), player.blockPosition().getZ())) {
            if (!level.hasChunk(column.x() >> 4, column.z() >> 4)) {
                continue;
            }
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.x(), column.z());
            int y = Math.abs(ground - feet) > GROUND_REACH ? feet : ground;
            int height = column.corner() ? 6 : 2;
            for (int dy = 0; dy < height; dy++) {
                light(level, player, column.x() + 0.5D, y + 0.4D + dy, column.z() + 0.5D);
            }
        }
    }

    private static void light(ServerLevel level, ServerPlayer player, double x, double y, double z) {
        //? if >=1.21.4 {
        level.sendParticles(player, ParticleTypes.END_ROD, true, false, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        //?} else {
        /*level.sendParticles(player, ParticleTypes.END_ROD, true, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        *///?}
    }

    /** Whether this player is being shown a border, for the tests. */
    public static boolean showing(UUID player) {
        return VIEWING.containsKey(player);
    }

    /** A player left, or their data is erased. */
    public static void forget(@Nullable UUID player) {
        if (player != null) {
            VIEWING.remove(player);
        }
    }

    /** The server stopped. */
    public static void clear() {
        VIEWING.clear();
    }
}
