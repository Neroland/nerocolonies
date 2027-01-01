package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
//?}

/** What the renderers of a Deep Mine's lift and ore carts need to know. */
//? if >=1.21.2 {
public class MineEntityState extends EntityRenderState {
//?} else {
/*public class MineEntityState {
*///?}
    float yaw;
    /** Length of the ropes above the cage, in blocks. */
    float rope;
    boolean loaded;
    /** How far the wheels have turned, in radians. */
    float turn;
}
