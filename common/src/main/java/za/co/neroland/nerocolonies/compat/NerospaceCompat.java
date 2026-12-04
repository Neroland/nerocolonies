package za.co.neroland.nerocolonies.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import za.co.neroland.nerocolonies.colony.ColonyType;

/**
 * Everything NeroColonies is allowed to know about Nerospace, expressed in NeroColonies' own types.
 *
 * <p>Nerospace is a <b>soft dependency</b>. It is compiled {@code compileOnly} against its public
 * {@code api} package, it is not required by any manifest, and only the {@code compat.nerospace} package
 * names a Nerospace type. That package is found through {@code META-INF/services} by
 * {@link CompatRegistry} after the loader reports Nerospace present, and a build with
 * {@code nerospace_compat=false} leaves it out entirely. Everything else — the oxygen generator, life
 * support, the morale hazard term, the colony type chosen at founding — talks to this façade, so removing
 * Nerospace changes one implementation and nothing else.
 *
 * <h2>Fallback semantics</h2>
 *
 * <p>{@link #NONE} is the implementation used when Nerospace is absent: <b>every dimension is
 * breathable and no dimension is hazardous</b>. That is the Earth-only colony experience — life
 * support machinery is still buildable and still runs, it simply has nothing to hold back. It is
 * deliberately not "assume airless": a mod that made vanilla Minecraft unbreathable because a
 * different mod was <em>not</em> installed would be indefensible.
 *
 * <h2>What is deliberately not here</h2>
 *
 * <p>Nerospace's {@code world.OxygenFieldManager} — per-block breathability — is <b>not</b> on its
 * supported API surface and is not consulted from anywhere in NeroColonies. Colonist life support is
 * our own colony-level system precisely because Nerospace's oxygen path is {@code Player}-typed and
 * has no NPC route. If a future per-block check is ever needed it goes behind this same façade with
 * an explicit unsupported-coupling note and a wiki entry, never as a direct call.
 */
public interface NerospaceCompat {

    /** Environmental hazard classes NeroColonies models. Mirrors Nerospace's own three by value. */
    enum Hazard {
        NONE,
        HEAT,
        COLD
    }

    /** Whether this dimension has no breathable atmosphere. */
    boolean airless(ResourceKey<Level> dimension);

    /** The environmental hazard of this dimension. */
    Hazard hazard(ResourceKey<Level> dimension);

    /** Whether this implementation is actually talking to Nerospace. */
    boolean active();

    /**
     * The colony type a colony founded in this dimension gets: the planet's Nerospace colony profile mapped
     * by {@link ColonyType#fromNerospaceProfile}, or {@link ColonyType#GENERIC} for Earth, any non-Nerospace
     * dimension, an unknown profile, a Nerospace without colony profiles (1.x), or any failure. Asked once,
     * at founding.
     */
    default ColonyType colonyProfile(ResourceKey<Level> dimension) {
        return ColonyType.GENERIC;
    }

    /**
     * Called once by {@link CompatRegistry} after this implementation is chosen: a Nerospace bridge installs
     * its terraform claim policy here. The no-Nerospace implementation does nothing.
     */
    default void installHooks() {
    }

    /**
     * Sets a wonder's terraform overlay (since 0.20.0): one region, named {@code regionId}, a horizontal disc of
     * {@code radius} blocks around {@code centre} reporting terraform {@code stage}. Applying the same id again
     * replaces the region. Writes no block and loads no chunk: nothing happens while the centre's chunk is not
     * loaded.
     *
     * @return whether Nerospace now holds that region (false without Nerospace, on a Nerospace without trusted
     *         overlays, while the centre's chunk is unloaded, or on any failure)
     */
    default boolean terraformRing(ServerLevel level, Identifier regionId, BlockPos centre, int radius, int stage) {
        return false;
    }

    /** The radius Nerospace holds for this overlay region, or -1 when it holds none (or cannot say). */
    default int terraformRadius(ServerLevel level, Identifier regionId) {
        return -1;
    }

    /** Removes a wonder's overlay region (since 0.20.0). Returns whether one was removed. */
    default boolean terraformRollback(ServerLevel level, Identifier regionId) {
        return false;
    }

    /** The no-Nerospace implementation: everywhere breathable, nowhere hazardous. */
    NerospaceCompat NONE = new NerospaceCompat() {

        @Override
        public boolean airless(ResourceKey<Level> dimension) {
            return false;
        }

        @Override
        public Hazard hazard(ResourceKey<Level> dimension) {
            return Hazard.NONE;
        }

        @Override
        public boolean active() {
            return false;
        }
    };
}
