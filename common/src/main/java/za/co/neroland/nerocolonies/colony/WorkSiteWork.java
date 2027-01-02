package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ColonyStyle;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ai.profession.WorkGeometry;

/**
 * Work sites in the world: which building a workplace belongs to, finding and reserving the ground for
 * its quarry, field or animal pen, growing the site with the building, and the cells its workers fence and light.
 * The behaviours ({@code QuarryWork}, {@code FieldWork}) do the digging, farming and fencing; this class
 * holds the rules they share. See {@link WorkSites} for the geometry and {@link ColonyWorkSites} for the
 * store.
 *
 * <h2>Where a site may go</h2>
 *
 * <p>A site is created the first time a worker of its building needs one. Candidate centres are tried
 * nearest the building first. The whole reserve must lie inside the claim with every chunk loaded (nothing
 * is ever loaded for a site), at least {@value Construction#SITE_GAP} blocks clear of the owning building's
 * ground (its plot, or the plot its bigger levels will need, else its footprint), of every other
 * building's ground, of the active construction site and of every other site's reserve; and its level-1
 * area must pass the same checks the trade used for its own pit or field before work sites existed. When
 * no full reserve fits anywhere, a small one (the level-1 area and its rim) is tried, so a site always
 * exists where a pit or field could; it just never grows.
 *
 * <h2>What keeps off a site</h2>
 *
 * <p>New buildings, plots and hand-placed plans keep the same street gap from a reserve as from another
 * building ({@code Construction.overlapsStructure}); paths do not run through a reserve
 * ({@code Construction.groundAreas}). A site does <b>not</b> count as built-up ground
 * ({@code Construction.insideStructure} ignores it), so its own Miner may dig there.
 *
 * <p>A site whose building no longer stands is dropped from the store; the pit, field or pen stays in the
 * world as it is (a pen's gate is shut first, so nothing walks out).
 *
 * <h2>Pens</h2>
 *
 * <p>A pen's ring is whole: its way in holds a fence gate, in the colony style's look of
 * {@code minecraft:spruce_fence_gate} (or the gate that matches the style's fence), kept closed. When a pen
 * grows, its wider ring is laid in full before the old one is taken back, so the animals inside never have
 * a gap to leave by.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped is read or stored.
 */
public final class WorkSiteWork {

    /** The standard fence of a site; a colony style may swap it. */
    public static final Identifier FENCE = Identifier.withDefaultNamespace("spruce_fence");

    /** The standard gate of a pen; a colony style may swap it, or a style's fence may have a matching gate. */
    public static final Identifier FENCE_GATE = Identifier.withDefaultNamespace("spruce_fence_gate");

    /** Offsets tried around a building, nearest first; the sweep stops at the building's own limit. */
    private static final List<int[]> OFFSETS = WorkGeometry.ringOffsets(0, 40);

    /** Blocks searched past the street gap and the reserve's half side. */
    private static final int SEARCH_SPAN = 16;

    /** Candidates fully checked (ground reads) per call. */
    private static final int CHECKS_PER_CALL = 3;

    /** Candidates looked at per call, the cheap rectangle checks included. */
    private static final int CANDIDATES_PER_CALL = 96;

    /** Ticks to wait after a full search found nowhere. */
    private static final long RETRY_TICKS = 1200L;

    /** Ticks between sweeps of sites whose building is gone, per colony. Session-only. */
    private static final long PRUNE_TICKS = 600L;

    private static final Map<UUID, Long> LAST_PRUNE = new java.util.concurrent.ConcurrentHashMap<>();

    private WorkSiteWork() {
    }

    /** Forgets the session state of a dissolved colony. */
    public static void forget(UUID colonyId) {
        LAST_PRUNE.remove(colonyId);
    }

    /** Clears every session cache. Called when the server stops. */
    public static void clearCaches() {
        LAST_PRUNE.clear();
    }

    /**
     * Whether this colony keeps work sites: the feature is on, this is the colony's dimension, and it is
     * not the gallery sandbox (which keeps its session-only pits and fields and writes nothing here).
     */
    public static boolean enabled(ServerLevel level, Colony colony) {
        return sitesOn(level, colony);
    }

    /** Whether this colony keeps animal pens: work sites are on, and so are pens. */
    public static boolean pensEnabled(ServerLevel level, Colony colony) {
        return sitesOn(level, colony) && NeroColoniesConfig.ANIMAL_PENS_ENABLED.get();
    }

    private static boolean sitesOn(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        return server != null && NeroColoniesConfig.WORK_SITES_ENABLED.get()
                && level.dimension().equals(colony.dimension())
                && !ColonyLife.isSandbox(server, colony.colonyId());
    }

    // --- the owning building -------------------------------------------------------

