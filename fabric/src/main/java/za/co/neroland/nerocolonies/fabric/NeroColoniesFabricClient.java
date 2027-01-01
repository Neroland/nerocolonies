package za.co.neroland.nerocolonies.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
//? if <26.4 {
/*import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
*///?}
//? if >=1.21.6 {
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
//?} else {
/*import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
*///?}
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.client.ClientBlockEntityRenderers;
import za.co.neroland.nerocolonies.client.ClientEntityRenderers;
import za.co.neroland.nerocolonies.client.ClientNeedsHud;
import za.co.neroland.nerocolonies.client.ScreenBindings;
import za.co.neroland.nerocolonies.network.ColonyNetwork;

/** Fabric client entry point for NeroColonies. */
public final class NeroColoniesFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        NeroColoniesCommon.LOGGER.info("[NeroColonies] Fabric client bootstrap");
        // Clientbound receivers (client-only API) — registered here, off the dedicated server.
        FabricColonyNetwork.registerClient();

        // One canonical menu->screen table in common; adapted onto vanilla MenuScreens.register here.
        ScreenBindings.registerAll(new ScreenBindings.Registrar() {
            @Override
            public <M extends AbstractContainerMenu, U extends AbstractContainerScreen<M>> void register(
                    MenuType<M> type, ScreenBindings.ScreenFactory<M, U> factory) {
                //? if >=26.4 {
                // 26.4 keeps menu screens in a client registry, keyed by the menu type id.
                MenuScreens.ScreenConstructor<M, U> constructor = factory::create;
                net.minecraft.core.Registry.register(
                        net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
                        net.minecraft.resources.ResourceKey.create(
                                net.minecraft.client.core.registries.ClientRegistries.MENU_SCREEN,
                                net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(type)),
                        constructor);
                //?} else {
                /*MenuScreens.register(type, factory::create);
                *///?}
            }
        });

        // One canonical entity->renderer table in common; adapted onto Fabric's registry here.
        ClientEntityRenderers.registerAll(new ClientEntityRenderers.Sink() {
            @Override
            public <E extends Entity> void register(EntityType<? extends E> type,
                    EntityRendererProvider<E> provider) {
                //? if >=26.4 {
                // 26.4 keeps entity renderers in a client registry, keyed by the entity type id.
                net.minecraft.core.Registry.register(
                        net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
                        net.minecraft.resources.ResourceKey.create(
                                net.minecraft.client.core.registries.ClientRegistries.ENTITY_RENDERER,
                                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type)),
                        provider);
                //?} else {
                /*EntityRendererRegistry.register(type, provider);
                *///?}
            }
        });
        //? if >=26.4 {
        net.minecraft.core.Registry.register(
                net.minecraft.client.core.registries.BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
                net.minecraft.resources.ResourceKey.create(
                        net.minecraft.client.core.registries.ClientRegistries.BLOCK_ENTITY_RENDERER,
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(
                                ClientBlockEntityRenderers.counter())),
                ClientBlockEntityRenderers.counterRenderer());
        //?} else {
        /*net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry.register(
                ClientBlockEntityRenderers.counter(), ClientBlockEntityRenderers.counterRenderer());
        *///?}

        // The "Show colony needs" overlay (since 1.0.0): a HUD element that draws only while it is on.
        // Since 1.0.2 it also keeps its place in Core's notification stack.
        ClientNeedsHud.init();
        // The key of the colony tour (since 2.0.0).
        //? if >=26.1 {
        za.co.neroland.nerocolonies.client.ClientTour.keys().forEach(
                net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper::registerKeyMapping);
        //?} else {
        /*za.co.neroland.nerocolonies.client.ClientTour.keys().forEach(
                net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper::registerKeyBinding);
        *///?}
        //? if >=1.21.6 {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "colony_needs"),
                //? if >=26.4 {
                graphics -> ClientNeedsHud.render(graphics));
                //?} else {
                /*(graphics, delta) -> ClientNeedsHud.render(graphics));
                *///?}
        //?} else {
        /*HudRenderCallback.EVENT.register((graphics, delta) -> ClientNeedsHud.render(graphics));
        *///?}

        // Drop any synced mirror caches on leaving a world/server, so one session's colony state can
        // never be shown in the next (or on a server that does not run NeroColonies).
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                ColonyNetwork.clearClientCaches());
    }
}
