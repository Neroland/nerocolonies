package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.model.EntityModel;
//?}
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

/**
 * The pin over what a guide shows, and the pennant on the guide's back; both are on one sheet. The ground is at 24.
 * {@code tools/gen_textures.py} paints the sheet from the same cube list.
 */
//? if >=1.21.2 {
public class TourMarkerModel extends EntityModel<TourMarkerState> {
//?} else {
/*public class TourMarkerModel extends net.minecraft.client.model.HierarchicalModel<
        za.co.neroland.nerocolonies.entity.TourMarkerEntity> {

    private final ModelPart root;
*///?}

    static TourMarkerModel pin() {
        return new TourMarkerModel(createPinLayer().bakeRoot());
    }

    static TourMarkerModel pennant() {
        return new TourMarkerModel(createPennantLayer().bakeRoot());
    }

    private TourMarkerModel(ModelPart root) {
        //? if >=1.21.2 {
        super(root);
        //?} else {
        /*this.root = root;
        *///?}
    }

    public static LayerDefinition createPinLayer() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("pin", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.5F, 12F, -3.5F, 7F, 7F, 7F)
                .texOffs(28, 0).addBox(-2.5F, 10F, -2.5F, 5F, 2F, 5F)
                .texOffs(0, 14).addBox(-2F, 19F, -2F, 4F, 3F, 4F)
                .texOffs(16, 14).addBox(-1F, 22F, -1F, 2F, 2F, 2F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** The pole stands on the left of the back, so the cloth hangs over the shoulders. */
    public static LayerDefinition createPennantLayer() {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("pennant", CubeListBuilder.create()
                .texOffs(60, 0).addBox(-5F, -21F, 3F, 1F, 28F, 1F)
                .texOffs(0, 22).addBox(-5.5F, -23F, 2.5F, 2F, 2F, 2F)
                .texOffs(0, 26).addBox(-5.5F, 3F, 2F, 4F, 2F, 2F)
                .texOffs(28, 8).addBox(-4F, -20F, 3F, 8F, 8F, 1F)
                .texOffs(46, 8).addBox(4F, -20F, 3F, 4F, 3F, 1F)
                .texOffs(46, 8).addBox(4F, -15F, 3F, 4F, 3F, 1F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    //? if <1.21.2 {
    /*@Override
    public ModelPart root() {
        return this.root;
    }

    // Nothing on it moves by itself.
    @Override
    public void setupAnim(za.co.neroland.nerocolonies.entity.TourMarkerEntity entity, float limbSwing,
            float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }
    *///?}
}