    /**
     * The building a workplace belongs to.
     *
     * @param structure the finished building
     * @param look      its blueprint in the style it was built in
     * @param area      the ground it stands on now (its plot, else its footprint)
     * @param level     its level, clamped to the work-site levels
     */
    public record Owner(ColonyConstruction.Structure structure, Blueprint look, ColonyConstruction.PlotRect area,
            int level) {

        /** The middle of the building's ground, X. */
        public int centreX() {
            return this.area.origin().getX() + this.area.sizeX() / 2;
        }

        /** The middle of the building's ground, Z. */
        public int centreZ() {
            return this.area.origin().getZ() + this.area.sizeZ() / 2;
        }
    }

    /**
     * The finished building whose ground holds the workplace {@code anchor}, or null (a station in the
     * open). Read from {@link ColonyBuildings}' short-lived cache, so a just-upgraded building's level shows
     * within half a minute.
     *
     * <p>A trade's workplace is its building's access spot, which {@code Construction.accessSpot} picks in the
     * ring of cells just outside the footprint. So a building whose ground does not hold the anchor itself is
     * still its owner when the anchor touches that ground ({@value #ACCESS_MARGIN} block out); buildings keep a
     * street gap, so that ring belongs to one building only. Without this a building with no plot never got its
     * work site, and its Farmers and Miners fell back to a session field or pit that is rarely found in a
     * built-up colony, and stood at their posts.
     */
    @Nullable
    public static Owner ownerOf(ServerLevel level, Colony colony, BlockPos anchor) {
        List<ColonyBuildings.Placed> placed = ColonyBuildings.placed(level, colony);
        Owner owner = ownerOf(placed, anchor, 0);
        return owner != null ? owner : ownerOf(placed, anchor, ACCESS_MARGIN);
    }

    /** How far outside a building's ground its access spot may lie and still be that building's workplace. */
    private static final int ACCESS_MARGIN = 1;

    @Nullable
    private static Owner ownerOf(List<ColonyBuildings.Placed> placed, BlockPos anchor, int margin) {
        for (ColonyBuildings.Placed building : placed) {
            ColonyConstruction.Structure structure = building.structure();
            Blueprint look = building.blueprint();
            ColonyConstruction.PlotRect area = structure.area(look.width(structure.rotation()),
                    look.depth(structure.rotation()));
            int baseY = structure.origin().getY();
            if (!area.containsColumn(anchor.getX(), anchor.getZ(), margin) || anchor.getY() < baseY - 1
                    || anchor.getY() > baseY + look.height()) {
                continue;
            }
            return new Owner(structure, look, area, WorkSites.clampLevel(structure.level()));
        }
        return null;
    }

    /**
     * The ground a site keeps clear of: the building's plot, or the plot its bigger levels will need (a
     * building without a plot whose chain grows will want one), else its footprint.
     */
    private static ColonyConstruction.PlotRect siteGround(MinecraftServer server,
            ColonyConstruction.Structure structure, Blueprint look, ColonyConstruction.PlotRect area) {
        if (structure.plotOrNull() != null) {
            return area;
        }
        Plots.Reserve reserve = Construction.reserveFor(server, look);
        if (!Plots.grows(reserve, look)) {
            return area;
        }
        BlockPos corner = Plots.plotCorner(structure.origin(), reserve.width(), reserve.depth(), look.width(),
                look.depth(), structure.rotation());
        return new ColonyConstruction.PlotRect(corner,
                Plots.turnedWidth(reserve.width(), reserve.depth(), structure.rotation()),
                Plots.turnedDepth(reserve.width(), reserve.depth(), structure.rotation()));
    }

    /**
     * Whether the site owner key {@code packed} (a building corner) names {@code structure}: its corner, or
     * a corner inside its plot (an upgrade into the plot moves the building's corner).
     */
    static boolean owns(ColonyConstruction.Structure structure, long packed) {
        if (structure.origin().asLong() == packed) {
            return true;
        }
        ColonyConstruction.PlotRect plot = structure.plotOrNull();
        return plot != null && plot.containsColumn(BlockPos.getX(packed), BlockPos.getZ(packed), 0);
    }

    // --- the site -------------------------------------------------------------------

    /** The building's site of {@code kind}, or null when it has none yet. Drops sites of buildings that are gone. */
    @Nullable
    public static ColonyWorkSites.Site siteFor(ServerLevel level, Colony colony, String kind, Owner owner) {
        MinecraftServer server = level.getServer();
        ColonyWorkSites store = ColonyWorkSites.get(server);
        prune(level, colony, store);
        List<ColonyWorkSites.Site> sites = store.peek(colony.colonyId());
        if (sites == null) {
            return null;
        }
        long key = owner.structure().origin().asLong();
        for (ColonyWorkSites.Site site : sites) {
            if (site.kind().equals(kind) && owns(owner.structure(), site.owner())) {
                if (site.owner() != key) {
                    site.setOwner(key);
                    store.touch();
                }
                return site;
            }
        }
        return null;
    }

