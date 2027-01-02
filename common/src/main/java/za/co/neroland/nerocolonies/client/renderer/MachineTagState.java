package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
//?}

import za.co.neroland.nerocolonies.colony.machines.MachineRules;
import za.co.neroland.nerocolonies.entity.MachineTagEntity;

/** What the renderer needs to know about the tag over a machine. */
//? if >=1.21.2 {
public class MachineTagState extends EntityRenderState {
//?} else {
/*public class MachineTagState {
*///?}
    MachineRules.Light light = MachineRules.Light.OFF;
    /** Ticks it has been turning. */
    float age;

    static void read(MachineTagEntity tag, MachineTagState state, float partialTick) {
        state.light = tag.light();
        state.age = tag.tickCount + partialTick;
    }
}
