package za.co.neroland.nerocolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
//?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Mob;

import za.co.neroland.nerocolonies.entity.ColonistEntity;
import za.co.neroland.nerocolonies.entity.NeranStatus;

/** The pennant on the back of a Neran who shows somebody round (since 2.0.0), so its guest can follow it. */
//? if >=1.21.2 {
class TourPennantLayer extends RenderLayer<ArmedEntityRenderState, ColonistModel> {
//?} else {
/*class TourPennantLayer extends RenderLayer<Mob, ColonistModel> {
*///?}

    private final TourMarkerModel model = TourMarkerModel.pennant();
    private final TourMarkerState still = new TourMarkerState();

    //? if >=1.21.2 {
    TourPennantLayer(RenderLayerParent<ArmedEntityRenderState, ColonistModel> parent) {
        super(parent);
    }
    //?} else {
    /*TourPennantLayer(RenderLayerParent<Mob, ColonistModel> parent) {
        super(parent);
    }
    *///?}

    static boolean shows(Mob entity) {
        return entity instanceof ColonistEntity neran && neran.status() == NeranStatus.GUIDING && !neran.isPassenger() && !neran.isSleeping();
    }

    //? if >=1.21.9 {
    @Override
    public void submit(PoseStack poseStack, net.minecraft.client.renderer.SubmitNodeCollector collector, int light,
            ArmedEntityRenderState state, float yRot, float xRot) {
        if (!(state instanceof NeranState neran) || !neran.guide || state.isInvisible) {
            return;
        }
        poseStack.pushPose();
        //? if >=26.3 {
        collector.order(0).submitModel(this.model, this.still, poseStack, this.model.renderType(TourMarkerRenderer.TEXTURE), light,
                OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
        //?} else {
        /*collector.order(0).submitModel(this.model, this.still, poseStack, this.model.renderType(TourMarkerRenderer.TEXTURE), light,
                OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor, null);
        *///?}
        poseStack.popPose();
    }
    //?} else if >=1.21.2 {
    /*@Override
    public void render(PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
            ArmedEntityRenderState state, float yRot, float xRot) {
        if (!(state instanceof NeranState neran) || !neran.guide || state.isInvisible) {
            return;
        }
        poseStack.pushPose();
        this.model.renderToBuffer(poseStack, buffers.getBuffer(this.model.renderType(TourMarkerRenderer.TEXTURE)), light,
                OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }
    *///?} else {
    /*@Override
    public void render(PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
            Mob entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw,
            float headPitch) {
        if (!shows(entity) || entity.isInvisible()) {
            return;
        }
        poseStack.pushPose();
        TourMarkerRenderer.draw(this.model, TourMarkerRenderer.TEXTURE, poseStack, buffers, light);
        poseStack.popPose();
    }
    *///?}
}
