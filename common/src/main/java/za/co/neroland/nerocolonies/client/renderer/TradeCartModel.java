package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.model.EntityModel;
//?}
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * The colony handcart, and the backpack an expedition party carries, on one sheet; only one of the
 * two shows. The front is towards -Z and the ground is at 24. {@code tools/gen_textures.py} paints
 * the sheet from the same cube list.
 */
//? if >=1.21.2 {
public class TradeCartModel extends EntityModel<TradeCartState> {
//?} else {
/*public class TradeCartModel extends net.minecraft.client.model.HierarchicalModel<
        za.co.neroland.nerocolonies.entity.TradeCartEntity> {

    private final ModelPart root;
*///?}

    /** In blocks. */
    static final float WHEEL_RADIUS = 6.0F / 16.0F;

    private final ModelPart cart;
    private final ModelPart leftWheel;
    private final ModelPart rightWheel;
    private final ModelPart[] loads = new ModelPart[3];
    private final ModelPart backpack;
    private final ModelPart extraGear;

    public TradeCartModel() {
        this(createBodyLayer().bakeRoot());
    }

    private TradeCartModel(ModelPart root) {
        //? if >=1.21.2 {
        super(root);
        //?} else {
        /*this.root = root;
        *///?}
        this.cart = root.getChild("cart");
        this.leftWheel = this.cart.getChild("left_wheel");
        this.rightWheel = this.cart.getChild("right_wheel");
        for (int i = 0; i < this.loads.length; i++) {
            this.loads[i] = this.cart.getChild("load_" + (i + 1));
        }
        this.backpack = root.getChild("backpack");
        this.extraGear = this.backpack.getChild("extra_gear");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition cart = root.addOrReplaceChild("cart", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-7F, 14F, -9F, 14F, 2F, 20F)
                .texOffs(0, 22).addBox(-8F, 9F, -9F, 1F, 6F, 20F)
                .texOffs(0, 22).mirror().addBox(7F, 9F, -9F, 1F, 6F, 20F).mirror(false)
                .texOffs(70, 0).addBox(-7F, 10F, 10F, 14F, 4F, 1F)
                .texOffs(70, 0).addBox(-7F, 10F, -9F, 14F, 4F, 1F)
                // Axle and springs.
                .texOffs(70, 6).addBox(-9F, 17.5F, 0.5F, 18F, 1F, 1F)
                .texOffs(70, 9).addBox(-6F, 16F, 0F, 1F, 2F, 2F)
                .texOffs(70, 9).addBox(5F, 16F, 0F, 1F, 2F, 2F)
                .texOffs(80, 9).addBox(-6F, 16F, 9F, 1F, 5F, 1F)
                .texOffs(80, 9).addBox(5F, 16F, 9F, 1F, 5F, 1F)
                // The lantern on the left front corner, the pennant on the right rear one.
                .texOffs(110, 0).addBox(7F, 1F, -9F, 1F, 8F, 1F)
                .texOffs(114, 0).addBox(6F, -2F, -10F, 3F, 3F, 3F)
                .texOffs(110, 10).addBox(-8F, -7F, 10F, 1F, 16F, 1F)
                .texOffs(100, 28).addBox(-7.5F, -7F, 11F, 0F, 5F, 9F),
                PartPose.ZERO);
        cart.addOrReplaceChild("shafts", CubeListBuilder.create()
                .texOffs(44, 22).addBox(-6F, -1F, -20F, 1F, 1F, 20F)
                .texOffs(44, 22).addBox(5F, -1F, -20F, 1F, 1F, 20F)
                .texOffs(70, 15).addBox(-5F, -1F, -20F, 10F, 1F, 1F),
                PartPose.offsetAndRotation(0F, 16F, -9F, -0.17F, 0F, 0F));
        cart.addOrReplaceChild("left_wheel", wheel(), PartPose.offset(9.5F, 18F, 1F));
        cart.addOrReplaceChild("right_wheel", wheel(), PartPose.offset(-9.5F, 18F, 1F));

        cart.addOrReplaceChild("load_1", CubeListBuilder.create()
                .texOffs(0, 70).addBox(-6F, 6F, 1F, 9F, 8F, 8F)
                .texOffs(96, 70).addBox(3F, 9F, 4F, 4F, 5F, 5F),
                PartPose.ZERO);
        cart.addOrReplaceChild("load_2", CubeListBuilder.create()
                .texOffs(34, 70).addBox(-5F, 7F, -8F, 11F, 7F, 8F),
                PartPose.ZERO);
        cart.addOrReplaceChild("load_3", CubeListBuilder.create()
                .texOffs(0, 90).addBox(-4F, 0F, 2F, 7F, 6F, 6F)
                .texOffs(96, 70).addBox(1F, 2F, -7F, 4F, 5F, 5F)
                .texOffs(26, 90).addBox(-4F, 4F, -7F, 4F, 3F, 6F),
                PartPose.ZERO);

        // In a walker's own space: over the suit pack, which it covers.
        PartDefinition backpack = root.addOrReplaceChild("backpack", CubeListBuilder.create()
                .texOffs(48, 90).addBox(-4.5F, -1F, 2F, 9F, 12F, 5F, new CubeDeformation(0.1F))
                .texOffs(76, 90).addBox(-5.5F, -4.2F, 3F, 11F, 3F, 3F)
                .texOffs(76, 97).addBox(-3F, 4F, 7F, 6F, 5F, 2F),
                PartPose.ZERO);
        backpack.addOrReplaceChild("extra_gear", CubeListBuilder.create()
                .texOffs(94, 97).addBox(4.6F, 3F, 3F, 2F, 6F, 2F)
                .texOffs(104, 90).addBox(-7.4F, 2F, 3F, 3F, 5F, 3F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 128);
    }

    /** A round wheel out of three boxes; the slightly thinner one fills the corners of the other two. */
    private static CubeListBuilder wheel() {
        return CubeListBuilder.create()
                .texOffs(0, 48).addBox(-1F, -3F, -6F, 2F, 6F, 12F)
                .texOffs(28, 48).addBox(-1F, -6F, -3F, 2F, 12F, 6F)
                .texOffs(44, 48).addBox(-1F, -5F, -5F, 2F, 10F, 10F, new CubeDeformation(-0.1F))
                .texOffs(68, 48).addBox(-1.5F, -1F, -1F, 3F, 2F, 2F);
    }

    //? if >=1.21.2 {
    @Override
    public void setupAnim(TradeCartState state) {
        super.setupAnim(state);
        show(state);
    }
    //?} else {
    /*@Override
    public ModelPart root() {
        return this.root;
    }

    // The renderer calls show(..) itself.
    @Override
    public void setupAnim(za.co.neroland.nerocolonies.entity.TradeCartEntity entity, float limbSwing,
            float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }
    *///?}

    void show(TradeCartState state) {
        this.cart.visible = !state.backpack;
        this.backpack.visible = state.backpack;
        this.extraGear.visible = state.load > 0;
        for (int i = 0; i < this.loads.length; i++) {
            this.loads[i].visible = i < state.load;
        }
        this.leftWheel.xRot = state.wheelTurn;
        this.rightWheel.xRot = state.wheelTurn;
    }
}
