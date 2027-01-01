package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
//?}

import za.co.neroland.nerocolonies.entity.TourMarkerEntity;

/** What the renderer needs to know about the pin of a tour. */
//? if >=1.21.2 {
public class TourMarkerState extends EntityRenderState {
//?} else {
/*public class TourMarkerState {
*///?}
    /** Ticks it has been turning. */
    float age;

    static void read(TourMarkerEntity tag, TourMarkerState state, float partialTick) {
        state.age = tag.tickCount + partialTick;
    }
}
