package za.co.neroland.nerocolonies.forge;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
//? if >=1.21.6 {
import net.minecraftforge.eventbus.api.bus.BusGroup;
//?} else {
/*import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
*///?}
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.ClientBlockEntityRenderers;
import za.co.neroland.nerocolonies.client.ClientEntityRenderers;
import za.co.neroland.nerocolonies.client.ScreenBindings;
import za.co.neroland.nerocolonies.network.ColonyNetwork;

/**
 * Forge client-only setup: menu screens and entity renderers. Loaded only on the physical client
 * (the entry point gates on {@code Dist.CLIENT}), so the client classes never reach a dedicated
 * server.
 */
public final class ForgeClientSetup {

    private ForgeClientSetup() {
    }

    //? if >=1.21.6 {
    public static void init(BusGroup modBusGroup) {
        FMLClientSetupEvent.getBus(modBusGroup).addListener(event -> event.enqueueWork(() ->
    //?} else {
    /*public static void init(IEventBus modBusGroup) {
        modBusGroup.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() ->
    *///?}
                // One canonical menu->screen table in common; adapted onto vanilla
                // MenuScreens.register here.
                ScreenBindings.registerAll(new ScreenBindings.Registrar() {
                    @Override
                    public <M extends AbstractContainerMenu, U extends AbstractContainerScreen<M>> void register(
                            MenuType<M> type, ScreenBindings.ScreenFactory<M, U> factory) {
                        //? if >=26.4 {
                        MenuScreens.ScreenConstructor<M, U> constructor = factory::create;
                        registerClient(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
                                net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(type), constructor);
                        //?} else {
                        /*MenuScreens.register(type, factory::create);
                        *///?}
                    }
                })));
        //? if >=26.4 {
        // 26.4: no renderer event; entity renderers go into the client registry from client setup.
        FMLClientSetupEvent.getBus(modBusGroup).addListener(event ->
                event.enqueueWork(ForgeClientSetup::registerEntityRenderers));
        //?} else if >=1.21.9 {
        /*EntityRenderersEvent.RegisterRenderers.BUS.addListener(ForgeClientSetup::onRegisterEntityRenderers);
        *///?} else if >=1.21.6 {
        /*EntityRenderersEvent.RegisterRenderers.getBus(modBusGroup).addListener(ForgeClientSetup::onRegisterEntityRenderers);
        *///?} else {
        /*modBusGroup.addListener(ForgeClientSetup::onRegisterEntityRenderers);
        *///?}
        registerNeedsHud(modBusGroup);
        // The needs panel keeps its place in Core's notification stack (since 1.0.2).
        za.co.neroland.nerocolonies.client.ClientNeedsHud.init();
        // The key of the colony tour (since 2.0.0).
        //? if >=1.21.9 {
        net.minecraftforge.client.event.RegisterKeyMappingsEvent.BUS.addListener(event ->
                za.co.neroland.nerocolonies.client.ClientTour.keys().forEach(event::register));
        //?} else if >=1.21.6 {
        /*net.minecraftforge.client.event.RegisterKeyMappingsEvent.getBus(modBusGroup).addListener(event ->
                za.co.neroland.nerocolonies.client.ClientTour.keys().forEach(event::register));
        *///?} else {
        /*modBusGroup.addListener((net.minecraftforge.client.event.RegisterKeyMappingsEvent event) ->
                za.co.neroland.nerocolonies.client.ClientTour.keys().forEach(event::register));
        *///?}
        // Drop the synced colony mirrors on leaving a world/server. Forge 26.x has no global event
        // bus — each event class owns a static BUS — and a statement-bodied lambda keeps the
        // Consumer/Predicate overloads unambiguous.
        //? if >=1.21.6 {
        ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(event -> {
            ColonyNetwork.clearClientCaches();
        });
        //?} else {
        /*MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) ->
                ColonyNetwork.clearClientCaches());
        *///?}
    }

    /**
     * The "Show colony needs" overlay (since 1.0.0). Forge 1.20.6+ draws it as a GUI overlay layer; the
     * event class is looked up first so a Forge build without it logs once and runs without the
     * overlay rather than failing to load. Older Forge draws it after the GUI.
     */
    //? if >=1.21.6 {
    private static void registerNeedsHud(BusGroup modBusGroup) {
    //?} else {
    /*private static void registerNeedsHud(IEventBus modBusGroup) {
    *///?}
        //? if >=1.20.5 {
        try {
            Class.forName(ForgeHudOverlays.EVENT_CLASS, false, ForgeClientSetup.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            NeroColoniesCommon.LOGGER.warn("[NeroColonies] This Forge build has no GUI overlay layer event; the"
                    + " colony needs overlay is disabled. Update Forge to the latest build for your version.");
            return;
        }
        try {
            ForgeHudOverlays.register(modBusGroup);
        } catch (LinkageError e) {
            NeroColoniesCommon.LOGGER.warn("[NeroColonies] Could not register the colony needs overlay on this"
                    + " Forge build ({}).", e.getClass().getSimpleName());
        }
        //?} else {
        /*MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.client.event.RenderGuiEvent.Post event) ->
                za.co.neroland.nerocolonies.client.ClientNeedsHud.render(event.getGuiGraphics()));
        *///?}
    }

    //? if >=26.4 {
    private static void registerEntityRenderers() {
        ClientEntityRenderers.registerAll(new ClientEntityRenderers.Sink() {
            @Override
            public <E extends Entity> void register(EntityType<? extends E> type,
                    EntityRendererProvider<E> provider) {
                registerClient(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
                        net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type), provider);
            }
        });
        registerClient(net.minecraft.client.core.registries.BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
                net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(
                        ClientBlockEntityRenderers.counter()), ClientBlockEntityRenderers.counterRenderer());
    }

    // 26.4 keeps screens/renderers in client registries. Forge 26.4 freezes them before mods load and fires no
    // register event for them, so each registry is opened just long enough to add this mod's entries.
    @SuppressWarnings("unchecked")
    private static <T> void registerClient(net.minecraft.core.Registry<T> registry,
            net.minecraft.resources.Identifier id, T value) {
        net.minecraft.core.MappedRegistry<T> mapped = (net.minecraft.core.MappedRegistry<T>) registry;
        synchronized (mapped) {
            mapped.unfreeze();
            try {
                net.minecraft.core.Registry.register(mapped, id, value);
            } finally {
                mapped.freeze();
            }
        }
    }
    //?} else {
    /*private static void onRegisterEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // One canonical entity->renderer table in common; adapted onto the Forge event here.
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
