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
 * The colony's tram car: open sides, four benches and the same face at both ends, because it never turns round. The
 * front is towards -Z and the rails are at 24. {@code tools/gen_textures.py} paints the sheet from the same cube list.
 */
//? if >=1.21.2 {
public class TramModel extends EntityModel<TramState> {
//?} else {
/*public class TramModel extends net.minecraft.client.model.HierarchicalModel<
        za.co.neroland.nerocolonies.entity.TramEntity> {

    private final ModelPart root;
*///?}

    /** In blocks. */
    static final float WHEEL_RADIUS = 3.0F / 16.0F;

    private final ModelPart[] axles = new ModelPart[2];

    public TramModel() {
        this(createBodyLayer().bakeRoot());
    }

    private TramModel(ModelPart root) {
        //? if >=1.21.2 {
        super(root);
        //?} else {
        /*this.root = root;
        *///?}
        this.axles[0] = root.getChild("axle_1");
        this.axles[1] = root.getChild("axle_2");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-11F, 17F, -30F, 22F, 2F, 60F)          // floor
                .texOffs(0, 64).addBox(-3F, 19F, -25F, 6F, 2F, 50F)           // frame
                // Side panels: a long one in the middle, short ones at the ends, doorways between them.
                .texOffs(0, 120).addBox(10F, 9F, -9F, 1F, 8F, 18F)
                .texOffs(0, 120).addBox(-11F, 9F, -9F, 1F, 8F, 18F)
                .texOffs(40, 120).addBox(10F, 9F, 20F, 1F, 8F, 10F)
                .texOffs(40, 120).addBox(-11F, 9F, 20F, 1F, 8F, 10F)
                .texOffs(40, 120).addBox(10F, 9F, -30F, 1F, 8F, 10F)
                .texOffs(40, 120).addBox(-11F, 9F, -30F, 1F, 8F, 10F)
                // Posts from the panels to the roof.
                .texOffs(64, 120).addBox(9.5F, -9F, -8F, 1F, 18F, 1F)
                .texOffs(64, 120).addBox(-10.5F, -9F, -8F, 1F, 18F, 1F)
                .texOffs(64, 120).addBox(9.5F, -9F, 7F, 1F, 18F, 1F)
                .texOffs(64, 120).addBox(-10.5F, -9F, 7F, 1F, 18F, 1F)
                // The roof, its raised middle and the lamps under it.
                .texOffs(0, 148).addBox(-12F, -11F, -32F, 24F, 2F, 64F)
                .texOffs(120, 64).addBox(-7F, -13F, -25F, 14F, 2F, 50F)
                .texOffs(72, 120).addBox(-1F, -9F, -21F, 2F, 1F, 12F)
                .texOffs(72, 120).addBox(-1F, -9F, 9F, 2F, 1F, 12F)
                // The benches: back to back in the middle, one at either end.
                .texOffs(100, 120).addBox(-10F, 13F, -8F, 20F, 4F, 16F)
                .texOffs(172, 120).addBox(-10F, 3F, -1F, 20F, 10F, 2F)
                .texOffs(172, 134).addBox(-10F, 13F, 22F, 20F, 4F, 8F)
                .texOffs(172, 134).addBox(-10F, 13F, -30F, 20F, 4F, 8F),
                PartPose.ZERO);
        root.addOrReplaceChild("front", end(), PartPose.ZERO);
        root.addOrReplaceChild("back", end(), PartPose.rotation(0F, (float) Math.PI, 0F));
        root.addOrReplaceChild("axle_1", axle(), PartPose.offset(0F, 21F, -20.8F));
        root.addOrReplaceChild("axle_2", axle(), PartPose.offset(0F, 21F, 20.8F));
        return LayerDefinition.create(mesh, 256, 256);
    }

    /** One end: the apron, the window frame, the lamp, the sign on the roof and the bumper. */
    private static CubeListBuilder end() {
        return CubeListBuilder.create()
                .texOffs(0, 216).addBox(-11F, 5F, -31F, 22F, 12F, 1F)
                .texOffs(48, 216).addBox(-11F, -9F, -31F, 22F, 14F, 1F)
                .texOffs(96, 216).addBox(-2.5F, 7F, -32F, 5F, 5F, 1F)
                .texOffs(110, 216).addBox(-7F, -14F, -31F, 14F, 3F, 2F, new CubeDeformation(0.05F))
                .texOffs(144, 216).addBox(-8F, 18F, -32F, 16F, 2F, 2F);
    }

    private static CubeListBuilder axle() {
        return CubeListBuilder.create()
                .texOffs(184, 216).addBox(4F, -3F, -2F, 2F, 6F, 4F)
                .texOffs(184, 216).addBox(-6F, -3F, -2F, 2F, 6F, 4F)
                .texOffs(198, 216).addBox(4F, -2F, -3F, 2F, 4F, 6F, new CubeDeformation(-0.02F))
                .texOffs(198, 216).addBox(-6F, -2F, -3F, 2F, 4F, 6F, new CubeDeformation(-0.02F))
                .texOffs(184, 228).addBox(-4F, -0.5F, -0.5F, 8F, 1F, 1F);
    }

    //? if >=1.21.2 {
    @Override
    public void setupAnim(TramState state) {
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
    public void setupAnim(za.co.neroland.nerocolonies.entity.TramEntity entity, float limbSwing,
            float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }
    *///?}

    void show(TramState state) {
        for (ModelPart axle : this.axles) {
            axle.xRot = state.wheelTurn;
        }
    }
}
