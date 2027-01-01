package za.co.neroland.nerocolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/** Draws one model with one texture: the lift or an ore cart of a Deep Mine. */
//? if >=1.21.2 {
public abstract class MineEntityRenderer<T extends Entity> extends EntityRenderer<T, MineEntityState> {
//?} else {
/*public abstract class MineEntityRenderer<T extends Entity> extends EntityRenderer<T> {
*///?}

    private final MineEntityModel model;
    private final Identifier texture;

    protected MineEntityRenderer(EntityRendererProvider.Context context, MineEntityModel model, Identifier texture) {
        super(context);
        this.model = model;
        this.texture = texture;
    }

    abstract void read(T entity, MineEntityState state, float partialTick);

    /** The box that is drawn into. */
    AABB drawn(T entity, AABB box) {
        return box.inflate(0.5D);
    }

    private static void pose(PoseStack poseStack, float yaw) {
        //? if >=26.3 {
        poseStack.rotate(Axis.YP.rotationDegrees(180.0F - yaw));
        //?} else {
        /*poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        *///?}
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
    }

    //? if >=26.3 {
    @Override
    protected AABB getBoundingBoxForCulling(T entity, float partialTick) {
        return drawn(entity, super.getBoundingBoxForCulling(entity, partialTick));
    }
    //?} else if >=1.21.2 {
    /*@Override
    protected AABB getBoundingBoxForCulling(T entity) {
        return drawn(entity, super.getBoundingBoxForCulling(entity));
    }
    *///?} else {
    /*@Override
    public boolean shouldRender(T entity, net.minecraft.client.renderer.culling.Frustum frustum, double cameraX,
            double cameraY, double cameraZ) {
        return entity.shouldRender(cameraX, cameraY, cameraZ)
                && frustum.isVisible(drawn(entity, entity.getBoundingBox()));
    }
    *///?}

    //? if >=1.21.2 {
    @Override
    public MineEntityState createRenderState() {
        return new MineEntityState();
    }

    @Override
    public void extractRenderState(T entity, MineEntityState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        read(entity, state, partialTick);
    }
    //?}

    //? if >=1.21.9 {
    @Override
    public void submit(MineEntityState state, PoseStack poseStack,
            net.minecraft.client.renderer.SubmitNodeCollector collector,
            //? if >=26.1 {
            net.minecraft.client.renderer.state.level.CameraRenderState camera) {
            //?} else {
            /*net.minecraft.client.renderer.state.CameraRenderState camera) {
            *///?}
        poseStack.pushPose();
        pose(poseStack, state.yaw);
        //? if >=26.3 {
        collector.order(0).submitModel(this.model, state, poseStack, this.model.renderType(this.texture),
                state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
        //?} else {
        /*collector.order(0).submitModel(this.model, state, poseStack, this.model.renderType(this.texture),
                state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor, null);
        *///?}
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }
    //?}

    //? if >=1.21.2 && <1.21.9 {
    /*@Override
    public void render(MineEntityState state, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        this.model.setupAnim(state);
        poseStack.pushPose();
        pose(poseStack, state.yaw);
        this.model.renderToBuffer(poseStack, buffers.getBuffer(this.model.renderType(this.texture)), light,
                OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
        super.render(state, poseStack, buffers, light);
    }
    *///?}

    //? if <1.21.2 {
    /*@Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        MineEntityState state = new MineEntityState();
        read(entity, state, partialTick);
        this.model.show(state);
        poseStack.pushPose();
        pose(poseStack, state.yaw);
        draw(this.model, this.texture, poseStack, buffers, light);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffers, light);
    }

    @Override
    public Identifier getTextureLocation(T entity) {
        return this.texture;
    }
    *///?}

    //? if >=1.21 && <1.21.2 {
    /*private static void draw(net.minecraft.client.model.Model model, Identifier texture, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        model.renderToBuffer(poseStack, buffers.getBuffer(model.renderType(texture)), light,
                OverlayTexture.NO_OVERLAY, -1);
    }
    *///?} else if <1.21 {
    /*private static void draw(net.minecraft.client.model.Model model, Identifier texture, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        model.renderToBuffer(poseStack, buffers.getBuffer(model.renderType(texture)), light,
                OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F);
    }
    *///?}
}
