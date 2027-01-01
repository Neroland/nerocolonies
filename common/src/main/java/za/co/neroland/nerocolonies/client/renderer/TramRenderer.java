package za.co.neroland.nerocolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.entity.TramEntity;

/** Draws the colony's tram (since 2.0.0). */
//? if >=1.21.2 {
public class TramRenderer extends EntityRenderer<TramEntity, TramState> {
//?} else {
/*public class TramRenderer extends EntityRenderer<TramEntity> {
*///?}

    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            NeroColoniesCommon.MOD_ID, "textures/entity/tram.png");

    private final TramModel model = new TramModel();

    public TramRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.2F;
    }

    private static void pose(PoseStack poseStack, TramState state) {
        //? if >=26.3 {
        poseStack.rotate(Axis.YP.rotationDegrees(180.0F - state.yaw));
        poseStack.rotate(Axis.XP.rotationDegrees(-state.pitch));
        //?} else {
        /*poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - state.yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(-state.pitch));
        *///?}
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
    }

    //? if >=26.3 {
    @Override
    protected AABB getBoundingBoxForCulling(TramEntity entity, float partialTick) {
        return super.getBoundingBoxForCulling(entity, partialTick).inflate(1.0D);
    }
    //?} else if >=1.21.2 {
    /*@Override
    protected AABB getBoundingBoxForCulling(TramEntity entity) {
        return super.getBoundingBoxForCulling(entity).inflate(1.0D);
    }
    *///?} else {
    /*@Override
    public boolean shouldRender(TramEntity entity, net.minecraft.client.renderer.culling.Frustum frustum,
            double cameraX, double cameraY, double cameraZ) {
        AABB box = entity.getBoundingBox().inflate(1.0D);
        return entity.shouldRender(cameraX, cameraY, cameraZ) && frustum.isVisible(box);
    }
    *///?}

    //? if >=1.21.2 {
    @Override
    public TramState createRenderState() {
        return new TramState();
    }

    @Override
    public void extractRenderState(TramEntity entity, TramState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        TramState.read(entity, state, partialTick);
    }
    //?}

    //? if >=1.21.9 {
    @Override
    public void submit(TramState state, PoseStack poseStack,
            net.minecraft.client.renderer.SubmitNodeCollector collector,
            //? if >=26.1 {
            net.minecraft.client.renderer.state.level.CameraRenderState camera) {
            //?} else {
            /*net.minecraft.client.renderer.state.CameraRenderState camera) {
            *///?}
        poseStack.pushPose();
        pose(poseStack, state);
        //? if >=26.3 {
        collector.order(0).submitModel(this.model, state, poseStack, this.model.renderType(TEXTURE),
                state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
        //?} else {
        /*collector.order(0).submitModel(this.model, state, poseStack, this.model.renderType(TEXTURE),
                state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor, null);
        *///?}
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
    //?}

    //? if >=1.21.2 && <1.21.9 {
    /*@Override
    public void render(TramState state, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        this.model.setupAnim(state);
        poseStack.pushPose();
        pose(poseStack, state);
        this.model.renderToBuffer(poseStack, buffers.getBuffer(this.model.renderType(TEXTURE)), light,
                OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
        super.render(state, poseStack, buffers, light);
    }
    *///?}

    //? if <1.21.2 {
    /*@Override
    public void render(TramEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        TramState state = new TramState();
        TramState.read(entity, state, partialTick);
        this.model.show(state);
        poseStack.pushPose();
        pose(poseStack, state);
        TradeCartRenderer.draw(this.model, TEXTURE, poseStack, buffers, light);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffers, light);
    }

    @Override
    public Identifier getTextureLocation(TramEntity entity) {
        return TEXTURE;
    }
    *///?}
}
