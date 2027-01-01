package za.co.neroland.nerocolonies.lifecycle;

import net.minecraft.server.MinecraftServer;

import za.co.neroland.nerocolonies.colony.ClaimBorder;
import za.co.neroland.nerocolonies.colony.designs.DesignDesk;
import za.co.neroland.nerocolonies.colony.designs.DesignSessions;
import za.co.neroland.nerocolonies.colony.trade.TradeTraffic;

/** What happens once a server tick that belongs to no single colony. Each loader calls it from its tick event. */
public final class ServerTicks {

    private static final int SWEEP_TICKS = 1_200;

    private ServerTicks() {
    }

    public static void tick(MinecraftServer server) {
        TradeTraffic.tick(server);
        ClaimBorder.tick(server);
        DesignSessions.tick(server);
        za.co.neroland.nerocolonies.colony.streets.Trams.tick(server);
        za.co.neroland.nerocolonies.colony.walls.Alarm.tick(server);
        za.co.neroland.nerocolonies.colony.mine.MineTraffic.tick(server);
        za.co.neroland.nerocolonies.colony.tour.Tours.tick(server);
        if (server.getTickCount() % SWEEP_TICKS == 0) {
            DesignDesk.sweep(server);
        }
    }
}
