package za.co.neroland.nerocolonies.colony;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;

/**
 * Forgets the buildings whose blueprint is gone (since 0.18.0), the usual cause being a removed mod that shipped
 * mod buildings: when that mod goes, Minecraft removes its blocks as their chunks load and its blueprints go with
 * its jar, so the colony must stop counting, staffing, routing, reserving and repairing what it can no longer
 * read. What to forget is {@link OrphanRules}' decision; this class decides <b>when</b> and tidies up after.
 *
 * <h2>When</h2>
 *
 * <p>Once per colony per content load: on the colony's first cycle after the server starts and on its first
 * cycle after a {@code /reload}, keyed on {@link ColonyDefinitions#generation()}. Never on any other tick. A load
 * that failed or found no blueprints at all ({@link ColonyDefinitions#contentHealthy()}) forgets nothing.
 *
 * <h2>What goes</h2>
 *
 * <p>The building record (its plot with it), the build under way, the hand-placed plans and the build tally of
 * each orphaned id; then the work sites of the forgotten buildings (gates shut first), their path-routing marks
 * and the colony's repair queue (session memory; the next survey refills it). Trades the buildings opened close
 * at the next trade assignment, which leaves their Nerans without a trade, never removes one; the housing sweep
 * is asked to recount. Blocks in the world are never touched: whatever of a removed mod's building is left (its
 * Neroland Core shell) stays as a ruin. Members online hear it once, by blueprint id, and the log says the same.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> blueprint ids and counts only; nothing player-shaped is read, logged or sent
 * beyond the colony's own name in a message to its own members.
 */
public final class ColonyOrphans {

    /** The content generation each colony was last checked against. Session memory. */
    private static final Map<UUID, Integer> CHECKED = new java.util.concurrent.ConcurrentHashMap<>();

    private ColonyOrphans() {
    }

    /** Clears the memory. Called when the server stops. */
    public static void clearCaches() {
        CHECKED.clear();
    }

    /** Forgets one colony's memory (a dissolved colony). */
    public static void forget(UUID colonyId) {
        CHECKED.remove(colonyId);
    }

    /**
     * Checks the colony against the current content if it has not been since the last load.
     *
     * @return whether any building record was forgotten (the caller asks the housing sweep to recount)
     */
    public static boolean sweep(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        if (server == null) {
            return false;
        }
        int generation = ColonyDefinitions.generation();
        Integer last = CHECKED.put(colony.colonyId(), generation);
        if (last != null && last == generation) {
            return false;
        }
        if (!ColonyDefinitions.contentHealthy()) {
            return false;
        }
        ColonyConstruction index = ColonyConstruction.get(server);
        ColonyConstruction.Plan plan = index.peek(colony.colonyId());
        if (plan == null) {
            return false;
        }
        Map<Identifier, Blueprint> loaded = ColonyDefinitions.blueprintsForServer(server);
        int before = plan.structures().size();
        OrphanRules.Verdict verdict = plan.forgetOrphans(id -> OrphanRules.orphan(id, loaded::containsKey));
        if (verdict == null) {
            return false;
        }
        index.touch();
        int forgotten = before - plan.structures().size();
        tidy(level, colony, plan);
        if (!ColonyLife.isSandbox(server, colony.colonyId())) {
            NeroColoniesCommon.LOGGER.info("[NeroColonies] A colony forgot {} building(s) whose blueprint is no "
                    + "longer loaded ({}); its mod or pack was removed. What stands is left as it is.",
                    forgotten, verdict.orphans());
            for (Identifier id : verdict.orphans()) {
                ColonyProgress.tellMembers(server, colony, Component.translatable(
                        "message.nerocolonies.building_forgotten", colony.name(), id.toString()));
            }
        }
        return forgotten > 0;
    }

    /** The work sites, path marks and repair memory that went with the forgotten buildings. */
    private static void tidy(ServerLevel level, Colony colony, ColonyConstruction.Plan plan) {
        MinecraftServer server = level.getServer();
        UUID colonyId = colony.colonyId();
        ColonyBuildings.invalidate(colonyId);
        ColonyRepairs.forget(colonyId);
        if (level.dimension().equals(colony.dimension())) {
            WorkSiteWork.pruneNow(level, colony);
        }
        ColonyPaths paths = ColonyPaths.get(server);
        ColonyPaths.Network network = paths.peek(colonyId);
        if (network != null) {
            Set<Long> standing = new HashSet<>();
            for (ColonyConstruction.Structure structure : plan.structures()) {
                standing.add(structure.origin().asLong());
            }
            if (network.retainOrigins(standing)) {
                paths.touch();
            }
        }
    }
}
