package za.co.neroland.nerocolonies;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Starts Minecraft's registries before the first test. Only Minecraft 1.20.2 needs it: there even naming a registry fails
 * until the game has been bootstrapped. The NeoForge build registers this extension for that version alone.
 */
public final class GameBootstrap implements BeforeAllCallback {

    @Override
    public void beforeAll(ExtensionContext context) {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }
}
