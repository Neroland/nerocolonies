package za.co.neroland.nerocolonies.client.renderer;

import net.minecraft.client.model.geom.ModelPart;
//? if <1.21.2 {
/*import net.minecraft.world.entity.Entity;
*///?}

/** What the models of a Deep Mine's lift and ore carts share. */
//? if >=1.21.2 {
public abstract class MineEntityModel extends net.minecraft.client.model.EntityModel<MineEntityState> {
//?} else {
/*public abstract class MineEntityModel extends net.minecraft.client.model.HierarchicalModel<Entity> {

    private final ModelPart root;
*///?}

    protected MineEntityModel(ModelPart root) {
        //? if >=1.21.2 {
        super(root);
        //?} else {
        /*this.root = root;
        *///?}
    }

    abstract void show(MineEntityState state);

    //? if >=1.21.2 {
    @Override
    public void setupAnim(MineEntityState state) {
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
    public void setupAnim(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch) {
    }
    *///?}
}
