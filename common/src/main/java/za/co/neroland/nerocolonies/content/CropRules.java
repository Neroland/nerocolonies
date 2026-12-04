package za.co.neroland.nerocolonies.content;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/**
 * The rules of <b>colony crops</b> (since 0.23.0) and the Farmer's choices about them. Pure: no registry, no
 * server, no loader, so every rule is unit-tested. {@code colony/ColonyCrops} and the Farmer's {@code FieldWork}
 * are the world side.
 *
 * <h2>Which files load</h2>
 *
 * <p>A crops file belongs to a mod: it loads when its namespace is a loaded mod's (not {@code nerocolonies} and
 * not {@code minecraft}, the mod-building namespace rule). One in an absent mod's namespace or a plain datapack's
 * loads nothing; one in {@code minecraft} or {@code nerocolonies} is dropped with a reason.
 *
 * <h2>The shape of a file</h2>
 *
 * <ul>
 *   <li>one to {@link #MAX_BUILDINGS} buildings, each a loaded mod building of the file's own namespace, none
 *       named twice and none named by an earlier file;</li>
 *   <li>one to {@link #MAX_CROPS} crops, each a seed item and a crop block of the file's own namespace that exist
 *       in this launch (the crop block a plain crop without a block entity), no seed and no crop block listed
 *       twice, a {@code min_field_level} of 1 to {@link #MAX_FIELD_LEVEL} and a {@code keep} of 1 to
 *       {@link #MAX_KEEP}.</li>
 * </ul>
 *
 * <h2>Which cells</h2>
 *
 * <p>A field's <b>resource cells</b> are its outer ring: the cells on the edge of its active area
 * ({@link #resourceCell}). A level-3 field (13 square) has 48 of them out of 168 planted cells, a level-2 field 40
 * of 120, a level-1 field 32 of 80. The inner cells, around the water, always grow food. A resource cell takes a
 * resource crop only while a seed for one is in colony storage; otherwise it grows food like any other cell, so a
 * colony never goes short of food for its resource crops.
 *
 * <h2>Replanting</h2>
 *
 * <p>After a harvest ({@link #replant}): a resource crop on a resource cell of a field it may still grow in is
 * replanted with its own seed; anywhere else it is not replanted (the cell is sown with food later). A food crop
 * on a resource cell gives way to a resource crop when a seed for one is in storage; otherwise it is replanted as
 * before.
 *
 * <h2>The needs list</h2>
 *
 * <p>While a crops building stands and at least one of its crops may grow in one of the colony's fields, but
 * storage holds no seed for any of those crops and none is growing in a resource cell, the needs list asks for
 * each one's {@code keep} ({@link #needsSeeds}).
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped.
 */
public final class CropRules {

    public static final int MAX_BUILDINGS = 16;
    public static final int MAX_CROPS = 16;
    public static final int MAX_KEEP = 256;
    public static final int MAX_FIELD_LEVEL = 3;
    public static final int DEFAULT_MIN_FIELD_LEVEL = 3;

    private CropRules() {
    }

    // --- loading -----------------------------------------------------------------------

    /** Whether a crops file in this namespace may load at all: a loaded mod's, never NeroColonies' or vanilla's. */
    public static boolean namespaceLoads(@Nullable String namespace, Predicate<String> modLoaded) {
        return ModBuildingRules.isModNamespace(namespace, modLoaded);
    }

    /**
     * Why this file cannot be used, or {@code null} when it keeps every rule.
     *
     * @param blueprints   the loaded blueprints, by id
     * @param modBuildings the ids of the loaded mod buildings
     * @param itemExists   whether an item with this id exists in this launch
     * @param plantable    whether a block with this id exists and is a plain crop the colony may place and break
     * @param claimed      the buildings earlier crops files already named
     */
    @Nullable
    public static String violation(CropDefinition file, Map<Identifier, Blueprint> blueprints,
            Set<Identifier> modBuildings, Predicate<Identifier> itemExists, Predicate<Identifier> plantable,
            Set<Identifier> claimed) {
        String ns = file.id().getNamespace();
        if (file.buildings().isEmpty()) {
            return "names no building";
        }
        if (file.buildings().size() > MAX_BUILDINGS) {
            return "names more than " + MAX_BUILDINGS + " buildings";
        }
        Set<Identifier> seen = new HashSet<>();
        for (Identifier building : file.buildings()) {
            if (!building.getNamespace().equals(ns)) {
                return "names building " + building + " outside its own namespace";
            }
            if (!seen.add(building)) {
                return "names building " + building + " twice";
            }
            if (!blueprints.containsKey(building)) {
                return "names building " + building + ", which is not a loaded blueprint";
            }
            if (!modBuildings.contains(building)) {
                return "names building " + building + ", which is not a mod building";
            }
            if (claimed.contains(building)) {
                return "names building " + building + ", which an earlier crops file already names";
            }
        }
        if (file.crops().isEmpty()) {
            return "lists no crop";
        }
        if (file.crops().size() > MAX_CROPS) {
            return "lists more than " + MAX_CROPS + " crops";
        }
        Set<Identifier> seeds = new HashSet<>();
        Set<Identifier> blocks = new HashSet<>();
        for (CropDefinition.Crop crop : file.crops()) {
            String reason = cropViolation(ns, crop);
            if (reason != null) {
                return reason;
            }
            if (!seeds.add(crop.seed())) {
                return "lists seed " + crop.seed() + " twice";
            }
            if (!blocks.add(crop.crop())) {
                return "lists crop " + crop.crop() + " twice";
            }
            if (!itemExists.test(crop.seed())) {
                return "seed " + crop.seed() + " is not an item in this game";
            }
            if (!plantable.test(crop.crop())) {
                return "crop " + crop.crop() + " is not a plain crop block in this game (a crop with a block entity "
                        + "is never placed by a colony)";
            }
        }
        return null;
    }

