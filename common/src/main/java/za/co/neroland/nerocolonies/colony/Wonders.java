package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.compat.CompatRegistry;
import za.co.neroland.nerocolonies.compat.NerospaceCompat;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.WonderDefinition;
import za.co.neroland.nerocolonies.content.WonderRules;

/**
 * What a colony makes of its wonders (since 0.20.0), once per colony cycle.
 *
 * <p>The wonder's building is an ordinary structure: its phases are a blueprint upgrade chain, built by
 * {@link Construction} like any other (supply-only, never blocking the queue). This class reads which phase
 * stands and:
 *
 * <ul>
 *   <li>announces each newly completed phase once, on the {@link #CHANNEL_WONDER_PHASE} threshold channel
 *       (value = completed phases, scope = colony id, source = {@code nerocolonies}; never a person);</li>
 *   <li>for a {@code terraform} wonder, with Nerospace present, pushes the Nerospace overlay outward a few
 *       blocks a cycle ({@code wonderRingStepPerCycle}) up to {@link WonderRules#targetRadius}: the phase
 *       radius, clamped to the claim unless {@code wonderTerraformPastClaim} is on, and always short of any other
 *       colony's claim or outpost. Only while the wonder's chunk is loaded; nothing is ever loaded for it;</li>
 *   <li>lifts oxygen demand by the completed phase's relief ({@link #relief}, read by {@link LifeSupport}).</li>
 * </ul>
 *
 * <p>The ring already applied is stored ({@link ColonyWonders}), so a restart carries on from it and does not
 * push the overlay out again. A wonder whose building or definition is gone is forgotten and its overlay rolled
 * back, but only while the content load is healthy, so a broken {@code /reload} never wipes anything.
 *
 * <p>Never runs for the gallery sandbox. <b>Privacy (POPIA/GDPR):</b> no player is read, stored or logged here.
 */
public final class Wonders {

