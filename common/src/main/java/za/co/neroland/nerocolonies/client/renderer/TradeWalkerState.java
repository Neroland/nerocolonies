package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
//?}

/** What the renderer needs to know about one person walking with a trade cart. */
//? if >=1.21.2 {
public class TradeWalkerState extends EntityRenderState {
//?} else {
/*public class TradeWalkerState {
*///?}
    /** Where the person is, from the cart's own position. */
    double offsetX;
    double offsetY;
    double offsetZ;
    float yaw;
    float walkPos;
    float walkSpeed;
    /** Whether the hands hold the cart's shafts. */
    boolean pulling;
}
