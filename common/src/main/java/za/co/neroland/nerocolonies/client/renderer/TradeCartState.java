package za.co.neroland.nerocolonies.client.renderer;

//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
//?}

import za.co.neroland.nerocolonies.entity.TradeCartEntity;

/** What the renderer needs to know about a trade cart, or a party's packs, and the people with it. */
//? if >=1.21.2 {
public class TradeCartState extends EntityRenderState {
//?} else {
/*public class TradeCartState {
*///?}
    /** {@code true} draws a backpack in a walker's own space instead of the cart. */
    boolean backpack;
    int load;
    float yaw;
    /** How far the wheels have turned, in radians. */
    float wheelTurn;
    int walkers;
    final TradeWalkerState[] file = new TradeWalkerState[TradeCartEntity.MAX_WALKERS];

    /** Reads everything from the entity. Every person gets a state of their own: they are drawn later. */
    static void read(TradeCartEntity cart, TradeCartState state, float partialTick, double x, double y, double z) {
        state.backpack = cart.isParty();
        state.load = cart.load();
        state.yaw = cart.yawAt(partialTick);
        float travelled = cart.travelledAt(partialTick);
        state.wheelTurn = travelled / TradeCartModel.WHEEL_RADIUS;
        float pace = cart.paceAt(partialTick);
        int people = cart.walkers();
        state.walkers = 0;
        for (int i = 0; i < people; i++) {
            TradeCartEntity.Walker walker = cart.walker(i);
            if (walker == null) {
                continue;
            }
            TradeWalkerState person = new TradeWalkerState();
            net.minecraft.world.phys.Vec3 at = walker.at(partialTick);
            person.offsetX = at.x - x;
            person.offsetY = at.y - y;
            person.offsetZ = at.z - z;
            person.yaw = walker.yawAt(partialTick);
            // Out of step with each other, or a file of people walks like one machine.
            person.walkPos = travelled * 4.2F + i * 2.6F;
            person.walkSpeed = pace * 0.7F;
            person.pulling = i == 0 && !state.backpack;
            state.file[state.walkers++] = person;
        }
    }
}
