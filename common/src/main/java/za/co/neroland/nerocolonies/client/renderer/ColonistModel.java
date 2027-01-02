package za.co.neroland.nerocolonies.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
//?}
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The Neran's model: a suited biped in cube geometry.
 *
 * <p>Programmer art, and one model for every Neran. What tells trades apart is the tool in the hand
 * (drawn by the vanilla held-item layer through {@link ArmedModel}) and the status symbol by the
 * name, not a different body.
 *
 * <p>Animation is the vanilla walk cycle plus a tool swing: arms and legs swing in opposition from
 * {@code walkAnimationPos}, the head tracks {@code yRot}/{@code xRot}, and the working arm chops down
 * with the swing animation when the server swings the Neran's hand.
 */
//? if >=1.21.9 {
public class ColonistModel extends EntityModel<ArmedEntityRenderState> implements ArmedModel<ArmedEntityRenderState> {
//?} else if >=1.21.2 {
/*public class ColonistModel extends EntityModel<ArmedEntityRenderState> implements ArmedModel {
*///?} else {
/*public class ColonistModel extends net.minecraft.client.model.HierarchicalModel<net.minecraft.world.entity.Mob>
        implements ArmedModel {

    // 1.21.1 has no render states: the model is driven by the entity and walks its own root.
    private final ModelPart root;
*///?}

    private static final float CHAIR_DROP = 9.5F;
    private static final float LIMB_SWING = 1.0F;
    private static final float TOOL_SWING = 1.6F;

    private final ModelPart head;
    private final ModelPart leftArm;
    private final ModelPart rightArm;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;

    @SuppressWarnings("this-escape") // idiomatic Minecraft constructor wiring
    public ColonistModel(ModelPart root) {
        //? if >=1.21.2 {
        super(root);
        //?} else {
        /*this.root = root;
        *///?}
        this.head = root.getChild("head");
        this.leftArm = root.getChild("left_arm");
        this.rightArm = root.getChild("right_arm");
        this.leftLeg = root.getChild("left_leg");
        this.rightLeg = root.getChild("right_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 0).addBox(-4F, -8F, -4F, 8F, 8F, 8F),
                PartPose.offset(0F, 0F, 0F));
        root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(16, 16).addBox(-4F, 0F, -2F, 8F, 12F, 4F),
                PartPose.offset(0F, 0F, 0F));
        // The suit backpack: the one silhouette cue that says "this is a Neran, not a villager".
        root.addOrReplaceChild("pack",
                CubeListBuilder.create().texOffs(0, 32).addBox(-3F, 1F, 2F, 6F, 8F, 3F),
                PartPose.offset(0F, 0F, 0F));
        root.addOrReplaceChild("right_arm",
                CubeListBuilder.create().texOffs(40, 16).addBox(-3F, -2F, -2F, 4F, 12F, 4F),
                PartPose.offset(-5F, 2F, 0F));
        root.addOrReplaceChild("left_arm",
                CubeListBuilder.create().texOffs(40, 16).addBox(-1F, -2F, -2F, 4F, 12F, 4F),
                PartPose.offset(5F, 2F, 0F));
        root.addOrReplaceChild("right_leg",
                CubeListBuilder.create().texOffs(0, 16).addBox(-2F, 0F, -2F, 4F, 12F, 4F),
                PartPose.offset(-2F, 12F, 0F));
        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create().texOffs(0, 16).addBox(-2F, 0F, -2F, 4F, 12F, 4F),
                PartPose.offset(2F, 12F, 0F));

        return LayerDefinition.create(mesh, 64, 64);
    }

    //? if >=1.21.2 {
    @Override
    public void setupAnim(ArmedEntityRenderState state) {
        super.setupAnim(state);
        this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
        this.head.xRot = state.xRot * Mth.DEG_TO_RAD;

        float walkPos = state.walkAnimationPos;
        float walkSpeed = Math.min(1.0F, state.walkAnimationSpeed);
    //?} else {
    /*@Override
    public net.minecraft.client.model.geom.ModelPart root() {
        return this.root;
    }

    @Override
    public void setupAnim(net.minecraft.world.entity.Mob entity, float limbSwing, float limbSwingAmount,
            float ageInTicks, float netHeadYaw, float headPitch) {
        this.root().getAllParts().forEach(ModelPart::resetPose);
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;

        float walkPos = limbSwing;
        float walkSpeed = Math.min(1.0F, limbSwingAmount);
    *///?}
        float swing = Mth.cos(walkPos * 0.6662F) * LIMB_SWING * walkSpeed;
        this.rightLeg.xRot = swing;
        this.leftLeg.xRot = -swing;
        this.rightArm.xRot = -swing * 0.8F;
        this.leftArm.xRot = swing * 0.8F;
        //? if >=1.21.2 {
        boolean sitting = state instanceof NeranState neran && neran.sitting;
        boolean chair = state instanceof NeranState pupil && pupil.chair;
        boolean pulling = state instanceof NeranState porter && porter.cart != null;
        //?} else {
        /*boolean chair = NeranState.onChair(entity);
        boolean sitting = chair || entity.isPassenger();
        boolean pulling = HandcartLayer.pulls(entity);
        *///?}
        this.rightLeg.yRot = sitting ? 0.16F : 0.0F;
        this.leftLeg.yRot = sitting ? -0.16F : 0.0F;
        this.root.y += chair ? CHAIR_DROP : 0.0F;
        if (sitting) {
            this.rightLeg.xRot = -1.4F;
            this.leftLeg.xRot = -1.4F;
            this.rightArm.xRot = -0.6F;
            this.leftArm.xRot = -0.6F;
        } else if (pulling) {
            // Both hands on the shafts of the handcart behind it.
            this.rightArm.xRot = 0.5F;
            this.leftArm.xRot = 0.5F;
        }

        // 26.3 replaced attackTime/attackArm with a swing description and its animation progress.
        //? if >=26.3 {
        if (state.swingAnimation > 0.0F && state.currentSwing != null) {
            float chop = Mth.sin(state.swingAnimation * Mth.PI) * TOOL_SWING;
            arm(state.currentSwing.hand().asArm(state.mainArm)).xRot -= chop;
        }
        //?} else if >=26.1 {
        /*if (state.attackTime > 0.0F) {
            float chop = Mth.sin(state.attackTime * Mth.PI) * TOOL_SWING;
            arm(state.attackArm).xRot -= chop;
        }
        *///?} else if >=1.21.11 {
        /*if (state.attackTime > 0.0F) {
            float chop = Mth.sin(state.attackTime * Mth.PI) * TOOL_SWING;
            arm(state.mainArm).xRot -= chop;
        }
        *///?} else if >=1.21.2 {
        /*// 1.21.2 - 1.21.10 carry no swing progress in the armed render state, so the tool chop is not drawn.
        *///?} else {
        /*float attack = entity.getAttackAnim(ageInTicks - entity.tickCount);
        if (attack > 0.0F) {
            float chop = Mth.sin(attack * Mth.PI) * TOOL_SWING;
            arm(entity.getMainArm()).xRot -= chop;
        }
        *///?}
    }

    private ModelPart arm(HumanoidArm arm) {
        return arm == HumanoidArm.LEFT ? this.leftArm : this.rightArm;
    }

    @Override
    //? if >=1.21.9 {
    public void translateToHand(ArmedEntityRenderState state, HumanoidArm arm, PoseStack poseStack) {
    //?} else {
    /*public void translateToHand(HumanoidArm arm, PoseStack poseStack) {
    *///?}
        this.root().translateAndRotate(poseStack);
        arm(arm).translateAndRotate(poseStack);
    }
}
