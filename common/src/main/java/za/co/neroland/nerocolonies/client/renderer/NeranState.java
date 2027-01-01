package za.co.neroland.nerocolonies.client.renderer;

import net.minecraft.world.entity.Mob;

//? if >=1.21.2 {
import org.jetbrains.annotations.Nullable;
//?}

/** What the renderer needs to know about one Neran beyond what every armed mob has: sitting in a tram, pulling a cart. */
//? if >=1.21.2 {
public class NeranState extends net.minecraft.client.renderer.entity.state.ArmedEntityRenderState {
//?} else {
/*final class NeranState {
*///?}

    //? if >=1.21.2 {
    boolean sitting;
    /** The handcart it pulls, or {@code null}. */
    @Nullable
    TradeCartState cart;

    static void read(Mob entity, net.minecraft.client.renderer.entity.state.ArmedEntityRenderState state) {
        if (state instanceof NeranState neran) {
            neran.sitting = entity.isPassenger();
            neran.cart = HandcartLayer.pulls(entity) ? cart(state.walkAnimationPos) : null;
        }
    }
    //?}

    /** The caravan's cart with a full load; the wheels follow the walk. */
    static TradeCartState cart(float walked) {
        TradeCartState cart = new TradeCartState();
        cart.load = 3;
        cart.wheelTurn = walked * 0.6F;
        return cart;
    }
}