    /**
     * Drops the sites whose building no longer stands now, past the usual throttle: for a colony that has just
     * forgotten buildings whose blueprint is gone ({@link ColonyOrphans}). Gates are shut first.
     */
    static void pruneNow(ServerLevel level, Colony colony) {
        LAST_PRUNE.remove(colony.colonyId());
        prune(level, colony, ColonyWorkSites.get(level.getServer()));
    }

    /** Drops the sites whose building no longer stands, at most every {@value #PRUNE_TICKS} ticks per colony. */
    private static void prune(ServerLevel level, Colony colony, ColonyWorkSites store) {
        long now = level.getGameTime();
        Long last = LAST_PRUNE.get(colony.colonyId());
        if (last != null && now >= last && now - last < PRUNE_TICKS) {
            return;
        }
        LAST_PRUNE.put(colony.colonyId(), now);
        List<ColonyWorkSites.Site> sites = store.peek(colony.colonyId());
        if (sites == null || sites.isEmpty()) {
            return;
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(level.getServer()).peek(colony.colonyId());
        List<ColonyConstruction.Structure> structures = plan == null ? List.of() : plan.structures();
        for (ColonyWorkSites.Site site : List.copyOf(sites)) {
            boolean standing = false;
            for (ColonyConstruction.Structure structure : structures) {
                if (owns(structure, site.owner())) {
                    standing = true;
                    break;
                }
            }
            if (!standing) {
                closeGates(level, colony, site); // a pen left standing is left shut
                store.remove(colony.colonyId(), site); // the hole, field or pen stays in the world
            }
        }
    }

    /**
     * Grows a site to its building's level (capped by its reserve; never shrinks). For a quarry or field the
     * fence the colony laid around the old, smaller area goes back to storage first, so the wider ring can be
     * laid. A pen keeps its old ring until the wider one is whole (see {@link #takeBackRetired}).
     */
    public static void refresh(ServerLevel level, Colony colony, ColonyWorkSites.Site site, Owner owner) {
        int old = site.level();
        if (WorkSites.nextLevel(old, owner.level(), site.maxLevel()) <= old) {
            return;
        }
        if (!WorkSites.gated(site.kind())) {
            takeBackRing(level, colony, site, old);
        }
        site.raiseTo(owner.level());
        ColonyWorkSites.get(level.getServer()).touch();
    }

    /** Where a search for a site has got to. Session-only, kept per worker. */
    public static final class Search {
        private int cursor;
        private boolean small;
        private long retryAt;

        public void reset() {
            this.cursor = 0;
            this.small = false;
            this.retryAt = 0L;
        }

        /** Whether a search may run at {@code gameTime}. */
        public boolean due(long gameTime) {
            return gameTime >= this.retryAt;
        }
    }

    /**
     * Looks for ground for the building's site of {@code kind}, a few candidates per call. {@code accept}
     * is the trade's own test of a candidate's level-1 area. Returns the new, stored site, or null.
     */
    @Nullable
    public static ColonyWorkSites.Site search(ServerLevel level, Colony colony, String kind, Owner owner,
            Search search, Predicate<ColonyWorkSites.Site> accept) {
        long now = level.getGameTime();
        if (!search.due(now)) {
            return null;
        }
        MinecraftServer server = level.getServer();
        UUID id = colony.colonyId();
        ColonyWorkSites store = ColonyWorkSites.get(server);
        List<ColonyWorkSites.Site> existing = store.peek(id);
        if (existing != null && existing.size() >= ColonyWorkSites.MAX_SITES) {
            search.retryAt = now + RETRY_TICKS;
            return null;
        }
        int side = search.small ? WorkSites.smallReserveSide(kind) : WorkSites.fullReserveSide(kind);
        ColonyConstruction.PlotRect ground = siteGround(server, owner.structure(), owner.look(), owner.area());
        int centreX = ground.origin().getX() + ground.sizeX() / 2;
        int centreZ = ground.origin().getZ() + ground.sizeZ() / 2;
        int maxRing = Math.max(ground.sizeX(), ground.sizeZ()) / 2 + side / 2 + Construction.SITE_GAP + SEARCH_SPAN;
        List<ColonyConstruction.PlotRect> buildings = keepClear(server, id);
        List<ColonyConstruction.PlotRect> reserves = reserves(server, id);
        int checks = 0;
        int looked = 0;
        while (checks < CHECKS_PER_CALL && looked < CANDIDATES_PER_CALL) {
            if (search.cursor >= OFFSETS.size() || ring(OFFSETS.get(search.cursor)) > maxRing) {
                search.cursor = 0;
                if (!search.small) {
                    search.small = true; // no room for a site that grows: try one that does not
                } else {
                    search.small = false;
                    search.retryAt = now + RETRY_TICKS;
                }
                return null;
            }
            int[] offset = OFFSETS.get(search.cursor++);
            looked++;
            int x0 = centreX + offset[0] - side / 2;
            int z0 = centreZ + offset[1] - side / 2;
            if (!Plots.apart(x0, z0, side, side, ground.origin().getX(), ground.origin().getZ(), ground.sizeX(),
                    ground.sizeZ(),
                    Construction.SITE_GAP) || !clearOf(buildings, x0, z0, side) || !clearOf(reserves, x0, z0, side)) {
                continue;
            }
            if (za.co.neroland.nerocolonies.colony.walls.Walls.overlaps(server, colony.colonyId(), x0, z0, side, side)) {
                continue;
            }
            checks++;
            int middleX = x0 + side / 2;
            int middleZ = z0 + side / 2;
            if (!level.hasChunk(middleX >> 4, middleZ >> 4)) {
                continue;
            }
            int groundY = Construction.groundAt(level, middleX, middleZ) - 1;
            if (!columnsInClaim(level, colony, x0, z0, side, groundY)) {
                continue;
            }
            ColonyWorkSites.Site candidate = new ColonyWorkSites.Site(kind, owner.structure().origin().asLong(),
                    new ColonyConstruction.PlotRect(new BlockPos(x0, groundY, z0), side, side), 1);
            if (!accept.test(candidate)) {
                continue;
            }
            candidate.raiseTo(owner.level());
            search.cursor = 0;
            search.small = false;
            if (!store.add(id, candidate)) {
                search.retryAt = now + RETRY_TICKS;
                return null;
            }
            return candidate;
        }
        return null;
    }

    /**
     * The ground a new site keeps clear of besides other sites: every building's ground and the active
     * site's ({@code Construction.buildingAreas}), plus the plot each standing building without one will
     * want for its bigger levels, so a site never blocks a neighbour's upgrade.
     */
    private static List<ColonyConstruction.PlotRect> keepClear(MinecraftServer server, UUID colonyId) {
        List<ColonyConstruction.PlotRect> out = new ArrayList<>(Construction.buildingAreas(server, colonyId));
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colonyId);
        if (plan == null) {
            return out;
        }
        for (ColonyConstruction.Structure structure : plan.structures()) {
            if (structure.plotOrNull() != null) {
                continue; // its plot is already in the building areas
            }
            Blueprint look = ColonyStyles.look(server, structure.blueprint(), structure.styleOrNull());
            if (look == null) {
                continue;
            }
            ColonyConstruction.PlotRect area = structure.area(look.width(structure.rotation()),
                    look.depth(structure.rotation()));
            ColonyConstruction.PlotRect ground = siteGround(server, structure, look, area);
            if (ground != area) {
                out.add(ground);
            }
        }
        return out;
    }

