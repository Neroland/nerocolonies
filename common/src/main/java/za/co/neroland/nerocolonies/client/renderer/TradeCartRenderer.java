package za.co.neroland.nerocolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.entity.TradeCartEntity;

/** Draws a caravan with its handcart, or an expedition party with its packs. */
//? if >=1.21.2 {
public class TradeCartRenderer extends EntityRenderer<TradeCartEntity, TradeCartState> {
//?} else {
/*public class TradeCartRenderer extends EntityRenderer<TradeCartEntity> {
*///?}

    private static final Identifier CART = Identifier.fromNamespaceAndPath(
            NeroColoniesCommon.MOD_ID, "textures/entity/trade_cart.png");
    private static final Identifier WALKER = Identifier.fromNamespaceAndPath(
            NeroColoniesCommon.MOD_ID, "textures/entity/colonist.png");

    /** How far the last of the file may be from the cart, in blocks. */
    private static final double REACH = 7.0D;

    private final TradeCartModel cart = new TradeCartModel();
    private final TradeWalkerModel walker = new TradeWalkerModel();

    public TradeCartRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.6F;
    }

    /** From the world into a model's own space, which looks along -Z with y down and the ground at 24. */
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
    protected AABB getBoundingBoxForCulling(TradeCartEntity entity, float partialTick) {
        return super.getBoundingBoxForCulling(entity, partialTick).inflate(REACH, 2.0D, REACH);
    }
    //?} else if >=1.21.2 {
    /*@Override
    protected AABB getBoundingBoxForCulling(TradeCartEntity entity) {
        return super.getBoundingBoxForCulling(entity).inflate(REACH, 2.0D, REACH);
    }
    *///?} else {
    /*@Override
    public boolean shouldRender(TradeCartEntity entity, net.minecraft.client.renderer.culling.Frustum frustum,
            double cameraX, double cameraY, double cameraZ) {
        AABB box = entity.getBoundingBox().inflate(REACH, 2.0D, REACH);
        return entity.shouldRender(cameraX, cameraY, cameraZ) && frustum.isVisible(box);
    }
    *///?}

    //? if >=1.21.2 {
    @Override
    public TradeCartState createRenderState() {
        return new TradeCartState();
    }

    @Override
    public void extractRenderState(TradeCartEntity entity, TradeCartState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        TradeCartState.read(entity, state, partialTick, state.x, state.y, state.z);
    }
    //?}

    //? if >=1.21.9 {
    @Override
    public void submit(TradeCartState state, PoseStack poseStack,
            net.minecraft.client.renderer.SubmitNodeCollector collector,
            //? if >=26.1 {
            net.minecraft.client.renderer.state.level.CameraRenderState camera) {
            //?} else {
            /*net.minecraft.client.renderer.state.CameraRenderState camera) {
            *///?}
        if (!state.backpack) {
            poseStack.pushPose();
            pose(poseStack, state.yaw);
            draw(this.cart, state, CART, state, poseStack, collector);
            poseStack.popPose();
        }
        for (int i = 0; i < state.walkers; i++) {
            TradeWalkerState person = state.file[i];
            poseStack.pushPose();
            poseStack.translate(person.offsetX, person.offsetY, person.offsetZ);
            pose(poseStack, person.yaw);
            draw(this.walker, person, WALKER, state, poseStack, collector);
            if (state.backpack) {
                draw(this.cart, state, CART, state, poseStack, collector);
            }
            poseStack.popPose();
        }
        super.submit(state, poseStack, collector, camera);
    }

    private static <S> void draw(net.minecraft.client.model.Model<S> model, S modelState, Identifier texture,
            TradeCartState state, PoseStack poseStack, net.minecraft.client.renderer.SubmitNodeCollector collector) {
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
    public void render(TradeCartState state, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        this.cart.setupAnim(state);
        if (!state.backpack) {
            poseStack.pushPose();
            pose(poseStack, state.yaw);
            this.cart.renderToBuffer(poseStack, buffers.getBuffer(this.cart.renderType(CART)), light,
                    OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
        for (int i = 0; i < state.walkers; i++) {
            TradeWalkerState person = state.file[i];
            poseStack.pushPose();
            poseStack.translate(person.offsetX, person.offsetY, person.offsetZ);
            pose(poseStack, person.yaw);
            this.walker.setupAnim(person);
            this.walker.renderToBuffer(poseStack, buffers.getBuffer(this.walker.renderType(WALKER)), light,
                    OverlayTexture.NO_OVERLAY);
            if (state.backpack) {
                this.cart.renderToBuffer(poseStack, buffers.getBuffer(this.cart.renderType(CART)), light,
                        OverlayTexture.NO_OVERLAY);
            }
            poseStack.popPose();
        }
        super.render(state, poseStack, buffers, light);
    }
    *///?}

    //? if <1.21.2 {
    /*@Override
    public void render(TradeCartEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        TradeCartState state = new TradeCartState();
        TradeCartState.read(entity, state, partialTick, net.minecraft.util.Mth.lerp(partialTick, entity.xOld, entity.getX()),
                net.minecraft.util.Mth.lerp(partialTick, entity.yOld, entity.getY()), net.minecraft.util.Mth.lerp(partialTick, entity.zOld, entity.getZ()));
        this.cart.show(state);
        if (!state.backpack) {
            poseStack.pushPose();
            pose(poseStack, state.yaw);
            draw(this.cart, CART, poseStack, buffers, light);
            poseStack.popPose();
        }
        for (int i = 0; i < state.walkers; i++) {
            TradeWalkerState person = state.file[i];
            poseStack.pushPose();
            poseStack.translate(person.offsetX, person.offsetY, person.offsetZ);
            pose(poseStack, person.yaw);
            this.walker.walk(person);
            draw(this.walker, WALKER, poseStack, buffers, light);
            if (state.backpack) {
                draw(this.cart, CART, poseStack, buffers, light);
            }
            poseStack.popPose();
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffers, light);
    }

    @Override
    public Identifier getTextureLocation(TradeCartEntity entity) {
        return CART;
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
