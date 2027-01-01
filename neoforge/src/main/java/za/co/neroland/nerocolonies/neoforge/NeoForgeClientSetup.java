package za.co.neroland.nerocolonies.neoforge;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
//? if >=1.20.5 <26.4 {
/*import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
*///?}
//? if >=1.20.4 <26.4 {
/*import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
*///?}
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.ClientNeedsHud;

import za.co.neroland.nerocolonies.client.ClientBlockEntityRenderers;
import za.co.neroland.nerocolonies.client.ClientEntityRenderers;
import za.co.neroland.nerocolonies.client.ScreenBindings;
import za.co.neroland.nerocolonies.network.ColonyNetwork;

/**
 * NeoForge client-only setup: menu screens and entity renderers. Loaded only on the physical client
 * (the entry point gates on {@code Dist.CLIENT}), so the client classes never reach a dedicated
 * server.
 */
public final class NeoForgeClientSetup {

    private NeoForgeClientSetup() {
    }

    public static void init(IEventBus modEventBus) {
        //? if >=26.4 {
        // 26.4 keeps menu screens and entity renderers in client registries.
        modEventBus.addListener(NeoForgeClientSetup::onRegisterClient);
        //?} else if >=1.20.4 {
        /*modEventBus.addListener(NeoForgeClientSetup::onRegisterScreens);
        *///?} else {
        /*modEventBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) ->
                event.enqueueWork(NeoForgeClientSetup::registerLegacyScreens));
        *///?}
        //? if <26.4 {
        /*modEventBus.addListener(NeoForgeClientSetup::onRegisterEntityRenderers);
        *///?}
        // The "Show colony needs" overlay (since 1.0.0): a HUD layer that draws only while it is on.
        // Since 1.0.2 it also keeps its place in Core's notification stack.
        ClientNeedsHud.init();
        // The key of the colony tour (since 2.0.0).
        modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) ->
                za.co.neroland.nerocolonies.client.ClientTour.keys().forEach(event::register));
        //? if >=26.4 {
        modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterHudLayersEvent event) -> event.registerAboveAll(
                Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "colony_needs"),
                g -> ClientNeedsHud.render(g)));
        //?} else if >=1.20.5 {
        /*modEventBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
                Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "colony_needs"),
                (g, delta) -> ClientNeedsHud.render(g)));
        *///?} else {
        /*modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiOverlaysEvent event) ->
                event.registerAboveAll(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "colony_needs"),
                        (gui, graphics, delta, width, height) -> ClientNeedsHud.render(graphics)));
        *///?}
        // Drop the synced colony mirrors on leaving a world/server, so one session's colony state can
        // never be shown in the next (or on a server that does not run NeroColonies). This is on the
        // GAME bus, not the mod bus.
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) ->
                ColonyNetwork.clearClientCaches());
    }

    //? if <1.20.4 {
    /*// NeoForge 20.2 / 20.3 have no RegisterMenuScreensEvent: screens go through vanilla MenuScreens in client setup.
    private static void registerLegacyScreens() {
        ScreenBindings.registerAll(new ScreenBindings.Registrar() {
            @Override
            public <M extends AbstractContainerMenu, U extends AbstractContainerScreen<M>> void register(
                    MenuType<M> type, ScreenBindings.ScreenFactory<M, U> factory) {
                net.minecraft.client.gui.screens.MenuScreens.register(type, factory::create);
            }
        });
    }
    *///?}

    //? if >=26.4 {
    private static void onRegisterClient(net.neoforged.neoforge.registries.RegisterEvent event) {
        event.register(net.minecraft.client.core.registries.ClientRegistries.MENU_SCREEN, helper ->
                ScreenBindings.registerAll(new ScreenBindings.Registrar() {
                    @Override
                    public <M extends AbstractContainerMenu, U extends AbstractContainerScreen<M>> void register(
                            MenuType<M> type, ScreenBindings.ScreenFactory<M, U> factory) {
                        net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<M, U> constructor =
                                factory::create;
                        helper.register(net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(type),
                                constructor);
                    }
                }));
        event.register(net.minecraft.client.core.registries.ClientRegistries.ENTITY_RENDERER, helper ->
                ClientEntityRenderers.registerAll(new ClientEntityRenderers.Sink() {
                    @Override
                    public <E extends Entity> void register(EntityType<? extends E> type,
                            EntityRendererProvider<E> provider) {
                        helper.register(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type),
                                provider);
                    }
                }));
        event.register(net.minecraft.client.core.registries.ClientRegistries.BLOCK_ENTITY_RENDERER, helper ->
                helper.register(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(
                        ClientBlockEntityRenderers.counter()), ClientBlockEntityRenderers.counterRenderer()));
    }
    //?} else if >=1.20.4 {
    /*private static void onRegisterScreens(RegisterMenuScreensEvent event) {
        // One canonical menu->screen table in common; adapted onto the NeoForge event here.
        ScreenBindings.registerAll(new ScreenBindings.Registrar() {
            @Override
            public <M extends AbstractContainerMenu, U extends AbstractContainerScreen<M>> void register(
                    MenuType<M> type, ScreenBindings.ScreenFactory<M, U> factory) {
                event.register(type, factory::create);
            }
        });
    }
    *///?}

    //? if <26.4 {
    /*private static void onRegisterEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // One canonical entity->renderer table in common; adapted onto the NeoForge event here.
        ClientEntityRenderers.registerAll(new ClientEntityRenderers.Sink() {
            @Override
            public <E extends Entity> void register(EntityType<? extends E> type,
                    EntityRendererProvider<E> provider) {
                event.registerEntityRenderer(type, provider);
            }
        });
        event.registerBlockEntityRenderer(ClientBlockEntityRenderers.counter(),
                ClientBlockEntityRenderers.counterRenderer());
    }
    *///?}
}