    /** Core threshold channel: a wonder's completed phases (value), per colony (scope). */
    public static final Identifier CHANNEL_WONDER_PHASE =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "wonder_phase");

    private Wonders() {
    }

    /**
     * The phase of a wonder standing in a colony.
     *
     * @param wonder    the wonder
     * @param completed completed phases (1-based phase number of the standing building)
     * @param centre    the centre of the standing building, at its base
     */
    public record Standing(WonderDefinition wonder, int completed, BlockPos centre) {
    }

    /**
     * The overlay region id for one colony's wonder. Names a colony (a place) and a wonder, never a person, and
     * is the same on every cycle so Nerospace replaces the region rather than adding another.
     */
    public static Identifier regionId(UUID colonyId, Identifier wonder) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID,
                "wonder/" + colonyId + "/" + wonder.getNamespace() + "/" + wonder.getPath());
    }

    /**
     * Each loaded wonder that stands in this plan, with its completed phase and centre. Pure apart from reading
     * the given maps.
     */
    public static List<Standing> standing(@Nullable ColonyConstruction.Plan plan,
            Map<Identifier, WonderDefinition> wonders, Map<Identifier, Blueprint> blueprints) {
        List<Standing> out = new ArrayList<>();
        if (plan == null || wonders.isEmpty()) {
            return out;
        }
        for (WonderDefinition wonder : wonders.values()) {
            for (ColonyConstruction.Structure structure : plan.structures()) {
                int phase = wonder.phaseOf(structure.blueprint());
                if (phase <= 0) {
                    continue;
                }
                Blueprint blueprint = blueprints.get(structure.blueprint());
                int w = blueprint == null ? 1 : blueprint.width(structure.rotation());
                int d = blueprint == null ? 1 : blueprint.depth(structure.rotation());
                out.add(new Standing(wonder, phase, structure.origin().offset(w / 2, 0, d / 2)));
                break; // one of each wonder per colony
            }
        }
        return out;
    }

    /**
     * Whether a stored wonder record is stale: the content load is healthy and either its wonder is no longer
     * loaded or no phase of it stands. Pure; unit-tested.
     */
    public static boolean stale(boolean contentHealthy, boolean definitionLoaded, boolean standing) {
        return contentHealthy && (!definitionLoaded || !standing);
    }

    /** One colony cycle. Never throws into the caller for a world failure: it is wrapped by the ticker. */
    public static void tick(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (server == null || ColonyLife.isSandbox(server, colony.colonyId())) {
            return;
        }
        ColonyWonders store = ColonyWonders.get(server);
        Map<Identifier, WonderDefinition> wonders = ColonyDefinitions.wondersForServer(server);
        List<ColonyWonders.Progress> known = store.of(colony.colonyId());
        if (wonders.isEmpty() && known.isEmpty()) {
            return; // the common case: no wonder content and nothing remembered
        }
        boolean healthy = ColonyDefinitions.contentHealthy();
        if (!healthy) {
            return; // a failed load says nothing about what stands; touch nothing
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        List<Standing> standing = standing(plan, wonders, ColonyDefinitions.blueprintsForServer(server));

        // Forget what no longer stands or is no longer a wonder, rolling its overlay back.
        for (ColonyWonders.Progress progress : known) {
            boolean stands = standing.stream().anyMatch(s -> s.wonder().id().equals(progress.wonder()));
            if (stale(healthy, wonders.containsKey(progress.wonder()), stands)) {
                rollback(server, colony.colonyId(), progress);
                store.remove(colony.colonyId(), progress.wonder());
            }
        }

        NerospaceCompat nerospace = CompatRegistry.nerospace();
        ServerLevel home = server.getLevel(colony.dimension());
        for (Standing s : standing) {
            ColonyWonders.Progress progress = store.find(colony.colonyId(), s.wonder().id());
            Identifier region = regionId(colony.colonyId(), s.wonder().id());
            if (progress == null) {
                // First sight (or a lost store): start from whatever Nerospace already holds, so a restart
                // never pushes the overlay out again from nothing.
                int held = home == null || !nerospace.active() ? -1 : nerospace.terraformRadius(home, region);
                progress = new ColonyWonders.Progress(s.wonder().id(), colony.dimension(), s.centre(), 0,
                        Math.max(0, held));
            }
            if (!progress.centre().equals(s.centre()) || !progress.dimension().equals(colony.dimension())) {
                progress = progress.withCentre(colony.dimension(), s.centre());
            }
            if (s.completed() > progress.phases()) {
                ColonyCrossings.count(server, colony, CHANNEL_WONDER_PHASE, s.completed());
                progress = progress.withPhases(s.completed());
            } else if (s.completed() < progress.phases()) {
                progress = progress.withPhases(s.completed()); // never announced again for the same phase
            }
            progress = spread(home, colony, s, progress, region, nerospace);
            store.put(colony.colonyId(), progress);
        }
    }

    /** Pushes the overlay one step toward its target, and returns the progress with the ring now held. */
    private static ColonyWonders.Progress spread(@Nullable ServerLevel home, Colony colony, Standing s,
            ColonyWonders.Progress progress, Identifier region, NerospaceCompat nerospace) {
        if (home == null || !nerospace.active()) {
            return progress; // without Nerospace none of this runs
        }
        WonderDefinition wonder = s.wonder();
        if (!wonder.terraforms()) {
            if (progress.ring() > 0) {
                nerospace.terraformRollback(home, region);
                return progress.withRing(0);
            }
            return progress;
        }
        BlockPos centre = s.centre();
        if (!home.isLoaded(centre)) {
            return progress; // never load a chunk for a wonder
        }
        int target = WonderRules.targetRadius(WonderRules.phaseRadius(wonder, s.completed()), centre.getX(),
                centre.getZ(), new WonderRules.Claim(colony.beaconPos().getX(), colony.beaconPos().getZ(),
                        colony.claimRadius()),
                NeroColoniesConfig.WONDER_TERRAFORM_PAST_CLAIM.get(), otherClaims(home.getServer(), colony));
        int next = WonderRules.nextRing(progress.ring(), target,
                NeroColoniesConfig.WONDER_RING_STEP_PER_CYCLE.get());
        if (next <= 0) {
            if (progress.ring() > 0 || nerospace.terraformRadius(home, region) > 0) {
                nerospace.terraformRollback(home, region);
            }
            return progress.withRing(0);
        }
        int held = nerospace.terraformRadius(home, region);
        if (next == progress.ring() && held == next) {
            return progress; // already there: nothing to write (the restart case)
        }
        if (nerospace.terraformRing(home, region, centre, next, WonderRules.overlayStage(wonder, s.completed()))) {
            return progress.withRing(next);
        }
        return progress;
    }

    /** Every claim the overlay must keep out of: other colonies and their outposts, in this dimension. */
    private static List<WonderRules.Claim> otherClaims(MinecraftServer server, Colony colony) {
        List<WonderRules.Claim> out = new ArrayList<>();
        ColonyState state = ColonyState.get(server);
        for (Colony other : state.coloniesIn(colony.dimension())) {
            if (!other.colonyId().equals(colony.colonyId())) {
                out.add(new WonderRules.Claim(other.beaconPos().getX(), other.beaconPos().getZ(),
                        other.claimRadius()));
            }
        }
        for (Outpost outpost : state.allOutposts()) {
            if (outpost.dimension().equals(colony.dimension())
                    && !outpost.parentColonyId().equals(colony.colonyId())) {
                out.add(new WonderRules.Claim(outpost.pos().getX(), outpost.pos().getZ(), outpost.claimRadius()));
            }
        }
        return out;
    }

    /**
     * The share of oxygen demand this colony's wonders lift, 0 to 1: the highest relief of any terraform wonder's
     * completed phase. Zero without Nerospace.
     */
    public static double relief(@Nullable MinecraftServer server, Colony colony) {
        if (server == null || !CompatRegistry.nerospace().active()) {
            return 0.0D;
        }
        double best = 0.0D;
        for (ColonyWonders.Progress progress : ColonyWonders.get(server).of(colony.colonyId())) {
            WonderDefinition wonder = ColonyDefinitions.wonder(progress.wonder()).orElse(null);
            if (wonder != null) {
                best = Math.max(best, WonderRules.relief(wonder, progress.phases()));
            }
        }
        return best;
    }

    /** Forgets a colony's wonders and rolls their overlays back: every dissolve path. */
    public static void forget(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        if (server == null || colonyId == null) {
            return;
        }
        for (ColonyWonders.Progress progress : ColonyWonders.get(server).forget(colonyId)) {
            rollback(server, colonyId, progress);
        }
    }

    /** The retention sweep: forgets wonders of colonies that are gone, rolling their overlays back. */
    public static void retainOnly(MinecraftServer server, Set<UUID> liveColonies) {
        ColonyWonders store = ColonyWonders.get(server);
        // The region id needs the colony id, so collect per colony before the rows go.
        for (UUID colonyId : List.copyOf(store.colonies())) {
            if (!liveColonies.contains(colonyId)) {
                forget(server, colonyId);
            }
        }
    }

    private static void rollback(MinecraftServer server, UUID colonyId, ColonyWonders.Progress progress) {
        try {
            ServerLevel level = server.getLevel(progress.dimension());
            NerospaceCompat nerospace = CompatRegistry.nerospace();
            if (level != null && nerospace.active()) {
                nerospace.terraformRollback(level, regionId(colonyId, progress.wonder()));
            }
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn("[NeroColonies] Rolling back a wonder's terraform overlay failed.", e);
        }
    }
}
