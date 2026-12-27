package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.model.EntityModel;
//?}
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * A Neran on the road: the body of {@link ColonistModel} with a walk of its own, driven by the cart
 * it goes with instead of by a Neran entity.
 */
//? if >=1.21.2 {
public class TradeWalkerModel extends EntityModel<TradeWalkerState> {
//?} else {
/*public class TradeWalkerModel extends net.minecraft.client.model.HierarchicalModel<
        za.co.neroland.nerocolonies.entity.TradeCartEntity> {

    private final ModelPart root;
*///?}

    private final ModelPart head;
    private final ModelPart leftArm;
    private final ModelPart rightArm;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;

    public TradeWalkerModel() {
        this(ColonistModel.createBodyLayer().bakeRoot());
    }

    private TradeWalkerModel(ModelPart root) {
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

    //? if >=1.21.2 {
    @Override
    public void setupAnim(TradeWalkerState state) {
        super.setupAnim(state);
        walk(state);
    }
    //?} else {
    /*@Override
    public ModelPart root() {
        return this.root;
    }

    // The renderer calls walk(..) itself: one entity draws several people.
    @Override
    public void setupAnim(za.co.neroland.nerocolonies.entity.TradeCartEntity cart, float limbSwing,
            float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }
    *///?}

    void walk(TradeWalkerState state) {
        float swing = Mth.cos(state.walkPos * 0.6662F) * state.walkSpeed;
        this.rightLeg.xRot = swing;
        this.leftLeg.xRot = -swing;
        if (state.pulling) {
            // Hands low and a little back on the shafts, elbows out, leaning into the load.
            this.rightArm.xRot = 0.24F + swing * 0.06F;
            this.leftArm.xRot = 0.24F - swing * 0.06F;
            this.rightArm.zRot = 0.05F;
            this.leftArm.zRot = -0.05F;
            this.head.xRot = 0.12F;
        } else {
            this.rightArm.xRot = -swing * 0.8F;
            this.leftArm.xRot = swing * 0.8F;
            this.rightArm.zRot = 0.0F;
            this.leftArm.zRot = 0.0F;
            this.head.xRot = 0.0F;
        }
    }
}
