package za.co.neroland.nerocolonies.client.renderer;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * An iron tub on four small wheels, with a heap of ore in it. The front is towards -Z and the ground is at 24.
 * {@code tools/gen_textures.py} paints the sheet from the same cube list.
 */
public class OreCartModel extends MineEntityModel {

    /** In blocks. */
    static final float WHEEL_RADIUS = 2.0F / 16.0F;

    private final ModelPart load;
    private final ModelPart front;
    private final ModelPart back;

    public OreCartModel() {
        this(createBodyLayer().bakeRoot());
    }

    private OreCartModel(ModelPart root) {
        super(root);
        this.load = root.getChild("load");
        this.front = root.getChild("front_axle");
        this.back = root.getChild("back_axle");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("tub", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5F, 18F, -7F, 10F, 2F, 14F)
                .texOffs(0, 16).addBox(-7F, 9F, -8F, 1F, 9F, 16F)
                .texOffs(0, 16).mirror().addBox(6F, 9F, -8F, 1F, 9F, 16F).mirror(false)
                .texOffs(34, 16).addBox(-6F, 9F, -8F, 12F, 9F, 1F)
                .texOffs(34, 16).addBox(-6F, 9F, 7F, 12F, 9F, 1F)
                // A bar to push it with, and a buffer at each end.
                .texOffs(74, 0).addBox(-5F, 10F, 8F, 10F, 1F, 2F)
                .texOffs(74, 4).addBox(-2F, 17F, -10F, 4F, 2F, 2F)
                .texOffs(74, 4).addBox(-2F, 17F, 8F, 4F, 2F, 2F),
                PartPose.ZERO);
        root.addOrReplaceChild("load", CubeListBuilder.create()
                .texOffs(0, 42).addBox(-6F, 9F, -7F, 12F, 4F, 14F)
                .texOffs(52, 42).addBox(-4F, 7F, -5F, 8F, 2F, 9F),
                PartPose.ZERO);
        root.addOrReplaceChild("front_axle", axle(), PartPose.offset(0F, 21F, -4.5F));
        root.addOrReplaceChild("back_axle", axle(), PartPose.offset(0F, 21F, 4.5F));
        return LayerDefinition.create(mesh, 128, 64);
    }

    private static CubeListBuilder axle() {
        return CubeListBuilder.create()
                .texOffs(48, 0).addBox(-5F, -0.5F, -0.5F, 10F, 1F, 1F)
                .texOffs(48, 4).addBox(-6F, -2F, -2F, 1F, 4F, 4F)
                .texOffs(48, 4).addBox(5F, -2F, -2F, 1F, 4F, 4F);
    }

    @Override
    void show(MineEntityState state) {
        this.load.visible = state.loaded;
        this.front.xRot = state.turn;
        this.back.xRot = state.turn;
    }
}
