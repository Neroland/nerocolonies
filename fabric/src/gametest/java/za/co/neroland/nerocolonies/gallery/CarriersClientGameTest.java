package za.co.neroland.nerocolonies.gallery;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * DEV ONLY: starts the check of trade by every carrier mod. The check itself names classes of those mods, so it is
 * compiled and loaded only for {@code checkCarriers} with {@code -PwithCarriers}.
 */
@SuppressWarnings("UnstableApiUsage")
public final class CarriersClientGameTest implements FabricClientGameTest {

    private static final String CHECK = "za.co.neroland.nerocolonies.carriers.CarrierTradeCheck";

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.carriers.check")) {
            return; // another client game test run of this source set
        }
        try {
            ((FabricClientGameTest) Class.forName(CHECK).getDeclaredConstructor().newInstance()).runTest(context);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("the carrier check is missing: run it with -PwithCarriers", e);
        }
    }
}
