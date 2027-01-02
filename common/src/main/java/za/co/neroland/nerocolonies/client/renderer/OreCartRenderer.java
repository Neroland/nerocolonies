package za.co.neroland.nerocolonies.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.entity.OreCartEntity;

/** Draws an ore cart of a mine. */
public class OreCartRenderer extends MineEntityRenderer<OreCartEntity> {

    public OreCartRenderer(EntityRendererProvider.Context context) {
        super(context, new OreCartModel(), Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID,
                "textures/entity/ore_cart.png"));
        this.shadowRadius = 0.5F;
    }

    @Override
    void read(OreCartEntity cart, MineEntityState state, float partialTick) {
        state.yaw = cart.getYRot();
        state.loaded = cart.loaded();
        state.turn = cart.rolledAt(partialTick) / OreCartModel.WHEEL_RADIUS;
    }
}
