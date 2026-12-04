package za.co.neroland.nerocolonies.content;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.Plots;

/**
 * The rules a colony <b>wonder</b> keeps (since 0.20.0), and the arithmetic of its effect. Pure: no registry,
 * no server, no loader, so every rule is unit-tested.
 *
 * <h2>Which wonders load</h2>
 *
 * <p>A wonder in the {@code nerocolonies} namespace always loads. Any other namespace loads only when it is a
 * loaded mod ({@link ModBuildingRules#isModNamespace}): a wonder in an absent mod's namespace loads nothing, and
 * one in {@code minecraft} or a plain datapack namespace is dropped. Its phases are then that mod's mod
 * buildings, so they already keep the purity rule and are built only from a full bill in storage.
 *
 * <h2>The shape of a wonder</h2>
 *
 * <ul>
 *   <li>one to {@link #MAX_PHASES} phases, each a loaded blueprint in the wonder's own namespace, none named
 *       twice and none belonging to another wonder;</li>
 *   <li>the first phase is level 1 and each phase's {@code upgrade_to} is the next phase (the last has none),
 *       so phase N+1 replaces phase N on the same plot through the ordinary upgrade path;</li>
 *   <li>phases never shrink ({@link Plots#shrinks}) and none is a Starter Works;</li>
 *   <li>{@code min_stage} is not {@code founding};</li>
 *   <li>a {@code terraform} effect has one step per phase, radii from 1 to {@link #MAX_RADIUS} that never fall,
 *       and oxygen relief from 0 to 1 that never falls. An effect of a type this build does not know is
 *       ignored (reported, the wonder kept without an effect).</li>
 * </ul>
 *
 * <h2>The terraform ring</h2>
 *
 * <p>The overlay is a horizontal disc around the wonder's centre. {@link #targetRadius} is how far it may
 * reach: the completed phase's radius, clamped to the colony's own claim unless the server allows more, and in
 * every case short of any other colony's claim or outpost. Claims are squares ({@code |dx| <= r, |dz| <= r}),
 * so a disc of radius {@code r} stays inside its own claim when {@code r <= R - max(|dx|, |dz|)} and clear of
 * another when {@code r * r} is less than the squared distance from the centre to that square.
 */
public final class WonderRules {

    /** Most phases a wonder may have: an upgrade chain is at most {@link Plots#MAX_CHAIN} levels. */
    public static final int MAX_PHASES = Plots.MAX_CHAIN;

    /** Largest overlay radius, matching Nerospace's {@code TerraformRequest.MAX_RADIUS}. */
    public static final int MAX_RADIUS = 256;

    /** Highest terraform stage, matching Nerospace's {@code TerraformRequest.MAX_STAGE}. */
    public static final int MAX_STAGE = 3;

    private WonderRules() {
    }

    /**
     * Whether a wonder in this namespace may load at all: NeroColonies' own, or a loaded mod's (never vanilla
     * or a plain datapack namespace).
     */
    public static boolean namespaceLoads(@Nullable String namespace, Predicate<String> modLoaded) {
        return ModBuildingRules.OWN.equals(namespace) || ModBuildingRules.isModNamespace(namespace, modLoaded);
    }

