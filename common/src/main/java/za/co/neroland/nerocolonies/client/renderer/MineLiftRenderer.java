package za.co.neroland.nerocolonies.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.entity.MineLiftEntity;

/** Draws the cage of a mine and the ropes it hangs from. */
public class MineLiftRenderer extends MineEntityRenderer<MineLiftEntity> {

    public MineLiftRenderer(EntityRendererProvider.Context context) {
        super(context, new MineLiftModel(), Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID,
                "textures/entity/mine_lift.png"));
    }

    @Override
    void read(MineLiftEntity lift, MineEntityState state, float partialTick) {
        state.yaw = 0.0F;
        state.rope = (float) (lift.ropeTop() - Mth.lerp(partialTick, lift.yOld, lift.getY()));
    }

    @Override
    AABB drawn(MineLiftEntity lift, AABB box) {
        return box.inflate(0.5D).expandTowards(0.0D, Math.max(0.0D, lift.ropeTop() - lift.getY()), 0.0D);
    }
}
