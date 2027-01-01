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
    /** On a chair in the School (since 2.0.0). */
    boolean chair;
    /** What it wears: a visitor's coat, or {@code null} for a Neran (since 2.0.0). */
    @Nullable
    net.minecraft.resources.Identifier coat;

    /** Whether it shows somebody round, with a pennant on its back. */
    boolean guide;

    /** The handcart it pulls, or {@code null}. */
    @Nullable
    TradeCartState cart;

    static void read(Mob entity, net.minecraft.client.renderer.entity.state.ArmedEntityRenderState state) {
        if (state instanceof NeranState neran) {
            neran.coat = ColonistRenderer.coat(entity);
            neran.chair = onChair(entity);
            neran.sitting = neran.chair || entity.isPassenger();
            neran.guide = TourPennantLayer.shows(entity);
            neran.cart = HandcartLayer.pulls(entity) ? cart(state.walkAnimationPos) : null;
        }
    }
    //?}

    /** Whether a Neran sits on a chair, which it does without riding anything. */
    static boolean onChair(Mob entity) {
        return entity instanceof za.co.neroland.nerocolonies.entity.ColonistEntity neran
                && neran.status() == za.co.neroland.nerocolonies.entity.NeranStatus.SEATED;
    }

    /** The caravan's cart with a full load; the wheels follow the walk. */
    static TradeCartState cart(float walked) {
        TradeCartState cart = new TradeCartState();
        cart.load = 3;
        cart.wheelTurn = walked * 0.6F;
        return cart;
    }
}