    /** Why one crop entry is unusable on its own, or null. Pure. */
    @Nullable
    public static String cropViolation(String namespace, CropDefinition.Crop crop) {
        if (!crop.seed().getNamespace().equals(namespace)) {
            return "seed " + crop.seed() + " is not an item of its own namespace";
        }
        if (!crop.crop().getNamespace().equals(namespace)) {
            return "crop " + crop.crop() + " is not a block of its own namespace";
        }
        if (crop.minFieldLevel() < 1 || crop.minFieldLevel() > MAX_FIELD_LEVEL) {
            return "crop " + crop.crop() + ": min_field_level must be 1 to " + MAX_FIELD_LEVEL;
        }
        if (crop.keep() < 1 || crop.keep() > MAX_KEEP) {
            return "crop " + crop.crop() + ": keep must be 1 to " + MAX_KEEP;
        }
        return null;
    }

    // --- the field -----------------------------------------------------------------------

    /**
     * Whether a field cell is a resource cell: on the outer ring of a field of half-side {@code half} (offsets
     * from the field's centre, which holds the water). A field of half-side below 1 has none.
     */
    public static boolean resourceCell(int dx, int dz, int half) {
        return half >= 1 && Math.abs(dx) <= half && Math.abs(dz) <= half
                && Math.max(Math.abs(dx), Math.abs(dz)) == half;
    }

    /** How many resource cells a field of half-side {@code half} has. */
    public static int resourceCells(int half) {
        return half >= 1 ? 8 * half : 0;
    }

    /** Whether a crop may grow in a field of {@code fieldLevel}. */
    public static boolean eligible(CropDefinition.Crop crop, int fieldLevel) {
        return fieldLevel >= crop.minFieldLevel();
    }

    /** The crops that may grow in a field of {@code fieldLevel}, in order. */
    public static List<CropDefinition.Crop> eligible(List<CropDefinition.Crop> crops, int fieldLevel) {
        List<CropDefinition.Crop> out = new ArrayList<>();
        for (CropDefinition.Crop crop : crops) {
            if (eligible(crop, fieldLevel)) {
                out.add(crop);
            }
        }
        return List.copyOf(out);
    }

    /** Whether a bare cell is sown with a resource crop: a resource cell, with a resource seed in storage. */
    public static boolean sowResource(boolean resourceCell, boolean resourceSeedStored) {
        return resourceCell && resourceSeedStored;
    }

    /** What a Farmer plants in a cell it just harvested. */
    public enum Replant {
        /** The crop it harvested, from that crop's own seed. */
        SAME,
        /** A resource crop, from a seed in colony storage. */
        RESOURCE,
        /** Nothing for now: the cell is sown with food later. */
        NONE
    }

    /**
     * What a Farmer plants after a harvest.
     *
     * @param resourceCrop       the harvested crop is one of the colony's resource crops
     * @param resourceCell       the cell is a resource cell of a field
     * @param eligible           the harvested resource crop may grow in this field (ignored for a food crop)
     * @param resourceSeedStored a seed for a resource crop that may grow in this field is in storage
     */
    public static Replant replant(boolean resourceCrop, boolean resourceCell, boolean eligible,
            boolean resourceSeedStored) {
        if (resourceCrop) {
            return resourceCell && eligible ? Replant.SAME : Replant.NONE;
        }
        return resourceCell && resourceSeedStored ? Replant.RESOURCE : Replant.SAME;
    }

    /**
     * Whether the needs list asks for resource seeds: some crop may grow in one of the colony's fields, storage
     * holds no seed for any of those crops, and none is growing in a resource cell.
     */
    public static boolean needsSeeds(boolean anyEligible, int seedsStored, boolean anyGrowing) {
        return anyEligible && seedsStored <= 0 && !anyGrowing;
    }

    /** Which of {@code available} resource seeds a cell gets: a stable choice per cell, as for food. */
    public static int pick(int x, int z, int available) {
        if (available <= 1) {
            return 0;
        }
        return Math.floorMod(Math.floorDiv(x, 3) * 31 + z, available);
    }
}
