package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.model.EntityModel;
//?}
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import za.co.neroland.nerocolonies.colony.machines.MachineRules;

/**
 * A metal label on a ring, with a cog on both sides and a light on top. The ground is at 24.
 * {@code tools/gen_textures.py} paints the sheet from the same cube list.
 */
//? if >=1.21.2 {
public class MachineTagModel extends EntityModel<MachineTagState> {
//?} else {
/*public class MachineTagModel extends net.minecraft.client.model.HierarchicalModel<
        za.co.neroland.nerocolonies.entity.MachineTagEntity> {

    private final ModelPart root;
*///?}

    private final ModelPart[] lights = new ModelPart[MachineRules.Light.values().length];

    public MachineTagModel() {
        this(createBodyLayer().bakeRoot());
    }

    private MachineTagModel(ModelPart root) {
        //? if >=1.21.2 {
        super(root);
        //?} else {
        /*this.root = root;
        *///?}
        for (int i = 0; i < this.lights.length; i++) {
            this.lights[i] = root.getChild("light_" + i);
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("label", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4F, 12F, -0.5F, 8F, 8F, 1F)
                .texOffs(0, 10).addBox(-3F, 11F, -0.5F, 6F, 1F, 1F)
                // The cog stands out a little on both sides.
                .texOffs(20, 0).addBox(-2F, 14F, -1F, 4F, 4F, 2F)
                .texOffs(32, 0).addBox(-1F, 13F, -0.9F, 2F, 6F, 1.8F)
                .texOffs(20, 8).addBox(-3F, 15F, -0.9F, 6F, 2F, 1.8F)
                // The ring it hangs from.
                .texOffs(0, 14).addBox(-1.5F, 7F, -0.5F, 3F, 1F, 1F)
                .texOffs(10, 14).addBox(-2.5F, 8F, -0.5F, 1F, 2F, 1F)
                .texOffs(10, 14).addBox(1.5F, 8F, -0.5F, 1F, 2F, 1F)
                .texOffs(0, 14).addBox(-1.5F, 10F, -0.5F, 3F, 1F, 1F),
                PartPose.ZERO);
        for (int i = 0; i < MachineRules.Light.values().length; i++) {
            root.addOrReplaceChild("light_" + i, CubeListBuilder.create()
                    .texOffs(8 * i, 20).addBox(1.5F, 17.5F, -1F, 2F, 2F, 2F), PartPose.ZERO);
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    //? if >=1.21.2 {
    @Override
    public void setupAnim(MachineTagState state) {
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
    public void setupAnim(za.co.neroland.nerocolonies.entity.MachineTagEntity entity, float limbSwing,
            float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }
    *///?}

    void show(MachineTagState state) {
        for (int i = 0; i < this.lights.length; i++) {
            this.lights[i].visible = i == state.light.ordinal();
        }
    }
}
