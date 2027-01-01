package za.co.neroland.nerocolonies.client;

import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntityType;

import za.co.neroland.nerocolonies.block.entity.PickupCounterBlockEntity;
import za.co.neroland.nerocolonies.client.renderer.PickupCounterRenderer;
import za.co.neroland.nerocolonies.registry.NeroColoniesBlockEntities;

/** The block entities that draw something, for every loader to register. Client only. */
public final class ClientBlockEntityRenderers {

    private ClientBlockEntityRenderers() {
    }

    /** The Pickup Counter, which shows what waits on it. */
    public static BlockEntityType<PickupCounterBlockEntity> counter() {
        return NeroColoniesBlockEntities.PICKUP_COUNTER.get();
    }

    //? if >=1.21.9 {
    public static BlockEntityRendererProvider<PickupCounterBlockEntity, PickupCounterRenderer.State>
            counterRenderer() {
    //?} else {
    /*public static BlockEntityRendererProvider<PickupCounterBlockEntity> counterRenderer() {
    *///?}
        return context -> new PickupCounterRenderer();
    }
}
