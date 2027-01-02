package za.co.neroland.nerocolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
//?}
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/** The handcart behind a Porter who uses one (since 2.0.0). A picture only: the goods are in the Porter's hands. */
//? if >=1.21.2 {
class HandcartLayer extends RenderLayer<ArmedEntityRenderState, ColonistModel> {
//?} else {
/*class HandcartLayer extends RenderLayer<Mob, ColonistModel> {
*///?}

    private static final Identifier CART = Identifier.fromNamespaceAndPath(
            NeroColoniesCommon.MOD_ID, "textures/entity/trade_cart.png");
    /** From the middle of the Porter to the middle of the cart: the grips end up in its hands. */
    private static final float BEHIND = 27.0F / 16.0F;

    private final TradeCartModel model = new TradeCartModel();

    //? if >=1.21.2 {
    HandcartLayer(RenderLayerParent<ArmedEntityRenderState, ColonistModel> parent) {
        super(parent);
    }
    //?} else {
    /*HandcartLayer(RenderLayerParent<Mob, ColonistModel> parent) {
        super(parent);
    }
    *///?}

    static boolean pulls(Mob entity) {
        if (entity instanceof za.co.neroland.nerocolonies.entity.VisitorEntity visitor) {
            return visitor.cart() && !visitor.isPassenger();
        }
        return entity instanceof ColonistEntity neran && neran.handcart() && !neran.isPassenger() && !neran.isSleeping();
    }

    //? if >=1.21.9 {
    @Override
    public void submit(PoseStack poseStack, net.minecraft.client.renderer.SubmitNodeCollector collector, int light,
            ArmedEntityRenderState state, float yRot, float xRot) {
        if (!(state instanceof NeranState neran) || neran.cart == null || state.isInvisible) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.0F, BEHIND);
        //? if >=26.3 {
        collector.order(0).submitModel(this.model, neran.cart, poseStack, this.model.renderType(CART), light,
                OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
        //?} else {
        /*collector.order(0).submitModel(this.model, neran.cart, poseStack, this.model.renderType(CART), light,
                OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor, null);
        *///?}
        poseStack.popPose();
    }
    //?} else if >=1.21.2 {
    /*@Override
    public void render(PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
            ArmedEntityRenderState state, float yRot, float xRot) {
        if (!(state instanceof NeranState neran) || neran.cart == null || state.isInvisible) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.0F, BEHIND);
        this.model.setupAnim(neran.cart);
        this.model.renderToBuffer(poseStack, buffers.getBuffer(this.model.renderType(CART)), light,
                OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }
    *///?} else {
    /*@Override
    public void render(PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
            Mob entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw,
            float headPitch) {
        if (!pulls(entity) || entity.isInvisible()) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.0F, BEHIND);
        this.model.show(NeranState.cart(limbSwing));
        TradeCartRenderer.draw(this.model, CART, poseStack, buffers, light);
        poseStack.popPose();
    }
    *///?}
}
