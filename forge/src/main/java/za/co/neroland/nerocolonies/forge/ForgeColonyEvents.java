package za.co.neroland.nerocolonies.forge;

import java.util.function.Consumer;

//? if <1.21.6 {
/*import net.minecraftforge.common.MinecraftForge;
*///?}
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerocolonies.colony.ColonyDefence;
import za.co.neroland.nerocolonies.command.NeroColoniesCommands;
import za.co.neroland.nerocolonies.lifecycle.ServerStateReset;

/**
 * Forge side of the server-side hooks NeroColonies needs (commands, server start/stop, a player's
 * death for colony defence, and a player leaving). Forge 26.x has no single global
 * event bus — each event class owns a static {@code BUS} — so listeners are attached per event type.
 *
 * <p>The {@code /nerocolonies} tree itself is loader-agnostic and is built in common. The lifecycle
 * pair exists because this mod's job board, life-support registry, definition cache and content
 * cache are {@code static} and would otherwise outlive the world that filled them; see
 * {@link ServerStateReset}.
 */
public final class ForgeColonyEvents {

    private ForgeColonyEvents() {
    }

    /** Called once from the Forge entry point. */
    //? if >=1.21.6 {
    public static void register() {
        ServerStartedEvent.BUS.addListener(event -> ServerStateReset.serverStarted(event.getServer()));
        ServerStoppedEvent.BUS.addListener(event -> ServerStateReset.serverStopped());

        tickTrade();

        RegisterCommandsEvent.BUS.addListener(event ->
                NeroColoniesCommands.register(event.getDispatcher()));

        // Colony defence: an enemy who kills a colony's owner has had their retribution. Registered
        // as a plain consumer, so this listener can observe the death but never cancel it.
        Consumer<LivingDeathEvent> death = event ->
                ColonyDefence.onLivingDeath(event.getEntity(), event.getSource());
        LivingDeathEvent.BUS.addListener(death);
        // The planner's in-memory selection does not outlive the session.
        PlayerEvent.PlayerLoggedOutEvent.BUS.addListener(event ->
                ServerStateReset.playerLeft(event.getEntity().getUUID()));
        // The needs overlay comes back after rejoining (the client offers what it remembers).
        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                ServerStateReset.playerJoined(player);
            }
        });
    }
    //?} else {
    /*public static void register() {
        // Forge before 1.21.6 (EventBus 6): one shared bus, listeners typed by their lambda parameter.
        MinecraftForge.EVENT_BUS.addListener((ServerStartedEvent event) -> ServerStateReset.serverStarted(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> ServerStateReset.serverStopped());
        tickTrade();
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                NeroColoniesCommands.register(event.getDispatcher()));
        Consumer<LivingDeathEvent> death = event ->
                ColonyDefence.onLivingDeath(event.getEntity(), event.getSource());
        MinecraftForge.EVENT_BUS.addListener(death);
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
                ServerStateReset.playerLeft(event.getEntity().getUUID()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                ServerStateReset.playerJoined(player);
            }
        });
    }
    *///?}

    /** Caravans on the road (since 1.10.0); the tick event's shape differs by Forge line. */
    private static void tickTrade() {
        //? if >=1.21.9 {
        net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(event ->
                za.co.neroland.nerocolonies.colony.trade.TradeTraffic.tick(event.server()));
        //?} else if >=1.21.6 {
        /*net.minecraftforge.event.TickEvent.ServerTickEvent.Post.BUS.addListener(event ->
                za.co.neroland.nerocolonies.colony.trade.TradeTraffic.tick(event.getServer()));
        *///?} else if >=1.20.5 {
        /*MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ServerTickEvent.Post event) ->
                za.co.neroland.nerocolonies.colony.trade.TradeTraffic.tick(event.getServer()));
        *///?} else {
        /*MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ServerTickEvent event) -> {
            if (event.phase == net.minecraftforge.event.TickEvent.Phase.END) {
                za.co.neroland.nerocolonies.colony.trade.TradeTraffic.tick(event.getServer());
            }
        });
        *///?}
    }
}
