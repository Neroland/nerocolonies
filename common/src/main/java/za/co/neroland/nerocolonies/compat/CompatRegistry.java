package za.co.neroland.nerocolonies.compat;

import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import za.co.neroland.nerolandcore.oxygen.BreathableAir;
import za.co.neroland.nerolandcore.worldgen.SpaceTags;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.platform.Services;

/**
 * Sibling-mod detection, done exactly once during common init (step 9) and cached in final fields.
 *
 * <p>Every bridge in NeroColonies sits behind a check made here, never behind a per-interaction
 * {@code isModLoaded} call: asking the loader "is that mod present?" on a gameplay path is both
 * wasteful and a way to get a different answer at different times.
 *
 * <p>Detection is presence-only and one-way. NeroColonies never calls into a sibling that has not
 * been detected, and no sibling is required for anything — remove them all and the mod runs.
 */
public final class CompatRegistry {

    private static volatile NerospaceCompat nerospace = NerospaceCompat.NONE;

    private static volatile EconomyCompat economy = EconomyCompat.NONE;

    private static volatile boolean neroAgriculture;
    private static volatile boolean neroLogistics;
    private static volatile boolean neroEconomy;

    private static volatile boolean detected;

    private CompatRegistry() {
    }

    /** Detects the optional siblings. Idempotent; called once from common init. */
    public static void init() {
        if (detected) {
            return;
        }
        detected = true;

        if (Services.PLATFORM.isModLoaded("nerospace")) {
            // The compile-time bridge (compat.nerospace) is found through META-INF/services, so a build made
            // with nerospace_compat=false (no bridge at all) still links. Touched only now that the loader
            // said Nerospace is present; any linkage problem leaves the NONE façade in place.
            try {
                NerospaceCompat bridge = ServiceLoader.load(NerospaceCompat.class,
                        CompatRegistry.class.getClassLoader()).findFirst().orElse(null);
                if (bridge == null) {
                    NeroColoniesCommon.LOGGER.info(
                            "[NeroColonies] Nerospace is installed but this build has no Nerospace "
                                    + "integration; dimensions are breathable and colonies generic.");
                } else {
                    nerospace = bridge;
                    bridge.installHooks();
                }
            } catch (ServiceConfigurationError | RuntimeException | LinkageError e) {
                nerospace = NerospaceCompat.NONE;
                NeroColoniesCommon.LOGGER.warn(
                        "[NeroColonies] The Nerospace bridge could not load ({}); dimensions are breathable "
                                + "and colonies generic.", e.getClass().getSimpleName());
            }
        }
        neroAgriculture = Services.PLATFORM.isModLoaded("neroagriculture");
        neroLogistics = Services.PLATFORM.isModLoaded("nerologistics");
        neroEconomy = Services.PLATFORM.isModLoaded("neroeconomy");
        if (neroEconomy) {
            // The one NeroEconomy-typed class, touched only now that the loader said it is present.
            // It claims the budgeted caller here, at common init, as NeroEconomy requires.
            try {
                EconomyCompat bridge =
                        za.co.neroland.nerocolonies.compat.neroeconomy.NeroEconomyBridge.probe();
                if (bridge != null) {
                    economy = bridge;
                }
            } catch (LinkageError e) {
                NeroColoniesCommon.LOGGER.warn(
                        "[NeroColonies] The NeroEconomy bridge could not load ({}); export sales use "
                                + "Core's CurrencyApi.", e.getClass().getSimpleName());
            }
        }

        NeroColoniesCommon.LOGGER.info(
                "[NeroColonies] Sibling compat: nerospace={}, neroagriculture={}, nerologistics={}, "
                        + "neroeconomy={} (budgeted={}).",
                nerospace.active(), neroAgriculture, neroLogistics, neroEconomy, economy.active());
    }

    /**
     * The planet-traits façade. Never {@code null}: with Nerospace absent this is
     * {@link NerospaceCompat#NONE}, which reports every dimension breathable and no hazard.
     */
    public static NerospaceCompat nerospace() {
        return nerospace;
    }

    /**
     * Whether a colony in this dimension needs life support at all.
     *
     * <p>Three signals, in strict priority order:
     * <ol>
     *   <li>Nerospace's {@code airless()} for the dimension, which is authoritative when Nerospace
     *       is installed;</li>
     *   <li>with Nerospace absent, Core's {@code BreathableAir.airless(level)} (since 1.6.0): any other
     *       mod that registers a breathable-air provider with Core and says the dimension is airless;</li>
     *   <li>then Core's {@code SpaceTags.isSpace(level)} as an <b>advisory
     *       hint</b> — another mod's planet dimension may carry the shared
     *       {@code neroland:space/dimensions} tag, and honouring it costs nothing and makes
     *       NeroColonies work with a planet mod it has never heard of.</li>
     * </ol>
     *
     * <p>The hint never overrides the adapter: with Nerospace installed, a dimension it says is
     * breathable is breathable, tag or no tag. That ordering is what keeps a single authority for
     * the answer whenever there is one.
     */
    public static boolean requiresLifeSupport(ServerLevel level) {
        if (level == null) {
            return false;
        }
        if (nerospace.active()) {
            return nerospace.airless(level.dimension());
        }
        try {
            return BreathableAir.airless(level) || SpaceTags.isSpace(level);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The hazard class of a dimension — {@code NONE} whenever Nerospace is absent. */
    public static NerospaceCompat.Hazard hazard(ResourceKey<Level> dimension) {
        return nerospace.hazard(dimension);
    }

    public static boolean hasNeroAgriculture() {
        return neroAgriculture;
    }

    public static boolean hasNeroLogistics() {
        return neroLogistics;
    }

    public static boolean hasNeroEconomy() {
        return neroEconomy;
    }

    /**
     * NeroEconomy's budgeted payout and market-price façade. Never {@code null}: with NeroEconomy
     * absent, or older than sibling API 1, this is {@link EconomyCompat#NONE}.
     */
    public static EconomyCompat economy() {
        return economy;
    }
}