    private static int ring(int[] offset) {
        return Math.max(Math.abs(offset[0]), Math.abs(offset[1]));
    }

    /** Whether a square at {@code (x, z)} keeps the street gap from every rectangle given. */
    private static boolean clearOf(List<ColonyConstruction.PlotRect> areas, int x, int z, int side) {
        for (ColonyConstruction.PlotRect area : areas) {
            if (!Plots.apart(x, z, side, side, area.origin().getX(), area.origin().getZ(), area.sizeX(),
                    area.sizeZ(), Construction.SITE_GAP)) {
                return false;
            }
        }
        return true;
    }

    /** Whether a square of ground is in the claim, loaded and clear of every building, plot, work site and mine. */
    public static boolean clearGround(ServerLevel level, Colony colony, int x, int y, int z, int side) {
        MinecraftServer server = level.getServer();
        return columnsInClaim(level, colony, x, z, side, y) && clearOf(keepClear(server, colony.colonyId()), x, z, side)
                && clearOf(reserves(server, colony.colonyId()), x, z, side)
                && !za.co.neroland.nerocolonies.colony.walls.Walls.overlaps(server, colony.colonyId(), x, z, side, side);
    }

    /** Every column of the square inside the claim and in a loaded chunk. */
    private static boolean columnsInClaim(ServerLevel level, Colony colony, int x0, int z0, int side, int y) {
        for (int dx = 0; dx < side; dx++) {
            for (int dz = 0; dz < side; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                if (!colony.contains(new BlockPos(x, y, z)) || !level.hasChunk(x >> 4, z >> 4)) {
                    return false;
                }
            }
        }
        return true;
    }

