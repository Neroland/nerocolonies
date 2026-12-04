package za.co.neroland.nerocolonies.content;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/**
 * The rules of <b>building morale</b> (since 1.0.0): a mod's building that raises its colony's morale target. Pure:
 * no registry, no server, no loader, so every rule is unit-tested. {@code colony/ColonyMoraleBonus} is the world
 * side, and {@code colony/Morale#target} adds the result next to the research morale bonus.
 *
 * <h2>Which files load</h2>
 *
 * <p>A building morale file belongs to a mod: it loads when its namespace is a loaded mod's (not
 * {@code nerocolonies} and not {@code minecraft}, the mod-building namespace rule). One in an absent mod's namespace
 * or a plain datapack's loads nothing; one in {@code minecraft} or {@code nerocolonies} is dropped with a reason.
 *
 * <h2>The shape of a file</h2>
 *
 * <p>One to {@link #MAX_BUILDINGS} buildings, each a loaded mod building of the file's own namespace, none named
 * twice and none named by an earlier file, each with a {@code bonus} of 1 to {@link #MAX_BONUS} morale points (the
 * 0 to 100 morale scale; a research {@code morale_bonus} is 1 to 3 points).
 *
 * <h2>How much it adds</h2>
 *
 * <p>A colony's building morale is the largest {@code bonus} among its finished morale buildings, never their sum,
 * cut to the server's cap ({@link #bonus}). Morale stays clamped to 0 to 100 as before.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped.
 */
public final class MoraleBonusRules {

    public static final int MAX_BUILDINGS = 16;
    public static final int MAX_BONUS = 10;

    private MoraleBonusRules() {
    }

    // --- loading -----------------------------------------------------------------------

    /** Whether a building morale file in this namespace may load at all: a loaded mod's, never ours or vanilla's. */
    public static boolean namespaceLoads(@Nullable String namespace, Predicate<String> modLoaded) {
        return ModBuildingRules.isModNamespace(namespace, modLoaded);
    }

    /**
     * Why this file cannot be used, or {@code null} when it keeps every rule.
     *
     * @param blueprints   the loaded blueprints, by id
     * @param modBuildings the ids of the loaded mod buildings
     * @param claimed      the buildings earlier building morale files already named
     */
    @Nullable
    public static String violation(MoraleBonusDefinition file, Map<Identifier, Blueprint> blueprints,
            Set<Identifier> modBuildings, Set<Identifier> claimed) {
        String ns = file.id().getNamespace();
        if (file.buildings().isEmpty()) {
            return "names no building";
        }
        if (file.buildings().size() > MAX_BUILDINGS) {
            return "names more than " + MAX_BUILDINGS + " buildings";
        }
        Set<Identifier> seen = new HashSet<>();
        for (MoraleBonusDefinition.Entry entry : file.buildings()) {
            Identifier building = entry.building();
            if (!building.getNamespace().equals(ns)) {
                return "names building " + building + " outside its own namespace";
            }
            if (!seen.add(building)) {
                return "names building " + building + " twice";
            }
            if (entry.bonus() < 1 || entry.bonus() > MAX_BONUS) {
                return "building " + building + ": bonus must be 1 to " + MAX_BONUS;
            }
            if (!blueprints.containsKey(building)) {
                return "names building " + building + ", which is not a loaded blueprint";
            }
            if (!modBuildings.contains(building)) {
                return "names building " + building + ", which is not a mod building";
            }
            if (claimed.contains(building)) {
                return "names building " + building + ", which an earlier building morale file already names";
            }
        }
        return null;
    }

    // --- the bonus -----------------------------------------------------------------------

    /**
     * The largest {@code bonus} among a colony's finished morale buildings, or 0 when it has none. Never summed,
     * never above {@link #MAX_BONUS}, never negative.
     */
    public static int best(Iterable<Integer> finished) {
        int best = 0;
        for (Integer value : finished) {
            if (value != null && value.intValue() > best) {
                best = value.intValue();
            }
        }
        return Math.min(best, MAX_BONUS);
    }

    /**
     * The morale points a colony's buildings add to its morale target: {@link #best} cut to {@code cap}. A cap of 0
     * or below adds nothing.
     */
    public static int bonus(Iterable<Integer> finished, int cap) {
        return capped(best(finished), cap);
    }

    /** A best bonus cut to {@code cap}: never negative, never above {@link #MAX_BONUS}, 0 when the cap is 0. */
    public static int capped(int best, int cap) {
        if (cap <= 0 || best <= 0) {
            return 0;
        }
        return Math.min(Math.min(best, MAX_BONUS), cap);
    }
}