    /**
     * Why this wonder cannot be used, or {@code null} when it keeps every rule. The effect is checked separately:
     * a terraform effect that breaks its numbers ({@link #effectViolation}) drops the wonder, an effect of an
     * unknown type ({@link #unknownEffect}) is only ignored.
     *
     * @param blueprints    the loaded blueprints, by id
     * @param claimedPhases the phase ids earlier wonders already claimed
     */
    @Nullable
    public static String violation(WonderDefinition wonder, Map<Identifier, Blueprint> blueprints,
            Set<Identifier> claimedPhases) {
        List<Identifier> phases = wonder.phases();
        if (phases.isEmpty()) {
            return "has no phases";
        }
        if (phases.size() > MAX_PHASES) {
            return "has " + phases.size() + " phases (at most " + MAX_PHASES + ")";
        }
        if (wonder.minStage() == ColonyStage.FOUNDING) {
            return "may not be raised while a colony is founding";
        }
        String owner = wonder.id().getNamespace();
        Set<Identifier> seen = new HashSet<>();
        Blueprint previous = null;
        for (int i = 0; i < phases.size(); i++) {
            Identifier id = phases.get(i);
            if (!owner.equals(id.getNamespace())) {
                return "phase " + id + " is outside the wonder's namespace " + owner;
            }
            if (!seen.add(id)) {
                return "names phase " + id + " twice";
            }
            if (claimedPhases.contains(id)) {
                return "phase " + id + " already belongs to another wonder";
            }
            Blueprint blueprint = blueprints.get(id);
            if (blueprint == null) {
                return "phase " + id + " is not a loaded blueprint";
            }
            if (!blueprint.hasGrid()) {
                return "phase " + id + " has no layout";
            }
            if (blueprint.starter()) {
                return "phase " + id + " is a Starter Works";
            }
            if (i == 0 && blueprint.level() != 1) {
                return "first phase " + id + " is level " + blueprint.level() + " (it must be level 1)";
            }
            Identifier expected = i + 1 < phases.size() ? phases.get(i + 1) : null;
            Identifier actual = blueprint.upgradeTo().orElse(null);
            if (expected == null ? actual != null : !expected.equals(actual)) {
                return "phase " + id + " upgrades to " + (actual == null ? "nothing" : actual.toString())
                        + ", not " + (expected == null ? "nothing (it is the last phase)" : expected.toString());
            }
            if (previous != null && Plots.shrinks(previous, blueprint)) {
                return "phase " + id + " is narrower or shallower than the phase before it";
            }
            previous = blueprint;
        }
        return null;
    }

    /**
     * Why this wonder's effect is unusable, or {@code null} when it is fine (or absent). An unknown type is
     * reported by {@link #unknownEffect}, not here.
     */
    @Nullable
    public static String effectViolation(WonderDefinition wonder) {
        if (wonder.effect().isEmpty() || !wonder.effect().get().terraform()) {
            return null;
        }
        List<WonderDefinition.Step> steps = wonder.effect().get().steps();
        if (steps.size() != wonder.phaseCount()) {
            return "terraform effect has " + steps.size() + " step(s) for " + wonder.phaseCount() + " phase(s)";
        }
        int lastRadius = 0;
        double lastRelief = 0.0D;
        for (int i = 0; i < steps.size(); i++) {
            WonderDefinition.Step step = steps.get(i);
            if (step.radius() < 1 || step.radius() > MAX_RADIUS) {
                return "phase " + (i + 1) + " radius " + step.radius() + " is outside 1 to " + MAX_RADIUS;
            }
            if (step.radius() < lastRadius) {
                return "phase " + (i + 1) + " radius falls";
            }
            if (!(step.oxygenRelief() >= 0.0D && step.oxygenRelief() <= 1.0D)) {
                return "phase " + (i + 1) + " oxygen relief is outside 0 to 1";
            }
            if (step.oxygenRelief() < lastRelief) {
                return "phase " + (i + 1) + " oxygen relief falls";
            }
            if (step.stage().isPresent() && (step.stage().get() < 0 || step.stage().get() > MAX_STAGE)) {
                return "phase " + (i + 1) + " terraform stage is outside 0 to " + MAX_STAGE;
            }
            lastRadius = step.radius();
            lastRelief = step.oxygenRelief();
        }
        return null;
    }

    /** Whether the wonder names an effect type this build does not know. */
    public static boolean unknownEffect(WonderDefinition wonder) {
        return wonder.effect().isPresent() && !wonder.effect().get().terraform();
    }

    /**
     * Whether a colony may start this wonder's first phase now: at or past its stage and none of it standing
     * already (at most one of each wonder per colony). The type filter is checked by the caller with the
     * colony's type.
     */
    public static boolean mayStart(WonderDefinition wonder, ColonyStage stage, int alreadyStanding) {
        return stage != ColonyStage.FOUNDING && stage.atLeast(wonder.minStage()) && alreadyStanding <= 0;
    }

    // --- the terraform effect ------------------------------------------------

