package za.co.neroland.nerocolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.entity.MachineTagEntity;

/** Draws the tag over a tagged machine, turning and bobbing slowly. Since 1.14.0. */
//? if >=1.21.2 {
public class MachineTagRenderer extends EntityRenderer<MachineTagEntity, MachineTagState> {
//?} else {
/*public class MachineTagRenderer extends EntityRenderer<MachineTagEntity> {
*///?}

    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            NeroColoniesCommon.MOD_ID, "textures/entity/machine_tag.png");

    private final MachineTagModel model = new MachineTagModel();

    public MachineTagRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    private static void pose(PoseStack poseStack, float age) {
        poseStack.translate(0.0F, Mth.sin(age * 0.08F) * 0.05F, 0.0F);
        //? if >=26.3 {
        poseStack.rotate(Axis.YP.rotationDegrees(age * 2.5F));
        //?} else {
        /*poseStack.mulPose(Axis.YP.rotationDegrees(age * 2.5F));
        *///?}
        poseStack.scale(-0.8F, -0.8F, 0.8F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
    }

    //? if >=1.21.2 {
    @Override
    public MachineTagState createRenderState() {
        return new MachineTagState();
    }

    @Override
    public void extractRenderState(MachineTagEntity entity, MachineTagState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        MachineTagState.read(entity, state, partialTick);
    }
    //?}

    //? if >=1.21.9 {
    @Override
    public void submit(MachineTagState state, PoseStack poseStack,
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
            MachineTagState state, PoseStack poseStack, net.minecraft.client.renderer.SubmitNodeCollector collector) {
        // Always the long form: since 1.21.9 the last whole number of the short ones is the outline
        // colour, not the tint.
        //? if >=26.3 {
        collector.order(0).submitModel(model, modelState, poseStack, model.renderType(texture),
                state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
        //?} else {
        /*collector.order(0).submitModel(model, modelState, poseStack, model.renderType(texture),
                state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor, null);
        *///?}
    }
    //?}

    //? if >=1.21.2 && <1.21.9 {
    /*@Override
    public void render(MachineTagState state, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        this.model.setupAnim(state);
        poseStack.pushPose();
        pose(poseStack, state.age);
        this.model.renderToBuffer(poseStack, buffers.getBuffer(this.model.renderType(TEXTURE)), light,
                OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
        super.render(state, poseStack, buffers, light);
    }
    *///?}

    //? if <1.21.2 {
    /*@Override
    public void render(MachineTagEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        MachineTagState state = new MachineTagState();
        MachineTagState.read(entity, state, partialTick);
        this.model.show(state);
        poseStack.pushPose();
        pose(poseStack, state.age);
        draw(this.model, TEXTURE, poseStack, buffers, light);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffers, light);
    }

    @Override
    public Identifier getTextureLocation(MachineTagEntity entity) {
        return TEXTURE;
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
