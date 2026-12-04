package za.co.neroland.nerocolonies.content;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/**
 * The rules of <b>export sales</b> (since 0.24.0): a mod's building that sells the colony's export buffer on its
 * own. Pure: no registry, no server, no loader, so every rule is unit-tested. {@code colony/ExportAutoSale} is the
 * world side, and the sale itself is {@code colony/ExportBuffer#sell}, the one sale the beacon's Sell button and the
 * {@code sell} command use too.
 *
 * <h2>Which files load</h2>
 *
 * <p>An export sales file belongs to a mod: it loads when its namespace is a loaded mod's (not {@code nerocolonies}
 * and not {@code minecraft}, the mod-building namespace rule). One in an absent mod's namespace or a plain datapack's
 * loads nothing; one in {@code minecraft} or {@code nerocolonies} is dropped with a reason.
 *
 * <h2>The shape of a file</h2>
 *
 * <p>One to {@link #MAX_BUILDINGS} buildings, each a loaded mod building of the file's own namespace, none named
 * twice and none named by an earlier file, each with an {@code items_per_sale} of 1 to {@link #MAX_ITEMS_PER_SALE}
 * (the whole largest export buffer: 54 slots of 64).
 *
 * <h2>How much a sale takes</h2>
 *
 * <p>A colony's automatic sale takes at most the largest {@code items_per_sale} among its finished selling buildings
 * ({@link #itemsPerSale}): two Trading Posts sell no faster than one. A sale is due when
 * {@link #due} says so, every {@code exportAutoSaleIntervalCycles} colony cycles.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped.
 */
public final class ExportSaleRules {

    public static final int MAX_BUILDINGS = 16;
    public static final int MAX_ITEMS_PER_SALE = 54 * 64;

    /** A colony that has not sold on its own in this session. */
    public static final long NEVER = Long.MIN_VALUE;

    private ExportSaleRules() {
    }

    // --- loading -----------------------------------------------------------------------

    /** Whether an export sales file in this namespace may load at all: a loaded mod's, never ours or vanilla's. */
    public static boolean namespaceLoads(@Nullable String namespace, Predicate<String> modLoaded) {
        return ModBuildingRules.isModNamespace(namespace, modLoaded);
    }

    /**
     * Why this file cannot be used, or {@code null} when it keeps every rule.
     *
     * @param blueprints   the loaded blueprints, by id
     * @param modBuildings the ids of the loaded mod buildings
     * @param claimed      the buildings earlier export sales files already named
     */
    @Nullable
    public static String violation(ExportSaleDefinition file, Map<Identifier, Blueprint> blueprints,
            Set<Identifier> modBuildings, Set<Identifier> claimed) {
        String ns = file.id().getNamespace();
        if (file.buildings().isEmpty()) {
            return "names no building";
        }
        if (file.buildings().size() > MAX_BUILDINGS) {
            return "names more than " + MAX_BUILDINGS + " buildings";
        }
        Set<Identifier> seen = new HashSet<>();
        for (ExportSaleDefinition.Post post : file.buildings()) {
            Identifier building = post.building();
            if (!building.getNamespace().equals(ns)) {
                return "names building " + building + " outside its own namespace";
            }
            if (!seen.add(building)) {
                return "names building " + building + " twice";
            }
            if (post.itemsPerSale() < 1 || post.itemsPerSale() > MAX_ITEMS_PER_SALE) {
                return "building " + building + ": items_per_sale must be 1 to " + MAX_ITEMS_PER_SALE;
            }
            if (!blueprints.containsKey(building)) {
                return "names building " + building + ", which is not a loaded blueprint";
            }
            if (!modBuildings.contains(building)) {
                return "names building " + building + ", which is not a mod building";
            }
            if (claimed.contains(building)) {
                return "names building " + building + ", which an earlier export sales file already names";
            }
        }
        return null;
    }

    // --- the sale ------------------------------------------------------------------------

    /**
     * How many export items one automatic sale may take: the largest of the colony's finished selling buildings'
     * {@code items_per_sale}, or 0 when it has none (no automatic sale). Never above {@link #MAX_ITEMS_PER_SALE}.
     */
    public static int itemsPerSale(Iterable<Integer> finished) {
        int best = 0;
        for (Integer value : finished) {
            if (value != null && value.intValue() > best) {
                best = value.intValue();
            }
        }
        return Math.min(best, MAX_ITEMS_PER_SALE);
    }

    /**
     * Whether an automatic sale is due: never on a colony without a selling building, never with a period below one
     * tick, at once on a colony that has not sold on its own this session, otherwise once {@code periodTicks} have
     * passed since the last one (a clock that went backwards counts as due).
     */
    public static boolean due(int itemsPerSale, long now, long lastSale, long periodTicks) {
        if (itemsPerSale <= 0 || periodTicks <= 0L) {
            return false;
        }
        if (lastSale == NEVER || now < lastSale) {
            return true;
        }
        return now - lastSale >= periodTicks;
    }

    /** How many units of one lot a sale still limited to {@code unitsLeft} items may take. Never negative. */
    public static int limit(int units, int unitsLeft) {
        return Math.max(0, Math.min(units, unitsLeft));
    }
}
