package za.co.neroland.nerocolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.entity.TourMarkerEntity;

/** Draws the pin of a tour over the place the guide talks about, turning and bobbing. Since 2.0.0. */
//? if >=1.21.2 {
public class TourMarkerRenderer extends EntityRenderer<TourMarkerEntity, TourMarkerState> {
//?} else {
/*public class TourMarkerRenderer extends EntityRenderer<TourMarkerEntity> {
*///?}

    static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            NeroColoniesCommon.MOD_ID, "textures/entity/tour_marker.png");

    /** It shines by night as well as by day. */
    private static final int FULL_BRIGHT = 0xF000F0;

    private final TourMarkerModel model = TourMarkerModel.pin();

    public TourMarkerRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    private static void pose(PoseStack poseStack, float age) {
        poseStack.translate(0.0F, Mth.sin(age * 0.1F) * 0.12F, 0.0F);
        //? if >=26.3 {
        poseStack.rotate(Axis.YP.rotationDegrees(age * 2.5F));
        //?} else {
        /*poseStack.mulPose(Axis.YP.rotationDegrees(age * 2.5F));
        *///?}
        poseStack.scale(-1.6F, -1.6F, 1.6F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
    }

    //? if >=1.21.2 {
    @Override
    public TourMarkerState createRenderState() {
        return new TourMarkerState();
    }

    @Override
    public void extractRenderState(TourMarkerEntity entity, TourMarkerState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        TourMarkerState.read(entity, state, partialTick);
    }
    //?}

    //? if >=1.21.9 {
    @Override
    public void submit(TourMarkerState state, PoseStack poseStack,
            net.minecraft.client.renderer.SubmitNodeCollector collector,
            //? if >=26.1 {
            net.minecraft.client.renderer.state.level.CameraRenderState camera) {
            //?} else {
            /*net.minecraft.client.renderer.state.CameraRenderState camera) {
            *///?}
        poseStack.pushPose();
        pose(poseStack, state.age);
        draw(this.model, state, TEXTURE, state, poseStack, collector);
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    private static <S> void draw(net.minecraft.client.model.Model<S> model, S modelState, Identifier texture,
            TourMarkerState state, PoseStack poseStack, net.minecraft.client.renderer.SubmitNodeCollector collector) {
        // Always the long form: since 1.21.9 the last whole number of the short ones is the outline
        // colour, not the tint.
        //? if >=26.3 {
        collector.order(0).submitModel(model, modelState, poseStack, model.renderType(texture),
                FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
        //?} else {
        /*collector.order(0).submitModel(model, modelState, poseStack, model.renderType(texture),
                FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor, null);
        *///?}
    }
    //?}

    //? if >=1.21.2 && <1.21.9 {
    /*@Override
    public void render(TourMarkerState state, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        this.model.setupAnim(state);
        poseStack.pushPose();
        pose(poseStack, state.age);
        this.model.renderToBuffer(poseStack, buffers.getBuffer(this.model.renderType(TEXTURE)), FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
        super.render(state, poseStack, buffers, light);
    }
    *///?}

    //? if <1.21.2 {
    /*@Override
    public void render(TourMarkerEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        TourMarkerState state = new TourMarkerState();
        TourMarkerState.read(entity, state, partialTick);
                poseStack.pushPose();
        pose(poseStack, state.age);
        draw(this.model, TEXTURE, poseStack, buffers, FULL_BRIGHT);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffers, light);
    }

    @Override
    public Identifier getTextureLocation(TourMarkerEntity entity) {
        return TEXTURE;
    }
    *///?}

    //? if >=1.21 && <1.21.2 {
    /*static void draw(net.minecraft.client.model.Model model, Identifier texture, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        model.renderToBuffer(poseStack, buffers.getBuffer(model.renderType(texture)), light,
                OverlayTexture.NO_OVERLAY, -1);
    }
    *///?} else if <1.21 {
    /*static void draw(net.minecraft.client.model.Model model, Identifier texture, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        model.renderToBuffer(poseStack, buffers.getBuffer(model.renderType(texture)), light,
                OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F);
    }
    *///?}
}