    // --- reservation ---------------------------------------------------------------

    /** Every work-site reserve of the colony (none for a colony without sites). */
    public static List<ColonyConstruction.PlotRect> reserves(@Nullable MinecraftServer server,
            @Nullable UUID colonyId) {
        if (server == null || colonyId == null) {
            return List.of();
        }
        List<ColonyWorkSites.Site> sites = ColonyWorkSites.get(server).peek(colonyId);
        ColonyConstruction.PlotRect mine = za.co.neroland.nerocolonies.colony.mine.MineSites.reserve(server, colonyId);
        if (mine == null && (sites == null || sites.isEmpty())) {
            return List.of();
        }
        List<ColonyConstruction.PlotRect> out = new ArrayList<>();
        if (mine != null) {
            out.add(mine);
        }
        if (sites == null) {
            return out;
        }
        for (ColonyWorkSites.Site site : sites) {
            out.add(site.reserve());
        }
        return out;
    }

    /**
     * Whether a rectangle of ground (minimum corner {@code (x, z)}, size), widened by {@code gap}, touches a
     * work-site reserve of the colony.
     */
    static boolean overlapsReserve(MinecraftServer server, UUID colonyId, int x, int z, int sizeX, int sizeZ,
            int gap) {
        for (ColonyConstruction.PlotRect reserve : reserves(server, colonyId)) {
            if (!Plots.apart(x, z, sizeX, sizeZ, reserve.origin().getX(), reserve.origin().getZ(), reserve.sizeX(),
                    reserve.sizeZ(), gap)) {
                return true;
            }
        }
        return za.co.neroland.nerocolonies.colony.walls.Walls.overlaps(server, colonyId, x, z, sizeX, sizeZ);
    }

    // --- positions -------------------------------------------------------------------

    /** The active area's minimum corner, Y the ground block (a quarry's top layer). */
    public static BlockPos activeCorner(ColonyWorkSites.Site site) {
        BlockPos origin = site.reserve().origin();
        int offset = site.activeOffset();
        return new BlockPos(origin.getX() + offset, origin.getY(), origin.getZ() + offset);
    }

    /** A field's centre (its water), Y the ground block. */
    public static BlockPos fieldCentre(ColonyWorkSites.Site site) {
        int half = site.activeSide() / 2;
        return activeCorner(site).offset(half, 0, half);
    }

    /** One step of fencing: a ring column (a post, or a pen's gate), or the light on a corner post. */
    public record Dress(int x, int z, boolean light, boolean gate) {
    }

    /** The open ring column (the way in), in world X and Z. */
    public static int[] gateColumn(ColonyWorkSites.Site site, Owner owner) {
        return gateColumn(site, site.level(), owner);
    }

    private static int[] gateColumn(ColonyWorkSites.Site site, int level, Owner owner) {
        BlockPos corner = cornerAt(site, level);
        int side = WorkSites.side(site.kind(), level);
        int[] gate = WorkSites.gate(site.kind(), side, owner.centreX() - corner.getX(),
                owner.centreZ() - corner.getZ());
        return new int[] {corner.getX() + gate[0], corner.getZ() + gate[1]};
    }

    /**
     * The fencing order at the site's level: every ring column but the way in (a pen's way in gets its gate,
     * in ring order), then the four corner lights.
     */
    public static List<Dress> dressOrder(ColonyWorkSites.Site site, Owner owner) {
        BlockPos corner = activeCorner(site);
        int side = site.activeSide();
        int[] gate = gateColumn(site, owner);
        boolean gated = WorkSites.gated(site.kind());
        List<Dress> out = new ArrayList<>();
        for (int[] cell : WorkSites.ring(side)) {
            int x = corner.getX() + cell[0];
            int z = corner.getZ() + cell[1];
            boolean way = x == gate[0] && z == gate[1];
            if (!way) {
                out.add(new Dress(x, z, false, false));
            } else if (gated) {
                out.add(new Dress(x, z, false, true));
            }
        }
        for (int[] cell : WorkSites.corners(side)) {
            out.add(new Dress(corner.getX() + cell[0], corner.getZ() + cell[1], true, false));
        }
        return out;
    }

    /** How many steps of {@link #dressOrder} are ring columns (the rest are the four lights). */
    public static int ringSteps(ColonyWorkSites.Site site) {
        int ring = 4 * (site.activeSide() + 1);
        return WorkSites.gated(site.kind()) ? ring : ring - 1;
    }