    /** The overlay stage for {@code completed} phases: the step's own, else the phase number, at most 3. */
    public static int overlayStage(WonderDefinition wonder, int completed) {
        return wonder.step(completed).flatMap(WonderDefinition.Step::stage)
                .map(s -> Math.clamp(s, 0, MAX_STAGE))
                .orElse(Math.clamp(completed, 0, MAX_STAGE));
    }

    /** The radius {@code completed} phases reach, or 0 for none. */
    public static int phaseRadius(WonderDefinition wonder, int completed) {
        return wonder.step(completed).map(s -> Math.clamp(s.radius(), 0, MAX_RADIUS)).orElse(0);
    }

    /** The oxygen relief {@code completed} phases give, 0 to 1 (0 without a terraform effect). */
    public static double relief(WonderDefinition wonder, int completed) {
        if (!wonder.terraforms()) {
            return 0.0D;
        }
        return wonder.step(completed).map(s -> Math.clamp(s.oxygenRelief(), 0.0D, 1.0D)).orElse(0.0D);
    }

    /** An oxygen demand lowered by {@code relief} (0 to 1); full relief is no demand at all. */
    public static long relievedDemand(long demand, double relief) {
        if (demand <= 0L) {
            return 0L;
        }
        double r = Math.clamp(relief, 0.0D, 1.0D);
        if (r >= 1.0D) {
            return 0L;
        }
        return Math.max(0L, Math.round(demand * (1.0D - r)));
    }

    /**
     * The largest disc radius around {@code (x, z)} that stays inside the square claim of radius {@code claim}
     * around {@code (cx, cz)}; negative when the point is outside that claim.
     */
    public static long ownLimit(int cx, int cz, int claim, int x, int z) {
        return (long) claim - Math.max(Math.abs((long) x - cx), Math.abs((long) z - cz));
    }

    /**
     * The largest disc radius around {@code (x, z)} that keeps clear of the square claim of radius
     * {@code claim} around {@code (cx, cz)}: -1 when the point is inside it.
     */
    public static long clearOf(int cx, int cz, int claim, int x, int z) {
        long gx = Math.max(0L, Math.abs((long) x - cx) - claim);
        long gz = Math.max(0L, Math.abs((long) z - cz) - claim);
        long d2 = gx * gx + gz * gz;
        if (d2 <= 0L) {
            return -1L;
        }
        // the largest r with r * r < d2
        long r = (long) Math.floor(Math.sqrt((double) d2));
        while (r * r >= d2) {
            r--;
        }
        while ((r + 1) * (r + 1) < d2) {
            r++;
        }
        return r;
    }

    /**
     * A square claim (a colony's or an outpost's) the overlay must keep out of.
     *
     * @param x      the claim centre's X
     * @param z      the claim centre's Z
     * @param radius the claim radius
     */
    public record Claim(int x, int z, int radius) {
    }

    /**
     * How far the overlay may reach from {@code (x, z)}, 0 to {@link #MAX_RADIUS}.
     *
     * @param phaseRadius the completed phase's radius
     * @param own         the colony's own claim
     * @param pastClaim   whether the server lets the overlay pass the colony's claim
     * @param others      every other colony claim and outpost in the dimension
     */
    public static int targetRadius(int phaseRadius, int x, int z, Claim own, boolean pastClaim,
            List<Claim> others) {
        long limit = Math.clamp(phaseRadius, 0, MAX_RADIUS);
        if (!pastClaim) {
            limit = Math.min(limit, ownLimit(own.x(), own.z(), own.radius(), x, z));
        }
        for (Claim other : others) {
            limit = Math.min(limit, clearOf(other.x(), other.z(), other.radius(), x, z));
        }
        return (int) Math.clamp(limit, 0L, (long) MAX_RADIUS);
    }

    /**
     * The next ring: grows toward {@code target} by at most {@code step} blocks a cycle, and shrinks to it at
     * once (a neighbour's claim or a lost phase is never trespassed on for even one cycle).
     */
    public static int nextRing(int current, int target, int step) {
        int t = Math.max(0, target);
        int c = Math.max(0, current);
        if (c >= t) {
            return t;
        }
        return Math.min(t, c + Math.max(0, step));
    }
}
