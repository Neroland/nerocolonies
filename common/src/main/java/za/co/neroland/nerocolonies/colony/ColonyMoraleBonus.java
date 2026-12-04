package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.MoraleBonusDefinition;
import za.co.neroland.nerocolonies.content.MoraleBonusRules;

/**
 * <b>Building morale</b>, the world side (since 1.0.0): a colony with a finished morale building (a mod building a
 * building morale file names, such as NeroDecor's Promenade) heads for a higher morale. {@link Morale#target} adds
 * {@link #bonus} next to the research morale bonus; the target is still clamped to 0 to 100 and morale still moves
 * toward it gradually.
 *
 * <p>The bonus is the best finished morale building's {@code bonus}, never a sum, cut to
 * {@code moraleBuildingBonusCap}; nothing while {@code moraleBuildingBonus} is off, and never in the gallery's
 * sandbox colony. The rules are in {@link MoraleBonusRules}.
 *
 * <p><b>Memory:</b> the only state is a per-colony cache of the best finished building's bonus, rebuilt when the
 * colony's building list or the content changes. It is never saved, holds nothing player-shaped, and is cleared
 * when the colony is forgotten and when the server stops.
 */
public final class ColonyMoraleBonus {

    private record Cached(List<ColonyBuildings.Placed> source, int generation, int best) {
    }

    private static final Map<UUID, Cached> CACHE = new HashMap<>();

    private ColonyMoraleBonus() {
    }

    /**
     * The largest {@code bonus} among the colony's finished morale buildings, before the switch, the sandbox rule
     * and the cap: 0 when it has none.
     */
    public static int best(ServerLevel level, Colony colony) {
        if (!ColonyDefinitions.anyMoraleBonuses()) {
            return 0;
        }
        List<ColonyBuildings.Placed> placed = ColonyBuildings.placed(level, colony);
        int generation = ColonyDefinitions.generation();
        Cached cached = CACHE.get(colony.colonyId());
        if (cached != null && cached.source() == placed && cached.generation() == generation) {
            return cached.best();
        }
        List<Integer> finished = new ArrayList<>();
        for (ColonyBuildings.Placed building : placed) {
            MoraleBonusDefinition.Entry entry =
                    ColonyDefinitions.moraleBonusFor(building.structure().blueprint()).orElse(null);
            if (entry != null) {
                finished.add(entry.bonus());
            }
        }
        int best = MoraleBonusRules.best(finished);
        CACHE.put(colony.colonyId(), new Cached(placed, generation, best));
        return best;
    }

    /** Whether building morale counts for this colony: the config allows it and it is no sandbox. */
    public static boolean enabled(@Nullable MinecraftServer server, Colony colony) {
        return NeroColoniesConfig.MORALE_BUILDING_BONUS.get() && !ColonyLife.isSandbox(server, colony.colonyId());
    }

    /** The morale points the colony's buildings add to its morale target: 0 when none count. */
    public static int bonus(@Nullable ServerLevel level, Colony colony) {
        if (level == null || !enabled(level.getServer(), colony)) {
            return 0;
        }
        return MoraleBonusRules.capped(best(level, colony), NeroColoniesConfig.MORALE_BUILDING_BONUS_CAP.get());
    }

    /** Forgets a colony's cached bonus (the colony was dissolved or forgotten). */
    public static void forget(UUID colonyId) {
        CACHE.remove(colonyId);
    }

    /** Clears every colony's cached bonus. Called when the server stops. */
    public static void clearCaches() {
        CACHE.clear();
    }
}
