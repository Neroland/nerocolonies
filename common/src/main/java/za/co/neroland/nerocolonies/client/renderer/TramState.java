package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
//?}

import za.co.neroland.nerocolonies.entity.TramEntity;

/** What the renderer needs to know about a tram. */
//? if >=1.21.2 {
public class TramState extends EntityRenderState {
//?} else {
/*public class TramState {
*///?}
    float yaw;
    float pitch;
    /** How far the wheels have turned, in radians. */
    float wheelTurn;

    static void read(TramEntity tram, TramState state, float partialTick) {
        state.yaw = net.minecraft.util.Mth.rotLerp(partialTick, tram.yRotO, tram.getYRot());
        state.pitch = net.minecraft.util.Mth.lerp(partialTick, tram.xRotO, tram.getXRot());
        state.wheelTurn = tram.rolledAt(partialTick) / TramModel.WHEEL_RADIUS;
    }
}
