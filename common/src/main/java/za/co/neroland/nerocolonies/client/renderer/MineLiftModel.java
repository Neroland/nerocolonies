package za.co.neroland.nerocolonies.client.renderer;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * The cage of a Deep Mine: a plank floor and roof on four posts, a bench on each side, open at the front and the
 * back. The ground is at 24. {@code tools/gen_textures.py} paints the sheet from the same cube list.
 */
public class MineLiftModel extends MineEntityModel {

    /** Where the ropes are tied, in pixels above the floor. */
    private static final float YOKE = 48.0F;

    private final ModelPart ropes;

    public MineLiftModel() {
        this(createBodyLayer().bakeRoot());
    }

    private MineLiftModel(ModelPart root) {
        super(root);
        this.ropes = root.getChild("ropes");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("cage", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-18F, 22F, -18F, 36F, 2F, 36F)
                .texOffs(0, 40).addBox(-18F, -16F, -18F, 36F, 2F, 36F)
                // Posts.
                .texOffs(240, 0).addBox(-18F, -14F, -18F, 2F, 36F, 2F)
                .texOffs(240, 0).addBox(16F, -14F, -18F, 2F, 36F, 2F)
                .texOffs(240, 0).addBox(-18F, -14F, 16F, 2F, 36F, 2F)
                .texOffs(240, 0).addBox(16F, -14F, 16F, 2F, 36F, 2F)
                // Rails under the roof and at the sides.
                .texOffs(146, 22).addBox(-16F, -14F, -18F, 32F, 2F, 2F)
                .texOffs(146, 22).addBox(-16F, -14F, 16F, 32F, 2F, 2F)
                .texOffs(68, 80).addBox(-18F, -14F, -16F, 2F, 2F, 32F)
                .texOffs(68, 80).addBox(16F, -14F, -16F, 2F, 2F, 32F)
                .texOffs(138, 80).addBox(-17.5F, 7F, -16F, 1F, 2F, 32F)
                .texOffs(138, 80).addBox(16.5F, 7F, -16F, 1F, 2F, 32F)
                .texOffs(0, 80).addBox(-17.5F, 14F, -16F, 1F, 8F, 32F)
                .texOffs(0, 80).addBox(16.5F, 14F, -16F, 1F, 8F, 32F)
                // Benches.
                .texOffs(146, 28).addBox(-16.5F, 14F, -14F, 7F, 2F, 28F)
                .texOffs(146, 28).addBox(9.5F, 14F, -14F, 7F, 2F, 28F)
                // Shoes that run along the wall.
                .texOffs(206, 8).addBox(-19.5F, -11F, -2F, 2F, 6F, 4F)
                .texOffs(206, 8).addBox(17.5F, -11F, -2F, 2F, 6F, 4F)
                // The yoke and its wheel, and the lantern.
                .texOffs(146, 0).addBox(-18F, -19F, -1.5F, 36F, 3F, 3F)
                .texOffs(146, 8).addBox(-1F, -24F, -3F, 2F, 6F, 6F)
                .texOffs(164, 8).addBox(-2F, -12F, -2F, 4F, 5F, 4F)
                .texOffs(182, 8).addBox(-1F, -14F, -1F, 2F, 2F, 2F),
                PartPose.ZERO);
        root.addOrReplaceChild("ropes", CubeListBuilder.create()
                .texOffs(192, 8).addBox(-0.5F, -16F, -3F, 1F, 16F, 1F)
                .texOffs(192, 8).addBox(-0.5F, -16F, 2F, 1F, 16F, 1F),
                PartPose.offset(0F, 24F - YOKE + 3F, 0F));
        return LayerDefinition.create(mesh, 256, 128);
    }

    @Override
    void show(MineEntityState state) {
        this.ropes.yScale = Math.max(0.1F, state.rope - (YOKE - 3F) / 16.0F);
    }
}
