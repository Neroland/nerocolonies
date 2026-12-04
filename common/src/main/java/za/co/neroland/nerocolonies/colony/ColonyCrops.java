package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.EntityBlock;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.CropDefinition;
import za.co.neroland.nerocolonies.content.CropRules;
import za.co.neroland.nerocolonies.content.ItemTarget;

/**
 * <b>Colony crops</b>, the world side (since 0.23.0): which resource crops a colony's finished buildings bring, which
 * of them a field may grow, what storage holds of their seeds, and the needs line when it holds none. The rules are
 * in {@link CropRules}; the planting and harvesting is the Farmer's ({@code FieldWork}), on the same land rules as
 * every other crop.
 *
 * <p>Only a plain crop block with no block entity is ever planted (the content load drops a file naming any other),
 * so the colony never places or breaks a block entity for a crop.
 *
 * <p><b>Memory:</b> the only state is a per-colony cache of the active crops, rebuilt when the colony's building
 * list or the content changes. It is never saved, holds nothing player-shaped, and is cleared when the colony is
 * forgotten and when the server stops.
 */
public final class ColonyCrops {

    /** A crop the colony's buildings bring, with its seed item and crop block resolved. */
    public record Active(CropDefinition.Crop rule, Item seed, CropBlock block) {

        public Identifier seedId() {
            return this.rule.seed();
        }

        /** The seed as a needs or storage target of one. */
        public ItemTarget target(int count) {
            return new ItemTarget(Optional.of(this.rule.seed()), Optional.empty(), count);
        }
    }

    /** One line of the needs list: the colony has run out of a resource seed while nothing grows. */
    public record Shortfall(ItemTarget target, int needed, int have) {
    }

    private record Cached(List<ColonyBuildings.Placed> source, int generation, List<Active> active) {
    }

    private static final Map<UUID, Cached> CACHE = new HashMap<>();

    private ColonyCrops() {
    }

    /** Every resource crop the colony's finished buildings bring, in building order, each crop once. */
    public static List<Active> activeFor(ServerLevel level, Colony colony) {
        if (!ColonyDefinitions.anyCrops()) {
            return List.of();
        }
        List<ColonyBuildings.Placed> placed = ColonyBuildings.placed(level, colony);
        int generation = ColonyDefinitions.generation();
        Cached cached = CACHE.get(colony.colonyId());
        if (cached != null && cached.source() == placed && cached.generation() == generation) {
            return cached.active();
        }
        List<Active> out = new ArrayList<>();
        Set<Identifier> seen = new HashSet<>();
        for (ColonyBuildings.Placed building : placed) {
            CropDefinition file = ColonyDefinitions.cropsFor(building.structure().blueprint()).orElse(null);
            if (file == null) {
                continue;
            }
            for (CropDefinition.Crop crop : file.crops()) {
                if (!seen.add(crop.crop())) {
                    continue;
                }
                Active active = resolve(crop);
                if (active != null) {
                    out.add(active);
                }
            }
        }
        List<Active> frozen = List.copyOf(out);
        CACHE.put(colony.colonyId(), new Cached(placed, generation, frozen));
        return frozen;
    }

    /** The seed item and crop block of a crop, or null when either is missing or the block is no plain crop. */
    @Nullable
    private static Active resolve(CropDefinition.Crop crop) {
        if (!BuiltInRegistries.ITEM.containsKey(crop.seed()) || !BuiltInRegistries.BLOCK.containsKey(crop.crop())) {
            return null;
        }
        Block block = BuiltInRegistries.BLOCK.getValue(crop.crop());
        if (!(block instanceof CropBlock plant) || block instanceof EntityBlock) {
            return null;
        }
        return new Active(crop, BuiltInRegistries.ITEM.getValue(crop.seed()), plant);
    }

    /** The active crop that grows as {@code block}, or null when the block is no resource crop of this colony. */
    @Nullable
    public static Active byBlock(List<Active> active, Block block) {
        for (Active crop : active) {
            if (crop.block() == block) {
                return crop;
            }
        }
        return null;
    }

    /** The active crops that may grow in a field of {@code fieldLevel} and have a seed in storage, in order. */
    public static List<Active> sowable(MinecraftServer server, Colony colony, List<Active> active, int fieldLevel) {
        if (active.isEmpty()) {
            return List.of();
        }
        List<Active> out = new ArrayList<>();
        for (Active crop : active) {
            if (CropRules.eligible(crop.rule(), fieldLevel)
                    && ColonyStorage.count(server, colony.colonyId(), crop.target(1)) > 0) {
                out.add(crop);
            }
        }
        return out;
    }

    // --- the needs list --------------------------------------------------------------------

    /**
     * The needs lines for resource seeds: while some active crop may grow in one of the colony's fields, storage
     * holds no seed for any of those crops and none grows in a loaded resource cell, each such crop's
     * {@code keep}. Nothing when work sites are off (a Neran's own field is not known here).
     */
    public static List<Shortfall> shortfalls(ServerLevel level, Colony colony) {
        List<Active> active = activeFor(level, colony);
        if (active.isEmpty() || !level.dimension().equals(colony.dimension())
                || !WorkSiteWork.enabled(level, colony)) {
            return List.of();
        }
        MinecraftServer server = level.getServer();
        List<ColonyWorkSites.Site> fields = new ArrayList<>();
        int topLevel = 0;
        for (ColonyWorkSites.Site site : ColonyWorkSites.get(server).peek(colony.colonyId())) {
            if (WorkSites.FIELD.equals(site.kind())) {
                fields.add(site);
                topLevel = Math.max(topLevel, site.level());
            }
        }
        List<Active> eligible = new ArrayList<>();
        int stored = 0;
        for (Active crop : active) {
            if (CropRules.eligible(crop.rule(), topLevel)) {
                eligible.add(crop);
                stored += ColonyStorage.count(server, colony.colonyId(), crop.target(1));
            }
        }
        // The field scan runs only when storage holds no seed at all.
        boolean growing = !eligible.isEmpty() && stored <= 0 && growing(level, colony, fields, eligible);
        if (!CropRules.needsSeeds(!eligible.isEmpty(), stored, growing)) {
            return List.of();
        }
        List<Shortfall> out = new ArrayList<>(eligible.size());
        for (Active crop : eligible) {
            out.add(new Shortfall(crop.target(1), crop.rule().keep(), 0));
        }
        return out;
    }

    /** Whether any eligible crop stands in a loaded resource cell of a field it may grow in. */
    private static boolean growing(ServerLevel level, Colony colony, List<ColonyWorkSites.Site> fields,
            List<Active> eligible) {
        for (ColonyWorkSites.Site site : fields) {
            int half = site.activeSide() / 2;
            BlockPos centre = WorkSiteWork.fieldCentre(site);
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dz = -half; dz <= half; dz++) {
                for (int dx = -half; dx <= half; dx++) {
                    if (!CropRules.resourceCell(dx, dz, half)) {
                        continue;
                    }
                    cursor.set(centre.getX() + dx, centre.getY() + 1, centre.getZ() + dz);
                    if (!level.isLoaded(cursor) || !colony.contains(cursor)) {
                        continue;
                    }
                    Active crop = byBlock(eligible, level.getBlockState(cursor).getBlock());
                    if (crop != null && CropRules.eligible(crop.rule(), site.level())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // --- lifecycle -------------------------------------------------------------------------

    /** Forgets a colony's cache (the colony was dissolved or forgotten). */
    public static void forget(UUID colonyId) {
        CACHE.remove(colonyId);
    }

    /** Clears every cache. Called when the server stops. */
    public static void clearCaches() {
        CACHE.clear();
    }
}
