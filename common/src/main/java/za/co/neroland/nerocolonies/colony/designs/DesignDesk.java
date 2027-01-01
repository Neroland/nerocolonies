package za.co.neroland.nerocolonies.colony.designs;

import java.util.UUID;

import net.minecraft.server.MinecraftServer;

import za.co.neroland.nerocolonies.content.ColonyDefinitions;

public final class DesignDesk {
    private DesignDesk() {
    }

    public static void forget(MinecraftServer server, UUID colony) {
        if (ColonyDesigns.get(server).forget(colony)) {
            ColonyDefinitions.designsChanged(server);
        }
    }
}