    /**
     * The Beastkeeper's test of a candidate pen: flat, dry ground. Every column of its level-1 area and ring
     * is loaded, in the claim, clear of buildings and the active site, with no fluid at or above the ground;
     * every ring column's ground is within a block of the site's ground (so a post stands there); and enough
     * of the area (the field share) is solid ground at that height with air or clearable vegetation on top.
     */
    public static boolean goodPen(ServerLevel level, Colony colony, ColonyWorkSites.Site site) {
        MinecraftServer server = level.getServer();
        BlockPos corner = activeCorner(site);
        int side = site.activeSide();
        int y = site.reserve().origin().getY();
        int good = 0;
        for (int dx = -1; dx <= side; dx++) {
            for (int dz = -1; dz <= side; dz++) {
                int x = corner.getX() + dx;
                int z = corner.getZ() + dz;
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    return false;
                }
                int groundY = Construction.groundAt(level, x, z) - 1;
                BlockPos top = new BlockPos(x, groundY, z);
                if (!colony.contains(top) || !colony.contains(top.above())) {
                    return false;
                }
                if (!level.getFluidState(top).isEmpty() || !level.getFluidState(top.above()).isEmpty()) {
                    return false; // dry ground only
                }
                if ((dx & 1) == 0 && (dz & 1) == 0 && (Construction.insideStructure(server, colony.colonyId(), top, 1)
                        || Construction.insideActiveSite(server, colony.colonyId(), top))) {
                    return false;
                }
                BlockState ground = level.getBlockState(top);
                if (Construction.offLimits(ground) || ground.hasBlockEntity()) {
                    return false;
                }
                boolean flat = Math.abs(groundY - y) <= 1;
                if (!WorkSites.inside(side, dx, dz)) {
                    if (!flat) {
                        return false; // a post could not stand in this ring column
                    }
                    continue;
                }
                if (flat && solid(level, top) && mayTake(level, top.above())) {
                    good++;
                }
            }
        }
        return WorkGeometry.acceptField(good, side * side);
    }

    /** A pen's centre, Y the ground block. */
    public static BlockPos penCentre(ColonyWorkSites.Site site) {
        int half = site.activeSide() / 2;
        return activeCorner(site).offset(half, 0, half);
    }

    /** Whether a column lies inside the site's active area. */
    public static boolean insideActive(ColonyWorkSites.Site site, int x, int z) {
        BlockPos corner = activeCorner(site);
        return WorkSites.inside(site.activeSide(), x - corner.getX(), z - corner.getZ());
    }

    /** The colony's gate standing in a ring column, or null. */
    @Nullable
    public static BlockPos gateAt(ServerLevel level, ColonyWorkSites.Site site, int x, int z, Block gate) {
        return fenceAt(level, site, x, z, gate);
    }

    /** The colony's pen gate in its way-in column at the site's level, or null when it is not set yet. */
    @Nullable
    public static BlockPos penGate(ServerLevel level, Colony colony, ColonyWorkSites.Site site, Owner owner) {
        int[] gate = gateColumn(site, owner);
        return gateAt(level, site, gate[0], gate[1], gateBlock(level.getServer(), colony.colonyId()));
    }

    /**
     * Whether the ring at the site's level is whole: every ring column holds the colony's fence, or (on a
     * pen) its gate. Only a whole pen is herded into.
     */
    public static boolean ringWhole(ServerLevel level, Colony colony, ColonyWorkSites.Site site) {
        MinecraftServer server = level.getServer();
        Block fence = fenceBlock(server, colony.colonyId());
        Block gate = gateBlock(server, colony.colonyId());
        BlockPos corner = activeCorner(site);
        for (int[] cell : WorkSites.ring(site.activeSide())) {
            int x = corner.getX() + cell[0];
            int z = corner.getZ() + cell[1];
            if (!level.isLoaded(new BlockPos(x, site.reserve().origin().getY(), z))) {
                return false;
            }
            if (fenceAt(level, site, x, z, fence) == null && gateAt(level, site, x, z, gate) == null) {
                return false;
            }
        }
        return true;
    }

    /** Opens or shuts the colony's own gate at {@code pos}; any other block is left alone. */
    public static void setGateOpen(ServerLevel level, Colony colony, BlockPos pos, boolean open) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(gateBlock(level.getServer(), colony.colonyId()))
                || !state.hasProperty(BlockStateProperties.OPEN) || !colony.contains(pos)
                || state.getValue(BlockStateProperties.OPEN) == open) {
            return;
        }
        level.setBlock(pos, state.setValue(BlockStateProperties.OPEN, open), Block.UPDATE_ALL);
    }

    /**
     * Shuts every open gate of the colony's in a pen's rings (the current one, and any old one still
     * standing). Loaded ground only; nothing is loaded for it.
     */
    static void closeGates(ServerLevel level, Colony colony, ColonyWorkSites.Site site) {
        if (!WorkSites.gated(site.kind()) || !level.dimension().equals(colony.dimension())) {
            return;
        }
        Block gate = gateBlock(level.getServer(), colony.colonyId());
        int from = site.retiring() > 0 ? site.retiring() : site.level();
        for (int ringLevel = from; ringLevel <= site.level(); ringLevel++) {
            BlockPos corner = cornerAt(site, ringLevel);
            for (int[] cell : WorkSites.ring(WorkSites.side(site.kind(), ringLevel))) {
                BlockPos pos = gateAt(level, site, corner.getX() + cell[0], corner.getZ() + cell[1], gate);
                if (pos != null) {
                    setGateOpen(level, colony, pos, false);
                }
            }
        }
    }

    /**
     * Shuts every pen gate of a colony that is being dissolved or forgotten, while its record can still be
     * read. A colony already gone, or in an unloaded dimension, is left as it is.
     */
    public static void closeGates(MinecraftServer server, UUID colonyId) {
        Colony colony = ColonyState.get(server).colony(colonyId);
        List<ColonyWorkSites.Site> sites = ColonyWorkSites.get(server).peek(colonyId);
        if (colony == null || sites == null) {
            return;
        }
        ServerLevel level = server.getLevel(colony.dimension());
        if (level == null) {
            return;
        }
        for (ColonyWorkSites.Site site : List.copyOf(sites)) {
            closeGates(level, colony, site);
        }
    }

    /**
     * A pen's old rings, once its current ring is whole: every ring from {@code retiring} up to the level
     * below the current one goes back to storage, gate and lights included.
     *
     * @return whether anything was taken back
     */
    public static boolean takeBackRetired(ServerLevel level, Colony colony, ColonyWorkSites.Site site) {
        if (site.retiring() <= 0 || !ringWhole(level, colony, site)) {
            return false;
        }
        for (int old = site.retiring(); old < site.level(); old++) {
            takeBackRing(level, colony, site, old);
        }
        site.setRetiring(0);
        ColonyWorkSites.get(level.getServer()).touch();
        return true;
    }

    private static BlockPos cornerAt(ColonyWorkSites.Site site, int level) {
        BlockPos origin = site.reserve().origin();
        int side = WorkSites.side(site.kind(), level);
        int offset = WorkSites.offset(Math.min(site.reserve().sizeX(), site.reserve().sizeZ()), side);
        return new BlockPos(origin.getX() + offset, origin.getY(), origin.getZ() + offset);
    }

    /**
     * The heights a fence post may stand at in a ring column: one above the site's ground block first, then
     * one higher, then the ground block's own height (ground a little lower there).
     */
    public static int[] fenceHeights(ColonyWorkSites.Site site) {
        int y = site.reserve().origin().getY();
        return new int[] {y + 1, y + 2, y};
    }

    /** The colony's fence post standing in a ring column, or null. */
    @Nullable
    public static BlockPos fenceAt(ServerLevel level, ColonyWorkSites.Site site, int x, int z, Block fence) {
        for (int y : fenceHeights(site)) {
            BlockPos pos = new BlockPos(x, y, z);
            if (level.isLoaded(pos) && level.getBlockState(pos).is(fence)) {
                return pos;
            }
        }
        return null;
    }

    /**
     * Where a fence post may be put in a ring column, or null: in the claim, into air or clearable
     * vegetation (never a log, never protected, never a block entity, no fluid), on solid ground.
     */
    @Nullable
    public static BlockPos fenceSpot(ServerLevel level, Colony colony, ColonyWorkSites.Site site, int x, int z) {
        for (int y : fenceHeights(site)) {
            BlockPos pos = new BlockPos(x, y, z);
            if (!level.isLoaded(pos) || !colony.contains(pos)) {
                continue;
            }
            if (mayTake(level, pos) && solid(level, pos.below())) {
                return pos;
            }
        }
        return null;
    }

    /** Air, or vegetation the colony may clear (not a log), with no fluid, nothing protected, no block entity. */
    public static boolean mayTake(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!level.getFluidState(pos).isEmpty()) {
            return false;
        }
        if (state.isAir()) {
            return true;
        }
        return state.is(Construction.VEGETATION) && !state.is(BlockTags.LOGS) && !Construction.offLimits(state)
                && !state.hasBlockEntity() && level.getBlockEntity(pos) == null;
    }

    private static boolean solid(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.canBeReplaced() && level.getFluidState(pos).isEmpty();
    }

    /** Whether a block is a light the colony puts on its posts. */
    public static boolean isLight(BlockState state) {
        return state.is(Blocks.LANTERN) || state.is(Blocks.TORCH);
    }

    /**
     * Takes the colony's fence posts (and the lights on them) of the ring at {@code oldLevel} back into
     * storage: only a block that is the colony's fence block, standing in a ring column of that level.
     */
    static void takeBackRing(ServerLevel level, Colony colony, ColonyWorkSites.Site site, int oldLevel) {
        Block fence = fenceBlock(level.getServer(), colony.colonyId());
        Block gate = gateBlock(level.getServer(), colony.colonyId());
        boolean gated = WorkSites.gated(site.kind());
        BlockPos corner = cornerAt(site, oldLevel);
        for (int[] cell : WorkSites.ring(WorkSites.side(site.kind(), oldLevel))) {
            int x = corner.getX() + cell[0];
            int z = corner.getZ() + cell[1];
            BlockPos post = fenceAt(level, site, x, z, fence);
            if (post == null && gated) {
                post = gateAt(level, site, x, z, gate);
            }
            if (post == null || !colony.contains(post)) {
                continue;
            }
            BlockPos top = post.above();
            BlockState light = level.getBlockState(top);
            if (isLight(light)) {
                Construction.breakToStorage(level, colony, top, light);
            }
            Construction.breakToStorage(level, colony, post, level.getBlockState(post));
        }
    }

    // --- materials -------------------------------------------------------------------

    /** The fence a site is fenced with in this colony's style. */
    public static Block fenceBlock(MinecraftServer server, UUID colonyId) {
        Identifier id = FENCE;
        Identifier style = ColonyStyles.styleOf(server, colonyId);
        if (style != null) {
            ColonyStyle found = ColonyDefinitions.stylesForServer(server).get(style);
            Identifier swapped = found == null ? null : found.blocks().get(FENCE);
            if (swapped != null && BuiltInRegistries.BLOCK.containsKey(swapped)) {
                id = swapped;
            }
        }
        return BuiltInRegistries.BLOCK.containsKey(id) ? BuiltInRegistries.BLOCK.getValue(id) : Blocks.SPRUCE_FENCE;
    }

    /**
     * The gate a pen is closed with in this colony's style: the style's swap for
     * {@code minecraft:spruce_fence_gate} if it names one; else the gate that matches the style's fence
     * ({@code <fence>_gate}) if one is registered; else the spruce gate.
     */
    public static Block gateBlock(MinecraftServer server, UUID colonyId) {
        Identifier style = ColonyStyles.styleOf(server, colonyId);
        if (style != null) {
            ColonyStyle found = ColonyDefinitions.stylesForServer(server).get(style);
            Identifier swapped = found == null ? null : found.blocks().get(FENCE_GATE);
            if (swapped != null && isGate(swapped)) {
                return BuiltInRegistries.BLOCK.getValue(swapped);
            }
        }
        Identifier fence = BuiltInRegistries.BLOCK.getKey(fenceBlock(server, colonyId));
        Identifier matching = Identifier.fromNamespaceAndPath(fence.getNamespace(), fence.getPath() + "_gate");
        if (isGate(matching)) {
            return BuiltInRegistries.BLOCK.getValue(matching);
        }
        return isGate(FENCE_GATE) ? BuiltInRegistries.BLOCK.getValue(FENCE_GATE) : Blocks.SPRUCE_FENCE_GATE;
    }

    private static boolean isGate(Identifier id) {
        return BuiltInRegistries.BLOCK.containsKey(id)
                && BuiltInRegistries.BLOCK.getValue(id) instanceof FenceGateBlock;
    }

    /**
     * A closed gate of {@code gate} for the way-in column {@code way} (offset from the active area's corner)
     * of a ring around an area of side {@code activeSide}, facing out of the ring.
     */
    public static BlockState closedGate(Block gate, int activeSide, int[] way) {
        BlockState state = gate.defaultBlockState();
        Direction facing;
        if (WorkSites.gateFacesNorthSouth(activeSide, way)) {
            facing = way[1] < 0 ? Direction.NORTH : Direction.SOUTH;
        } else {
            facing = way[0] < 0 ? Direction.WEST : Direction.EAST;
        }
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (state.hasProperty(BlockStateProperties.OPEN)) {
            state = state.setValue(BlockStateProperties.OPEN, false);
        }
        return state;
    }

    /** {@link #closedGate(Block, int, int[])} for the site's way-in column, given in world X and Z. */
    public static BlockState closedGate(Block gate, ColonyWorkSites.Site site, int x, int z) {
        BlockPos corner = activeCorner(site);
        return closedGate(gate, site.activeSide(), new int[] {x - corner.getX(), z - corner.getZ()});
    }

    /** The storage item one block of {@code block} takes, or null when the block has no item. */
    @Nullable
    public static ItemTarget itemFor(Block block) {
        Item item = block.asItem();
        if (item == Items.AIR) {
            return null;
        }
        return new ItemTarget(Optional.of(BuiltInRegistries.ITEM.getKey(item)), Optional.empty(), 1);
    }
}
