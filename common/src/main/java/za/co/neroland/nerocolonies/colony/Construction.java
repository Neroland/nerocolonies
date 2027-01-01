package za.co.neroland.nerocolonies.colony;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.plan.PlanBlocks;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.colony.designs.DesignBlueprints;
import za.co.neroland.nerocolonies.colony.designs.DesignCosts;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.ItemTarget;
import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * Colony construction: the colony picks a blueprint, picks a spot inside its own claim, clears the
 * land and lays the building out a few blocks at a time.
 *
 * <h2>What gets built, in order</h2>
 *
 * <ol>
 *   <li>A building the owner or a Chief placed with the Colony Planner, oldest first.</li>
 *   <li>An upgrade of a standing building whose blueprint names an {@code upgrade_to} the colony's
 *       stage allows.</li>
 *   <li>The highest-priority blueprint the colony is eligible for, at the best site the bounded
 *       search finds.</li>
 * </ol>
 *
 * <h2>Stages</h2>
 *
 * <p>A blueprint needs the colony to have reached its {@code stage}. While a colony is
 * {@link ColonyStage#FOUNDING} only the Starter Works are eligible, and they build <b>only from
 * materials the player supplies</b>: nothing is fabricated from scrap, so the first four buildings
 * are the player's contribution, and they wait for a Colony Depot or Storage Crate to keep those
 * materials in. From {@link ColonyStage#SETTLED} on, everything builds slowly from scrap
 * ({@code constructionUnsuppliedFactor}) or at full speed when its materials are in colony storage,
 * and the whole rate scales with colony size (see {@link Growth}), with professional Builders on
 * site and with {@code SPEED} modules in the beacon.
 *
 * <p><b>Mod buildings</b> (since 1.0.0, see {@link za.co.neroland.nerocolonies.content.ModBuildingRules})
 * are supply-only at every stage, like the Starter Works while founding: never from scrap. One is started
 * only when colony storage holds its whole bill ({@link #awaitingBill}); until then the planner passes it
 * over, so it never stands at the head of the queue. They are never Starter Works, so they never hold a
 * stage back.
 *
 * <h2>Materials stay in storage until they are used</h2>
 *
 * <p>A building's materials are not taken all at once. They stay in colony storage, where players can
 * see and take them, and each cycle takes only the share the blocks laid that cycle used
 * ({@link #remainingMaterials}). A building is <em>supplied</em> while storage holds everything it
 * still needs; take some out and it is short again, the needs list asks for it again, and the
 * Starter Works pause (later buildings fall back to the slow scrap rate). Builds started before this
 * rule paid up front and keep their {@code supplied} flag.
 *
 * <h2>Where it may build</h2>
 *
 * <ul>
 *   <li>Inside the claim, re-checked per cell.</li>
 *   <li>On ground flat to within two blocks once vegetation is ignored. Natural blocks in the way
 *       (tag {@code nerocolonies:clearable}) are cleared first and their drops go to colony storage;
 *       anything in {@code nerocolonies:protected}, any block entity, and any block of another
 *       finished structure is never touched.</li>
 *   <li>At least {@value #SITE_GAP} blocks from every other structure, so every building keeps a
 *       street around it — the access corridor.</li>
 *   <li>On ground from {@code buildHeightBelow} under the beacon to {@code buildHeightAbove} over it (since
 *       2.0.0). The planner looks near the beacon's own height first, and takes a site well above or below it
 *       only when the colony can walk there from the beacon, by a path or up a stairway it can build. A plan
 *       placed by hand needs no way.</li>
 *   <li>Turned so its front faces the beacon, when the blueprint allows it.</li>
 * </ul>
 *
 * <h2>Safety</h2>
 *
 * <p>A block is never placed into a cell where any living thing stands; Nerans in the way are moved
 * to the site's access spot just outside the footprint, which is also where the builder stands.
 * When a building with an interior is finished, a bounded flood fill checks it can be walked into
 * from the access spot; if not, a doorway is opened in the face nearest that spot.
 *
 * <h2>Catch-up</h2>
 *
 * <p>{@link #catchUp} advances credit only and places nothing; see the history of this class for
 * why a backlog is never laid on the tick a chunk loads.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Plans do not record who placed them.
 */
public final class Construction {

    /** The job id a Neran carries while it is the site builder (a role, reassigned each cycle). */
    public static final Identifier BUILDER_JOB =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "build");

    /** The Builder profession, whose members speed construction up by being on site. */
    public static final Identifier BUILDER_PROFESSION =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "builder");

    /** Natural blocks a site may be cleared of. */
    public static final TagKey<Block> CLEARABLE = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "clearable"));

    /** The part of {@link #CLEARABLE} that sits on top of the ground (trees, plants, snow). */
    public static final TagKey<Block> VEGETATION = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "clearable_vegetation"));

    /** Blocks the colony never breaks, whatever else they are. */
    public static final TagKey<Block> PROTECTED = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "protected"));

    /**
     * Trees that are alive in another mod's sense: logs, wood and leaves the colony leaves standing. Every
     * entry is optional, so the tag is empty without such a mod.
     */
    public static final TagKey<Block> LIVING_TREES = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "living_trees"));

    private static final int CANDIDATES_PER_CYCLE = 8;
    private static final int BLUEPRINTS_PER_CYCLE = 2;
    private static final int SEARCH_COOLDOWN_CYCLES = 10;

    /** Street left around every structure: the access corridor. */
    static final int SITE_GAP = 2;

    /**
     * How far above or below the beacon the first look for a site goes. Only when that finds nothing does the
     * planner look at the whole of {@code buildHeightAbove} and {@code buildHeightBelow} (since 2.0.0).
     */
    static final int NEAR_HEIGHT = 4;

    /** Ground height difference tolerated across a footprint (bumps are cleared). */
    private static final int FLATNESS = 2;

    /** Free bunks below which a housing blueprint becomes eligible. */
    private static final int HOUSING_HEADROOM = 2;

    private static final int CATCH_UP_CREDIT_CYCLES = 4;
    private static final int MAX_CELLS_PER_CYCLE = 256;

    /** Clear cells examined per cycle. */
    private static final int MAX_CLEAR_CELLS_PER_CYCLE = 64;

    /** Band cells looked at for fluid per construction cycle (since 1.0.0). */
    private static final int MAX_FLUID_CELLS_PER_CYCLE = 128;

    /** Fluid cells taken away per construction cycle at most, so a flooded site never starves the build. */
    private static final int MAX_FLUID_CLEARS_PER_CYCLE = 16;

    /** Builders within this distance of the access spot count as on site. */
    private static final double BUILDER_RANGE_SQR = 64.0D;

    /** Speed added per Builder on site, and the most Builders that count. */
    private static final double BUILDER_BONUS = 0.5D;

    /**
     * When a Neran last laid a block of each colony's build by hand, in game time. Session-only:
     * while it is recent the construction cycle banks credit and leaves the laying to the Nerans on
     * site ({@link #placeByHand}); with nobody there (an unloaded site, a quiet colony) the cycle
     * lays the blocks itself, as before.
     */
    private static final java.util.Map<SiteKey, Long> HAND_WORK = new java.util.concurrent.ConcurrentHashMap<>();

    /** Own designs that stand still because storage lacks their next block (since 2.0.0). Session-only. */
    private static final java.util.Set<SiteKey> WAITING = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** One build site of one colony, by the build's minimum corner. Session memory only. */
    private record SiteKey(UUID colony, long origin) {
    }

    /** Old-level cells looked at for taking down per construction cycle, during an upgrade (since 1.0.3). */
    private static final int MAX_TAKE_DOWN_CELLS_PER_CYCLE = 64;

    /** Old-level blocks taken down per construction cycle at most, during an upgrade (since 1.0.3). */
    private static final int MAX_TAKE_DOWNS_PER_CYCLE = 32;
    private static final int MAX_COUNTED_BUILDERS = 4;

    /** Flood-fill bound for the entrance check. */
    private static final int ENTRANCE_FILL_LIMIT = 4096;

    private Construction() {
    }

    // --- session state ------------------------------------------------------

    /** One colony's site-search state, owned by its beacon. Never saved. */
    public static final class State {

        private int candidateCursor = 1;
        /** Eligible blueprints skipped because a whole sweep found no site for them. */
        private int blueprintOffset;
        private int cooldown;
        private boolean hadSite;
        private boolean sweptOut;
        /** Per build site (by its corner): where its clearing, fluid and take-down passes stand. */
        private final java.util.Map<Long, SiteMemory> sites = new java.util.HashMap<>();
        private IdleReason status = IdleReason.NOTHING_NEEDED;

        SiteMemory site(ColonyConstruction.Plan.Build build) {
            SiteMemory memory = this.sites.get(build.origin().asLong());
            if (memory == null || !build.active().equals(memory.blueprint)) {
                memory = new SiteMemory(build.active());
                this.sites.put(build.origin().asLong(), memory);
            }
            return memory;
        }

        void forgetSite(BlockPos origin) {
            this.sites.remove(origin.asLong());
        }

        public IdleReason status() {
            return this.status;
        }

        public void restart() {
            this.candidateCursor = 1;
            this.blueprintOffset = 0;
            this.cooldown = 0;
            this.sweptOut = false;
        }
    }

    /** One build site's passes. Never saved: after a restart each pass simply starts again. */
    static final class SiteMemory {
        /** The blueprint the site is building; a different build on the same corner starts afresh. */
        private final Identifier blueprint;
        private int clearCursor;
        /** Where the fluid pass stands in the site's band; wraps round for the whole build. */
        private int fluidCursor;
        /** The old level's cells the new one leaves empty, top first; computed once per upgrade. */
        @Nullable
        private List<BlockPos> takeDown;
        private int takeDownCursor;

        SiteMemory(Identifier blueprint) {
            this.blueprint = blueprint;
        }

        /** Whether every old-level block the new level does not replace has been dealt with. */
        boolean takenDown() {
            return this.takeDown != null && this.takeDownCursor >= this.takeDown.size();
        }
    }

    /** What the construction loop is doing, as the beacon shows it. Ordinal is synced: append only. */
    public enum IdleReason {
        BUILDING, DISABLED, WORK_STOPPED, LIFE_SUPPORT, NO_COLONISTS, CAP_REACHED, NOTHING_NEEDED,
        NO_SITE, AWAITING_MATERIALS, NO_STORAGE
    }

    /** Snapshot of one colony's build progress, read once per beacon tick. */
    public record Readout(int percent, int built, boolean supplied) {
        public static final Readout NONE = new Readout(0, 0, false);
    }

    /** Progress, total built and supply state from a single store lookup. */
    public static Readout readout(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        if (plan == null) {
            return Readout.NONE;
        }
        return new Readout(plan.progressPercent(), plan.totalBuilt(),
                plan.active() != null && allSupplied(server, colonyId, plan));
    }

    // --- the cycle ----------------------------------------------------------

    /**
     * Advances one colony's construction by one colony cycle.
     *
     * @return the blueprint id of a structure completed by this cycle, or {@code null}
     */
    @Nullable
    public static Identifier tick(ServerLevel level, Colony colony, State state) {
        MinecraftServer server = level.getServer();
        if (server == null || !NeroColoniesConfig.CONSTRUCTION_ENABLED.get()) {
            state.status = IdleReason.DISABLED;
            return null;
        }
        IdleReason blocked = workBlocker(colony);
        if (blocked != null) {
            state.status = blocked;
            releaseBuilders(level, colony, state);
            return null;
        }

        ColonyConstruction index = ColonyConstruction.get(server);
        ColonyConstruction.Plan plan = index.plan(colony.colonyId());
        ColonyStage stage = ColonyProgress.stage(server, colony);

        // A build whose blueprint left with a datapack change, or was reshaped by a reload mid-build, is
        // dropped: what stands, stays, and a chimera is never built.
        for (ColonyConstruction.Plan.Build build : plan.builds()) {
            Blueprint blueprint = activeBlueprint(server, build);
            if (blueprint == null || blueprint.buildOrder().size() != build.total()) {
                build.abandon();
                state.forgetSite(build.origin());
                index.touch();
            }
        }

        // The next building starts when there is room for another site (one per Builder, up to
        // maxConcurrentBuilds) and every build already under way has been started (since 1.0.3).
        List<ColonyConstruction.Plan.Build> builds = plan.builds();
        IdleReason startStatus = null;
        // A design that waits for somebody to bring a block never holds up the rest of the colony.
        List<ColonyConstruction.Plan.Build> moving = builds.stream().filter(build -> !waiting(colony.colonyId(), build))
                .toList();
        int sites = allowedSites(level, colony);
        if (ConcurrentBuilds.mayStartAnother(startedFlags(moving), sites)
                && builds.size() < sites + MAX_WAITING_SITES) {
            startNext(server, level, colony, stage, state, plan, index);
            startStatus = state.status;
            builds = plan.builds();
        }
        if (builds.isEmpty()) {
            releaseBuilders(level, colony, state);
            return null;
        }

        state.hadSite = true;
        List<Blueprint> looks = new java.util.ArrayList<>(builds.size());
        List<BlockPos> spots = new java.util.ArrayList<>(builds.size());
        for (ColonyConstruction.Plan.Build build : builds) {
            Blueprint blueprint = activeBlueprint(server, build);
            looks.add(blueprint);
            spots.add(blueprint == null ? null
                    : accessSpot(level, colony, build.origin(), blueprint, build.rotation()));
        }
        assignBuilders(level, colony, spots);

        Identifier completed = null;
        IdleReason first = null;
        boolean anyBuilding = false;
        for (int i = 0; i < builds.size(); i++) {
            Blueprint blueprint = looks.get(i);
            if (blueprint == null) {
                continue;
            }
            SiteTick result = tickSite(level, colony, state, index, stage, builds.get(i), blueprint, spots.get(i),
                    completed == null);
            if (result.completed() != null && completed == null) {
                completed = result.completed();
            }
            if (first == null) {
                first = result.status();
            }
            anyBuilding |= result.status() == IdleReason.BUILDING;
        }
        state.status = anyBuilding || first == null ? IdleReason.BUILDING : first;
        if (startStatus == IdleReason.BUILDING) {
            state.status = IdleReason.BUILDING;
        }
        return completed;
    }

    /** What one site did this cycle: its status, and the blueprint it finished, if any. */
    private record SiteTick(IdleReason status, @Nullable Identifier completed) {
    }

    /** Whether each build under way has been started, in order. */
    private static List<Boolean> startedFlags(List<ColonyConstruction.Plan.Build> builds) {
        List<Boolean> out = new java.util.ArrayList<>(builds.size());
        for (ColonyConstruction.Plan.Build build : builds) {
            out.add(build.started());
        }
        return out;
    }

    /** How many sites this colony may keep going: one per professional Builder, within the config cap. */
    private static int allowedSites(ServerLevel level, Colony colony) {
        int builders = 0;
        for (ColonistEntity colonist : Population.colonistsOf(level, colony)) {
            if (!colonist.isChildNeran() && BUILDER_PROFESSION.equals(colonist.professionId())) {
                builders++;
            }
        }
        return ConcurrentBuilds.allowedSites(builders, NeroColoniesConfig.MAX_CONCURRENT_BUILDS.get());
    }

    /**
     * Advances one build site by one colony cycle. Only one build is recorded as finished per cycle
     * ({@code mayFinish}); another that is done waits for the next.
     */
    private static SiteTick tickSite(ServerLevel level, Colony colony, State state, ColonyConstruction index,
            ColonyStage stage, ColonyConstruction.Plan.Build build, Blueprint blueprint, @Nullable BlockPos spot,
            boolean mayFinish) {
        MinecraftServer server = level.getServer();
        SiteMemory memory = state.site(build);
        // An upgrade first takes down what the old level placed where the new one puts nothing (since
        // 1.0.3): a few blocks a cycle, at no cost to the build, and before the upgrade can be finished.
        boolean takenDown = takeDown(level, colony, blueprint, build, memory);
        if (build.cursor() >= build.total()) {
            // Laid to the last block by hand since the last cycle.
            Identifier done = takenDown && mayFinish ? finish(level, colony, blueprint, build, index, state) : null;
            return new SiteTick(IdleReason.BUILDING, done);
        }

        int base = NeroColoniesConfig.constructionBlocksPerCycle();
        if (base <= 0) {
            return new SiteTick(IdleReason.BUILDING, null);
        }
        boolean scrapAllowed = !supplyOnly(blueprint, stage);
        if (!scrapAllowed && !ColonyStorageBlocks.get(server).hasStorage(colony.colonyId())
                && !ColonyLife.isSandbox(server, colony.colonyId())) {
            // The Starter Works (and every mod building) are built from what is handed over, and that has
            // to be kept somewhere: a Colony Depot or Storage Crate in the claim. The needs list says so.
            return new SiteTick(IdleReason.NO_STORAGE, null);
        }
        // Prepaid (a build started before materials were drawn as they are used) or stocked now.
        // A colony's own design (since 2.0.0) pays for each block as it is laid, so it only waits for the next one.
        boolean prepaid = build.supplied();
        boolean own = DesignBlueprints.isOwn(blueprint.id());
        boolean stocked = prepaid || own || ColonyStorage.hasAll(server, colony.colonyId(),
                remainingMaterials(blueprint, build.cursor(), build.total()));
        if (!stocked && !scrapAllowed) {
            // Starter Works while founding, and mod buildings always: the materials or nothing. Materials
            // taken back out of storage pause the build here until they are returned.
            return new SiteTick(IdleReason.AWAITING_MATERIALS, null);
        }

        ColonyConstruction.Plan plan = index.plan(colony.colonyId());
        double rate = base * Growth.buildMultiplierFor(colony.population(), plan.totalBuilt())
                * (1.0D + BUILDER_BONUS * buildersOnSite(level, colony, spot))
                * beaconSpeed(level, colony);
        double factor = stocked ? 1.0D : NeroColoniesConfig.CONSTRUCTION_UNSUPPLIED_FACTOR.get();
        build.addCredit(rate * factor, rate * CATCH_UP_CREDIT_CYCLES);

        // Water and lava in and around the site go first, a few cells a cycle, at no cost to the build.
        clearFluids(level, colony, blueprint, build, memory);

        int placeable = (int) Math.floor(build.credit());
        if (placeable <= 0) {
            index.touch();
            return new SiteTick(IdleReason.BUILDING, null);
        }

        List<BlockPos> order = blueprint.buildOrder();
        int cursorBefore = build.cursor();
        int used = clearSite(level, colony, blueprint, build, memory, placeable);
        // Nerans on site lay the blocks themselves; the cycle only lays them when nobody is there.
        boolean[] unpaid = new boolean[1];
        int placed = handRecent(level, colony.colonyId(), build.origin()) ? 0
                : place(level, colony, blueprint, build, order, placeable - used, unpaid);
        build.spendCredit(used + placed);
        if (stocked && !prepaid && !own && build.cursor() > cursorBefore) {
            // Take the share of the materials the blocks just laid used, and no more.
            ColonyStorage.consume(server, colony.colonyId(),
                    materialsUsed(blueprint, cursorBefore, build.cursor(), build.total()));
        }
        index.touch();

        if (build.cursor() >= build.total() && mayFinish && memory.takenDown()) {
            return new SiteTick(IdleReason.BUILDING, finish(level, colony, blueprint, build, index, state));
        }
        boolean waiting = unpaid[0] && used + placed == 0;
        setWaiting(colony.colonyId(), build, waiting);
        return new SiteTick(waiting ? IdleReason.AWAITING_MATERIALS : IdleReason.BUILDING,
                null);
    }

    private static Identifier finish(ServerLevel level, Colony colony, Blueprint blueprint,
            ColonyConstruction.Plan.Build build, ColonyConstruction index, State state) {
        Identifier completed = build.active();
        BlockPos origin = build.origin();
        Rotation rotation = build.rotation();
        build.complete(blueprint.level());
        index.touch();
        state.forgetSite(origin);
        HAND_WORK.remove(new SiteKey(colony.colonyId(), origin.asLong()));
        WAITING.remove(new SiteKey(colony.colonyId(), origin.asLong()));
        ensureEntrance(level, colony, blueprint, origin, rotation);
        NeroColoniesCommon.LOGGER.debug(
                "[NeroColonies] A colony finished building {} ({} structure(s) total).",
                completed, index.plan(colony.colonyId()).totalBuilt());
        return completed;
    }

    /**
     * Takes down, into colony storage, the old level's blocks that an upgrade's new level does not replace
     * (see {@link UpgradeRules}): only the block the old level placed there, never a protected block or a
     * block entity, inside the claim. A few a cycle, top first.
     *
     * @return whether nothing is left to take down (always true for a new building)
     */
    private static boolean takeDown(ServerLevel level, Colony colony, Blueprint blueprint,
            ColonyConstruction.Plan.Build build, SiteMemory memory) {
        if (memory.takeDown == null) {
            OldLevel old = OldLevel.of(level.getServer(), build);
            memory.takeDown = old == null ? List.of() : UpgradeRules.takeDown(old.look().buildOrder(),
                    old.origin(), old.look().width(), old.look().depth(), build.origin(), blueprint.width(),
                    blueprint.depth(), blueprint.height(), build.rotation(),
                    cell -> blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ()) != null);
            memory.takeDownCursor = 0;
        }
        if (memory.takenDown()) {
            return true;
        }
        OldLevel old = OldLevel.of(level.getServer(), build);
        if (old == null) {
            memory.takeDownCursor = memory.takeDown.size(); // the old level is no longer known: nothing to read
            return true;
        }
        int examined = 0;
        int removed = 0;
        while (memory.takeDownCursor < memory.takeDown.size() && examined < MAX_TAKE_DOWN_CELLS_PER_CYCLE
                && removed < MAX_TAKE_DOWNS_PER_CYCLE) {
            BlockPos pos = memory.takeDown.get(memory.takeDownCursor);
            if (!level.isLoaded(pos)) {
                return false; // the chunk is away; hold the cursor
            }
            examined++;
            memory.takeDownCursor++;
            if (!colony.contains(pos)) {
                continue;
            }
            BlockState existing = level.getBlockState(pos);
            if (!existing.isAir() && old.placed(level, pos, existing)) {
                breakToStorage(level, colony, pos, existing);
                removed++;
            }
        }
        return memory.takenDown();
    }

    /** Whether a Neran has worked this build site by hand within the last two colony cycles. */
    private static boolean handRecent(ServerLevel level, UUID colonyId, BlockPos origin) {
        Long last = HAND_WORK.get(new SiteKey(colonyId, origin.asLong()));
        return last != null
                && level.getGameTime() - last <= 2L * Math.max(20, NeroColoniesConfig.colonyTickInterval());
    }

    /** {@link #placeByHand(ServerLevel, Colony, BlockPos)} at the colony's oldest build site. */
    public static boolean placeByHand(ServerLevel level, Colony colony) {
        return placeByHand(level, colony, null);
    }

    /**
     * A Neran at a site lays the next block of that build by hand: one block, paid for from the build's
     * banked credit (the same rate the cycle uses), its share of the materials taken from storage, under the
     * same rules as the cycle (the Starter Works need a box and their materials). The site is the build the
     * Neran's post {@code anchor} belongs to ({@link #buildFor}). Calling this marks the site as worked by hand
     * even when nothing can be laid yet, so the cycle leaves the laying to the Nerans.
     *
     * @return whether a block was laid
     */
    public static boolean placeByHand(ServerLevel level, Colony colony, @Nullable BlockPos anchor) {
        MinecraftServer server = level.getServer();
        if (server == null || !NeroColoniesConfig.CONSTRUCTION_ENABLED.get() || workBlocker(colony) != null
                || !level.dimension().equals(colony.dimension())) {
            return false;
        }
        ColonyConstruction index = ColonyConstruction.get(server);
        ColonyConstruction.Plan.Build build = buildFor(server, colony.colonyId(), anchor);
        if (build == null) {
            return false;
        }
        Blueprint blueprint = activeBlueprint(server, build);
        if (blueprint == null) {
            return false;
        }
        if (waiting(colony.colonyId(), build)) {
            return false; // the colony cycle tries the next block again and ends the wait
        }
        HAND_WORK.put(new SiteKey(colony.colonyId(), build.origin().asLong()), level.getGameTime());
        List<BlockPos> order = blueprint.buildOrder();
        if (order.size() != build.total() || build.cursor() >= build.total() || build.credit() < 1.0D) {
            return false;
        }
        boolean scrapAllowed = !supplyOnly(blueprint, ColonyProgress.stage(server, colony));
        boolean prepaid = build.supplied();
        boolean own = DesignBlueprints.isOwn(blueprint.id());
        boolean stocked = prepaid || own || ColonyStorage.hasAll(server, colony.colonyId(),
                remainingMaterials(blueprint, build.cursor(), build.total()));
        if (!scrapAllowed && (!stocked || (!ColonyStorageBlocks.get(server).hasStorage(colony.colonyId())
                && !ColonyLife.isSandbox(server, colony.colonyId())))) {
            return false;
        }
        int before = build.cursor();
        boolean[] unpaid = new boolean[1];
        int placed = place(level, colony, blueprint, build, order, 1, unpaid);
        if (placed <= 0) {
            if (unpaid[0]) {
                setWaiting(colony.colonyId(), build, true);
                HAND_WORK.remove(new SiteKey(colony.colonyId(), build.origin().asLong()));
            }
            return false;
        }
        build.spendCredit(placed);
        if (stocked && !prepaid && !own && build.cursor() > before) {
            ColonyStorage.consume(server, colony.colonyId(),
                    materialsUsed(blueprint, before, build.cursor(), build.total()));
        }
        index.touch();
        return true;
    }

    /** Whether this build stands still until somebody brings its next block, so its Builders do other work. */
    public static boolean waiting(UUID colonyId, ColonyConstruction.Plan.Build build) {
        return DesignBlueprints.isOwn(build.active())
                && WAITING.contains(new SiteKey(colonyId, build.origin().asLong()));
    }

    private static void setWaiting(UUID colonyId, ColonyConstruction.Plan.Build build, boolean waiting) {
        SiteKey key = new SiteKey(colonyId, build.origin().asLong());
        if (waiting) {
            WAITING.add(key);
        } else {
            WAITING.remove(key);
        }
    }

    /**
     * The build a Neran posted at {@code anchor} works: the one whose ground (its plot, else its footprint)
     * lies within a few blocks of the anchor, else the nearest; the oldest build when there is no anchor.
     * {@code null} when nothing is being built.
     */
    @Nullable
    public static ColonyConstruction.Plan.Build buildFor(@Nullable MinecraftServer server, @Nullable UUID colonyId,
            @Nullable BlockPos anchor) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        if (plan == null || server == null) {
            return null;
        }
        List<ColonyConstruction.Plan.Build> builds = plan.builds();
        if (builds.isEmpty()) {
            return null;
        }
        if (anchor == null || builds.size() == 1) {
            return builds.get(0);
        }
        ColonyConstruction.Plan.Build nearest = null;
        double best = Double.MAX_VALUE;
        for (ColonyConstruction.Plan.Build build : builds) {
            ColonyConstruction.PlotRect area = areaOf(server, build);
            if (area != null && area.containsColumn(anchor.getX(), anchor.getZ(), 3)) {
                return build;
            }
            double distance = build.origin().distSqr(anchor);
            if (distance < best) {
                best = distance;
                nearest = build;
            }
        }
        return nearest;
    }

    /** A build's ground in world axes: its plot, else its turned footprint; null when its blueprint is gone. */
    @Nullable
    private static ColonyConstruction.PlotRect areaOf(MinecraftServer server, ColonyConstruction.Plan.Build build) {
        if (build.activePlot() != null) {
            return build.activePlot();
        }
        Blueprint look = activeBlueprint(server, build);
        return look == null ? null : new ColonyConstruction.PlotRect(build.origin(), look.width(build.rotation()),
                look.depth(build.rotation()));
    }

    /** Advances credit for an offline colony. <b>Places nothing.</b> */
    public static void catchUp(MinecraftServer server, Colony colony, int cycles, double yield) {
        if (server == null || cycles <= 0 || !NeroColoniesConfig.CONSTRUCTION_ENABLED.get()) {
            return;
        }
        ColonyConstruction index = ColonyConstruction.get(server);
        ColonyConstruction.Plan plan = index.peek(colony.colonyId());
        if (plan == null || plan.builds().isEmpty()) {
            return;
        }
        int budget = NeroColoniesConfig.constructionBlocksPerCycle();
        if (budget <= 0) {
            return;
        }
        boolean founding = ColonyProgress.stage(server, colony) == ColonyStage.FOUNDING;
        for (ColonyConstruction.Plan.Build build : plan.builds()) {
            Blueprint blueprint = activeBlueprint(server, build);
            boolean stocked = blueprint != null && suppliedNow(server, colony.colonyId(), build);
            if (blueprint != null && supplyOnly(blueprint, founding ? ColonyStage.FOUNDING : ColonyStage.SETTLED)
                    && !stocked) {
                continue; // no scrap fabrication for the Starter Works or a mod building, offline or not
            }
            double factor = stocked ? 1.0D : NeroColoniesConfig.CONSTRUCTION_UNSUPPLIED_FACTOR.get();
            build.addCredit((double) cycles * budget * factor * yield, budget * (double) CATCH_UP_CREDIT_CYCLES);
        }
        index.touch();
    }

    // --- readouts -------------------------------------------------------------

    public static int progressPercent(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        return plan == null ? 0 : plan.progressPercent();
    }

    public static int structuresBuilt(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        return plan == null ? 0 : plan.totalBuilt();
    }

    public static String activeNameKey(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        if (plan == null || plan.active() == null) {
            return "";
        }
        return ColonyDefinitions.blueprint(plan.active()).map(Blueprint::nameKey).orElse("");
    }

    /**
     * Whether the building under way has everything it still needs: prepaid, or every remaining
     * material is in colony storage right now.
     */
    public static boolean isSupplied(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        return plan != null && plan.active() != null && allSupplied(server, colonyId, plan);
    }

    /** Whether every build under way is supplied (see {@link #isSupplied}). */
    private static boolean allSupplied(@Nullable MinecraftServer server, @Nullable UUID colonyId,
            ColonyConstruction.Plan plan) {
        for (ColonyConstruction.Plan.Build build : plan.builds()) {
            if (!suppliedNow(server, colonyId, build)) {
                return false;
            }
        }
        return true;
    }

    private static boolean suppliedNow(@Nullable MinecraftServer server, @Nullable UUID colonyId,
            ColonyConstruction.Plan.Build build) {
        if (build.supplied()) {
            return true;
        }
        if (server == null || colonyId == null) {
            return false;
        }
        Blueprint blueprint = activeBlueprint(server, build);
        return blueprint != null && ColonyStorage.hasAll(server, colonyId, remainingMaterials(server, build, blueprint));
    }

    /** What one build still needs from storage. */
    private static List<ItemTarget> remainingMaterials(MinecraftServer server, ColonyConstruction.Plan.Build build,
            Blueprint blueprint) {
        if (!DesignBlueprints.isOwn(blueprint.id())) {
            return remainingMaterials(blueprint, build.cursor(), build.total());
        }
        OldLevel old = build.isUpgrade() ? OldLevel.of(server, build) : null;
        return DesignCosts.list(DesignCosts.left(blueprint, build.cursor(), old == null ? null : old.look()));
    }

    /** How many builds this colony has under way (since 1.0.3 there may be more than one). */
    public static int activeSites(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        return plan == null ? 0 : plan.builds().size();
    }

    /**
     * What the buildings under way still need from storage, together: each material less the share the
     * blocks already laid have used. A prepaid build adds nothing. Empty when nothing is being built.
     */
    public static List<ItemTarget> remainingMaterials(@Nullable MinecraftServer server,
            @Nullable UUID colonyId) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        if (plan == null || server == null) {
            return List.of();
        }
        java.util.Map<String, ItemTarget> merged = new java.util.LinkedHashMap<>();
        for (ColonyConstruction.Plan.Build build : plan.builds()) {
            Blueprint blueprint = build.supplied() ? null : activeBlueprint(server, build);
            if (blueprint == null) {
                continue;
            }
            for (ItemTarget material : remainingMaterials(server, build, blueprint)) {
                String key = material.item().map(Object::toString).orElse("") + "#"
                        + material.tag().map(Object::toString).orElse("");
                merged.merge(key, material, (a, b) -> new ItemTarget(a.item(), a.tag(), a.count() + b.count()));
            }
        }
        return List.copyOf(merged.values());
    }

    /** {@link #remainingMaterials(int, int, int)} for each of a blueprint's materials. */
    public static List<ItemTarget> remainingMaterials(Blueprint blueprint, int cursor, int total) {
        List<ItemTarget> out = new java.util.ArrayList<>();
        for (ItemTarget material : blueprint.materials()) {
            int left = remainingMaterials(material.count(), cursor, total);
            if (left > 0) {
                out.add(new ItemTarget(material.item(), material.tag(), left));
            }
        }
        return out;
    }

    /**
     * How many of a material costing {@code count} for the whole building are still to be used once
     * {@code cursor} of its {@code total} blocks are laid. Used materials are the floor of the
     * proportional share, so the last item goes with the last block. Pure; unit-tested.
     */
    public static int remainingMaterials(int count, int cursor, int total) {
        if (count <= 0) {
            return 0;
        }
        if (total <= 0) {
            return count;
        }
        int laid = Math.clamp(cursor, 0, total);
        return count - (int) ((long) count * laid / total);
    }

    /** What laying blocks {@code from} to {@code to} uses of each material. Pure. */
    static List<ItemTarget> materialsUsed(Blueprint blueprint, int from, int to, int total) {
        List<ItemTarget> out = new java.util.ArrayList<>();
        for (ItemTarget material : blueprint.materials()) {
            int used = remainingMaterials(material.count(), from, total)
                    - remainingMaterials(material.count(), to, total);
            if (used > 0) {
                out.add(new ItemTarget(material.item(), material.tag(), used));
            }
        }
        return out;
    }

    /**
     * Whether {@code blueprint} builds only from materials in colony storage, never from scrap: the Starter
     * Works while the colony is founding, and every mod building and every wonder phase at every stage (since
     * 1.0.0), so the colony never fabricates another mod's blocks and pays for a wonder in full.
     */
    public static boolean supplyOnly(Blueprint blueprint, ColonyStage stage) {
        return supplyOnly(blueprint, stage, billOnly(blueprint.id()));
    }

    /** Whether this blueprint is built only from its bill: a mod building, a wonder phase or an own design. */
    static boolean billOnly(@Nullable Identifier blueprint) {
        return ColonyDefinitions.isModBuilding(blueprint) || ColonyDefinitions.isWonderPhase(blueprint)
                || DesignBlueprints.isOwn(blueprint);
    }

    /**
     * Whether a wonder phase may be started here: the colony is at or past the wonder's stage and of a type it
     * admits, and none of that wonder stands yet ({@code standing}, counted with upgrades). Always true for a
     * blueprint that is no wonder's phase. Shared by the planner, the upgrade step and the Colony Planner.
     */
    static boolean wonderAllows(Colony colony, ColonyStage stage, Blueprint blueprint, int standing) {
        za.co.neroland.nerocolonies.content.WonderDefinition wonder =
                ColonyDefinitions.wonderOfPhase(blueprint.id()).orElse(null);
        if (wonder == null) {
            return true;
        }
        if (!wonder.availableTo(colony.colonyType()) || stage == ColonyStage.FOUNDING
                || !stage.atLeast(wonder.minStage())) {
            return false;
        }
        // Only the first phase is ever started from nothing; later phases arrive as upgrades of a standing one.
        return wonder.phaseOf(blueprint.id()) > 1
                || za.co.neroland.nerocolonies.content.WonderRules.mayStart(wonder, stage, standing);
    }

    /** {@link #supplyOnly(Blueprint, ColonyStage)} with the mod-building answer given. Pure; unit-tested. */
    static boolean supplyOnly(Blueprint blueprint, ColonyStage stage, boolean modBuilding) {
        return modBuilding || (blueprint.starter() && stage == ColonyStage.FOUNDING);
    }

    /**
     * Whether the planner passes a blueprint over this cycle for want of its bill: only a mod building, and only
     * while storage lacks part of it. Pure; unit-tested.
     */
    static boolean awaitingBill(boolean modBuilding, boolean billInStorage) {
        return modBuilding && !billInStorage;
    }

    /**
     * Whether a mod building still waits for its bill: it is started only once colony storage holds every
     * material it lists (since 1.0.0). Until then it is passed over, so it never holds up the rest of the
     * queue. Always false for any other blueprint.
     */
    static boolean awaitingBill(MinecraftServer server, UUID colonyId, Blueprint blueprint) {
        return awaitingBill(server, colonyId, blueprint, null);
    }

    /**
     * {@link #awaitingBill(MinecraftServer, UUID, Blueprint)} for a building that may be an upgrade of
     * {@code before}. A colony's own design starts once storage holds a stack of each of its materials, or all of a
     * material it needs less of: a big one may take more than a colony can keep at once.
     */
    private static boolean awaitingBill(MinecraftServer server, UUID colonyId, Blueprint blueprint,
            @Nullable Blueprint before) {
        if (DesignBlueprints.isOwn(blueprint.id())) {
            return !ColonyStorage.hasAll(server, colonyId, startBill(blueprint, before));
        }
        boolean billOnly = billOnly(blueprint.id());
        return billOnly && awaitingBill(true, ColonyStorage.hasAll(server, colonyId, blueprint.materials()));
    }

    /** What storage must hold before a colony's own design is begun. */
    private static List<ItemTarget> startBill(Blueprint blueprint, @Nullable Blueprint before) {
        return DesignCosts.list(DesignCosts.left(blueprint, 0, before)).stream()
                .map(material -> new ItemTarget(material.item(), material.tag(),
                        Math.min(material.count(), DESIGN_START_ITEMS))).toList();
    }

    /**
     * What colony storage must hold before a planned building is begun (since 2.0.0), or nothing when it waits for no
     * materials: a mod building and a wonder phase wait for their whole bill, an own design for the start of it.
     */
    static List<ItemTarget> startBillAwaited(MinecraftServer server, UUID colonyId, Blueprint blueprint) {
        if (!awaitingBill(server, colonyId, blueprint)) {
            return List.of();
        }
        return DesignBlueprints.isOwn(blueprint.id()) ? startBill(blueprint, null) : blueprint.materials();
    }

    /**
     * What planned work still waits for before it is begun (since 2.0.0): the first building in the planning queue that
     * waits for its materials, and the next level of the first standing own design. Wonders are left to
     * {@link #awaitingWonderPhase}. Empty when none waits.
     */
    public static List<ItemTarget> awaitingPlans(MinecraftServer server, UUID colonyId) {
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colonyId);
        if (plan == null) {
            return List.of();
        }
        List<ItemTarget> awaited = new ArrayList<>();
        Map<Identifier, Blueprint> all = ColonyDefinitions.blueprintsForServer(server);
        for (ColonyConstruction.Planned planned : plan.queue()) {
            Blueprint blueprint = ColonyDefinitions.isWonderPhase(planned.blueprint()) ? null
                    : all.get(planned.blueprint());
            if (blueprint != null) {
                awaited.addAll(startBillAwaited(server, colonyId, blueprint));
            }
            if (!awaited.isEmpty()) {
                break;
            }
        }
        for (int i = 0; i < plan.structures().size(); i++) {
            Identifier built = plan.structures().get(i).blueprint();
            Blueprint before = DesignBlueprints.isOwn(built) && !plan.upgrading(i) ? all.get(built) : null;
            Blueprint next = before == null ? null : before.upgradeTo().map(all::get).orElse(null);
            if (next != null && awaitingBill(server, colonyId, next, before)) {
                awaited.addAll(startBill(next, before));
                break;
            }
        }
        return awaited;
    }

    /**
     * The next wonder phase this colony could start now but for its bill (since 1.0.0): the first phase of a
     * wonder it may raise, or the phase after the one standing, when the stage, colony type, research and size
     * limits allow it and colony storage does not yet hold every material. {@code null} when there is none, or
     * when a wonder phase is being built right now (its materials are then the construction need). This is what
     * the needs list shows, so a player can hand the bill over.
     */
    @Nullable
    public static Blueprint awaitingWonderPhase(MinecraftServer server, Colony colony, ColonyStage stage) {
        java.util.Map<Identifier, za.co.neroland.nerocolonies.content.WonderDefinition> wonders =
                ColonyDefinitions.wondersForServer(server);
        if (wonders.isEmpty() || stage == ColonyStage.FOUNDING) {
            return null;
        }
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        if (plan != null) {
            for (ColonyConstruction.Plan.Build build : plan.builds()) {
                if (ColonyDefinitions.isWonderPhase(build.active())) {
                    return null;
                }
            }
        }
        java.util.Map<Identifier, Blueprint> standard = ColonyDefinitions.blueprintsForServer(server);
        for (za.co.neroland.nerocolonies.content.WonderDefinition wonder : wonders.values()) {
            int standing = 0;
            Identifier style = ColonyStyles.styleOf(server, colony.colonyId());
            if (plan != null) {
                for (ColonyConstruction.Structure structure : plan.structures()) {
                    int phase = wonder.phaseOf(structure.blueprint());
                    if (phase > 0) {
                        standing = phase;
                        style = structure.styleOrNull();
                        break;
                    }
                }
            }
            if (standing >= wonder.phaseCount()) {
                continue; // finished
            }
            Blueprint base = standard.get(wonder.phases().get(standing));
            Blueprint next = base == null ? null : ColonyStyles.look(server, base.id(), style);
            if (next == null || !next.hasGrid() || !stage.atLeast(next.stage())
                    || !next.availableTo(colony.colonyType()) || !researched(colony, next)
                    || !wonderAllows(colony, stage, base, standing > 0 ? 1 : 0)
                    || next.width() > NeroColoniesConfig.MAX_BLUEPRINT_FOOTPRINT.get()
                    || next.depth() > NeroColoniesConfig.MAX_BLUEPRINT_FOOTPRINT.get()
                    || next.height() > NeroColoniesConfig.MAX_BLUEPRINT_HEIGHT.get()) {
                continue;
            }
            if (!ColonyStorage.hasAll(server, colony.colonyId(), next.materials())) {
                return next;
            }
        }
        return null;
    }

    /** The construction-speed factor from {@code SPEED} modules in the colony's beacon. */
    private static double beaconSpeed(ServerLevel level, Colony colony) {
        ServerLevel home = level.getServer().getLevel(colony.dimension());
        if (home != null && home.isLoaded(colony.beaconPos()) && home.getBlockEntity(colony.beaconPos())
                instanceof za.co.neroland.nerocolonies.block.entity.ColonyBeaconBlockEntity beacon) {
            return Math.max(1.0D, beacon.speedMultiplier());
        }
        return 1.0D;
    }

    /** The blueprint under construction, or null. */
    @Nullable
    public static Blueprint activeBlueprint(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        ColonyConstruction.Plan.Build build = plan == null ? null : plan.primary();
        return build == null || server == null ? null : activeBlueprint(server, build);
    }

    /**
     * Whether {@code pos} lies inside the footprint (and height) of a structure this colony is building
     * right now (any of its sites). During an upgrade the old level's height counts too.
     */
    public static boolean insideActiveSite(@Nullable MinecraftServer server, @Nullable UUID colonyId,
            BlockPos pos) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        if (plan == null || server == null) {
            return false;
        }
        for (ColonyConstruction.Plan.Build build : plan.builds()) {
            if (insideSite(server, build, pos)) {
                return true;
            }
        }
        return false;
    }

    private static boolean insideSite(MinecraftServer server, ColonyConstruction.Plan.Build build, BlockPos pos) {
        Blueprint blueprint = activeBlueprint(server, build);
        if (blueprint == null) {
            return false;
        }
        OldLevel old = OldLevel.of(server, build);
        if (old != null && old.look().height() > blueprint.height()
                && inside(pos, old.origin(), old.look(), old.rotation(), 1)) {
            return true;
        }
        ColonyConstruction.PlotRect plot = build.activePlot();
        if (plot != null) {
            // The ground set aside for the building's bigger levels is part of the site.
            return plot.containsColumn(pos.getX(), pos.getZ(), 1) && insideHeight(pos, build.origin(), blueprint, 1);
        }
        return inside(pos, build.origin(), blueprint, build.rotation(), 1);
    }

    /** How far a boxed-in Neran may be moved by {@link #rescue}. */
    private static final int RESCUE_RADIUS = 8;

    /**
     * The last rung of the stuck ladder. A Neran that has given up on a walk while standing inside (or
     * right against) something the colony built or is building, with no standable cell beside it, is
     * moved to the nearest safe spot in the claim. It is never used anywhere else: a Neran stuck in
     * open country just waits out its cooldown, so this can never become a general teleport.
     *
     * @return whether the Neran was moved
     */
    public static boolean rescue(ServerLevel level, Colony colony, ColonistEntity neran) {
        MinecraftServer server = level.getServer();
        UUID id = colony.colonyId();
        BlockPos here = neran.blockPosition();
        if (!insideStructure(server, id, here, 1) && !insideActiveSite(server, id, here)) {
            return false;
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (int dy = -1; dy <= 1; dy++) {
                if (Population.standable(level, here.relative(side).above(dy))) {
                    return false; // not boxed in: it can step out by itself
                }
            }
        }
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int dx = -RESCUE_RADIUS; dx <= RESCUE_RADIUS; dx++) {
            for (int dz = -RESCUE_RADIUS; dz <= RESCUE_RADIUS; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    BlockPos candidate = here.offset(dx, dy, dz);
                    double distance = candidate.distSqr(here);
                    if (distance >= bestDistance || !colony.contains(candidate) || !level.isLoaded(candidate)
                            || insideStructure(server, id, candidate, 0) || insideActiveSite(server, id, candidate)
                            || !Population.standable(level, candidate)) {
                        continue;
                    }
                    best = candidate;
                    bestDistance = distance;
                }
            }
        }
        if (best == null) {
            return false;
        }
        neran.getNavigation().stop();
        neran.teleportTo(best.getX() + 0.5D, best.getY(), best.getZ() + 0.5D);
        return true;
    }

    /** Whether {@code pos} lies inside any finished structure of this colony (with a margin). */
    public static boolean insideStructure(MinecraftServer server, UUID colonyId, BlockPos pos, int margin) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        if (plan == null) {
            return false;
        }
        for (ColonyConstruction.Structure structure : plan.structures()) {
            Blueprint blueprint = ColonyStyles.look(server, structure.blueprint(), structure.styleOrNull());
            if (blueprint == null) {
                continue;
            }
            ColonyConstruction.PlotRect plot = structure.plotOrNull();
            if (plot != null) {
                // A reserved plot counts as built up across its whole area, so nobody digs in it.
                if (plot.containsColumn(pos.getX(), pos.getZ(), margin)
                        && insideHeight(pos, structure.origin(), blueprint, margin)) {
                    return true;
                }
            } else if (inside(pos, structure.origin(), blueprint, structure.rotation(), margin)) {
                return true;
            }
        }
        return false;
    }

    private static boolean insideHeight(BlockPos pos, BlockPos origin, Blueprint blueprint, int margin) {
        return pos.getY() >= origin.getY() - margin && pos.getY() < origin.getY() + blueprint.height() + margin;
    }

    private static boolean inside(BlockPos pos, BlockPos origin, Blueprint blueprint, Rotation rotation,
            int margin) {
        return pos.getX() >= origin.getX() - margin
                && pos.getX() < origin.getX() + blueprint.width(rotation) + margin
                && pos.getZ() >= origin.getZ() - margin
                && pos.getZ() < origin.getZ() + blueprint.depth(rotation) + margin
                && pos.getY() >= origin.getY() - margin
                && pos.getY() < origin.getY() + blueprint.height() + margin;
    }

    public static void forget(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        if (server == null || colonyId == null) {
            return;
        }
        ColonyConstruction.get(server).forget(colonyId);
        // Every other per-colony side store goes with it: role lists (player data), life, caches.
        ColonyRoles.get(server).forget(colonyId);
        ColonyLife.get(server).forget(colonyId);
        ColonyBuildings.invalidate(colonyId);
        GratitudeCache.forget(colonyId);
        ColonyStorageBlocks.get(server).forget(colonyId);
        ColonyPaths.get(server).forget(colonyId);
        PathWork.forget(colonyId);
        WorkSiteWork.closeGates(server, colonyId); // a pen left standing is left shut
        ColonyWorkSites.get(server).forget(colonyId);
        WorkSiteWork.forget(colonyId);
        ColonyRepairs.forget(colonyId);
        ColonyOrphans.forget(colonyId);
        MachineTending.forget(colonyId); // session memory only
        za.co.neroland.nerocolonies.colony.machines.MachineTags.get(server).forget(colonyId);
        ColonyPower.forget(colonyId); // session memory only, and the generator sightings
        ColonyCrops.forget(colonyId); // session memory only
        ExportAutoSale.forget(colonyId); // session memory only
        ColonyMoraleBonus.forget(colonyId); // session memory only
        za.co.neroland.nerocolonies.colony.trade.TradeCycle.forget(server, colonyId);
        za.co.neroland.nerocolonies.colony.orders.OrderCycle.forget(server, colonyId);
        za.co.neroland.nerocolonies.colony.duty.Duties.forget(server, colonyId);
        za.co.neroland.nerocolonies.colony.mine.MineCycle.forget(server, colonyId);
        za.co.neroland.nerocolonies.colony.school.SchoolCycle.forget(server, colonyId);
        za.co.neroland.nerocolonies.colony.visitors.VisitorCycle.forget(server, colonyId);
        za.co.neroland.nerocolonies.colony.designs.DesignDesk.forget(server, colonyId);
        za.co.neroland.nerocolonies.colony.streets.Streets.forget(server, colonyId);
        za.co.neroland.nerocolonies.colony.walls.Walls.forget(server, colonyId);
        Wonders.forget(server, colonyId); // and rolls back their overlays
        HAND_WORK.keySet().removeIf(key -> key.colony().equals(colonyId));
        WAITING.removeIf(key -> key.colony().equals(colonyId));
    }

    /**
     * The ground every finished structure of this colony stands on (its plot when it has one, else its
     * footprint), plus the active site's (its plot, else its footprint), plus every work-site reserve, in
     * world axes. Paths keep off all of it.
     */
    public static List<ColonyConstruction.PlotRect> groundAreas(MinecraftServer server, UUID colonyId) {
        List<ColonyConstruction.PlotRect> reserves = WorkSiteWork.reserves(server, colonyId);
        List<ColonyConstruction.PlotRect> buildings = buildingAreas(server, colonyId);
        if (reserves.isEmpty()) {
            return buildings;
        }
        List<ColonyConstruction.PlotRect> out = new java.util.ArrayList<>(buildings);
        out.addAll(reserves);
        return out;
    }

    /**
     * The ground every finished structure of this colony stands on (its plot when it has one, else its
     * footprint), plus the active site's (its plot, else its footprint), in world axes. Work sites keep
     * off all of it.
     */
    static List<ColonyConstruction.PlotRect> buildingAreas(MinecraftServer server, UUID colonyId) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        if (plan == null) {
            return List.of();
        }
        List<ColonyConstruction.PlotRect> out = new java.util.ArrayList<>();
        for (ColonyConstruction.Structure structure : plan.structures()) {
            Blueprint look = ColonyStyles.look(server, structure.blueprint(), structure.styleOrNull());
            out.add(structure.area(look == null ? 1 : look.width(structure.rotation()),
                    look == null ? 1 : look.depth(structure.rotation())));
        }
        for (ColonyConstruction.Plan.Build build : plan.builds()) {
            ColonyConstruction.PlotRect area = areaOf(server, build);
            if (area != null) {
                out.add(area);
            }
        }
        return out;
    }

    @Nullable
    private static ColonyConstruction.Plan planOf(@Nullable MinecraftServer server, @Nullable UUID colonyId) {
        if (server == null || colonyId == null) {
            return null;
        }
        return ColonyConstruction.get(server).peek(colonyId);
    }

    // --- gates --------------------------------------------------------------

    @Nullable
    public static IdleReason workBlocker(Colony colony) {
        if (Morale.workStopped(colony)) {
            return IdleReason.WORK_STOPPED;
        }
        if (LifeSupport.stateOf(colony) == LifeSupport.State.FAILED) {
            return IdleReason.LIFE_SUPPORT;
        }
        if (NeroColoniesConfig.CONSTRUCTION_REQUIRES_COLONIST.get() && colony.population() <= 0) {
            return IdleReason.NO_COLONISTS;
        }
        return null;
    }

    @Nullable
    private static Blueprint activeBlueprint(MinecraftServer server, ColonyConstruction.Plan.Build build) {
        // The look the build was started in, so a style change never reshapes a building mid-build.
        return ColonyStyles.look(server, build.active(), build.activeStyle());
    }

    // --- choosing what, and where -------------------------------------------

    @Nullable
    private static Blueprint startNext(MinecraftServer server, ServerLevel level, Colony colony,
            ColonyStage stage, State state, ColonyConstruction.Plan plan, ColonyConstruction index) {
        // 1. Hand-placed plans first. A plan whose site has been blocked since is dropped. A mod building
        //    whose bill is not in storage yet keeps its place in the queue and lets the next plan go ahead.
        int queued = 0;
        while (queued < plan.queue().size()) {
            ColonyConstruction.Planned planned = plan.queue().get(queued);
            Identifier style = ColonyStyles.styleOf(server, colony.colonyId());
            Blueprint blueprint = ColonyStyles.look(server, planned.blueprint(), style);
            if (blueprint != null && blueprint.hasGrid() && awaitingBill(server, colony.colonyId(), blueprint)) {
                queued++;
                continue;
            }
            plan.cancelPlanned(queued);
            index.touch();
            if (blueprint == null || !blueprint.hasGrid()) {
                continue;
            }
            Site site = evaluateSiteAt(server, level, colony, blueprint, planned.origin(), planned.rotation(),
                    null);
            if (site != null) {
                plan.begin(blueprint.id(), style, site.corner(), planned.rotation(),
                        blueprint.buildOrder().size(), site.plot());
                state.status = IdleReason.BUILDING;
                return blueprint;
            }
        }

        // 2. Upgrades of standing buildings. A bigger level grows into the building's plot.
        java.util.Map<Identifier, Blueprint> standard = ColonyDefinitions.blueprintsForServer(server);
        List<ColonyConstruction.Structure> structures = plan.structures();
        for (int i = 0; i < structures.size(); i++) {
            ColonyConstruction.Structure structure = structures.get(i);
            if (plan.upgrading(i)) {
                continue; // already being upgraded at another site
            }
            Blueprint current = standard.get(structure.blueprint());
            if (current == null || current.upgradeTo().isEmpty()) {
                continue;
            }
            Blueprint nextBase = standard.get(current.upgradeTo().get());
            if (nextBase == null || !current.hasGrid() || !nextBase.hasGrid() || Plots.shrinks(current, nextBase)) {
                continue; // a level that shrinks is no upgrade at all
            }
            // The next level in the building's own style (its standard look where the style has none).
            Blueprint next = ColonyStyles.look(server, nextBase.id(), structure.styleOrNull());
            if (next == null || !next.hasGrid() || !stage.atLeast(next.stage())
                    || !next.availableTo(colony.colonyType())
                    || !researched(colony, next)
                    || !wonderAllows(colony, stage, nextBase, 1)
                    || awaitingBill(server, colony.colonyId(), next, current)) {
                continue;
            }
            BlockPos corner = upgradeCorner(server, level, colony, plan, i, structure, current, next);
            if (corner == null) {
                continue; // no room to grow; the building stays as it is
            }
            plan.beginUpgrade(i, next.id(), corner, next.buildOrder().size());
            index.touch();
            state.status = IdleReason.BUILDING;
            return next;
        }

        if (plan.totalBuilt() + plan.newBuilds() >= autoStructureCap(stage)) {
            state.status = IdleReason.CAP_REACHED;
            return null;
        }
        if (state.cooldown > 0) {
            state.cooldown--;
            state.status = IdleReason.NO_SITE;
            return null;
        }

        // 3. The autonomous planner. Each cycle the most urgent eligible blueprints are tried against
        //    the same slice of the site spiral. When a whole sweep finds nowhere for them, the next
        //    sweep starts with the blueprints after them, so one building that fits nowhere never
        //    holds up the rest.
        state.status = IdleReason.NOTHING_NEEDED;
        int start = state.candidateCursor;
        int seen = 0;
        int tried = 0;
        boolean allSwept = true;
        Identifier style = ColonyStyles.styleOf(server, colony.colonyId());
        java.util.Map<Identifier, za.co.neroland.nerocolonies.content.ColonyStyle> styles =
                ColonyDefinitions.stylesForServer(server);
        for (Blueprint candidate : ColonyDefinitions.blueprintsByPriority(server)) {
            if (!eligible(colony, stage, plan, candidate)) {
                continue;
            }
            Blueprint blueprint = ColonyStyles.look(styles, candidate, style);
            if (awaitingBill(server, colony.colonyId(), blueprint)) {
                continue; // a mod building waits, unseen, until its whole bill is in storage
            }
            if (blueprint.height() > NeroColoniesConfig.MAX_BLUEPRINT_HEIGHT.get()) {
                continue; // this style's version is taller than the server builds
            }
            state.status = IdleReason.NO_SITE;
            if (seen++ < state.blueprintOffset) {
                continue;
            }
            if (tried >= BLUEPRINTS_PER_CYCLE) {
                break;
            }
            tried++;
            state.candidateCursor = start;
            state.sweptOut = false;
            Site site = findSite(server, level, colony, state, blueprint);
            if (site != null) {
                plan.begin(blueprint.id(), style, site.corner(), site.rotation(), blueprint.buildOrder().size(),
                        site.plot());
                index.touch();
                state.candidateCursor = 1;
                state.blueprintOffset = 0;
                state.sweptOut = false;
                state.status = IdleReason.BUILDING;
                return blueprint;
            }
            allSwept &= state.sweptOut;
        }
        state.sweptOut = false;
        if (tried == 0) {
            // Past the end of the list: every eligible blueprint has had a full sweep. Rest, then
            // start again from the most urgent.
            if (state.blueprintOffset > 0) {
                state.blueprintOffset = 0;
                state.cooldown = SEARCH_COOLDOWN_CYCLES;
            }
            state.candidateCursor = 1;
            return null;
        }
        if (allSwept) {
            state.candidateCursor = 1;
            state.blueprintOffset += tried;
        } else {
            state.candidateCursor = start + CANDIDATES_PER_CYCLE;
        }
        return null;
    }

    /**
     * The autonomous structure cap. {@code maxAutoStructures} is the cap for a Settled colony; each
     * stage past that adds the same again, so a growing colony keeps building.
     */
    private static int autoStructureCap(ColonyStage stage) {
        int base = Math.max(0, NeroColoniesConfig.MAX_AUTO_STRUCTURES.get());
        int stagesPastSettled = Math.max(0, stage.ordinal() - ColonyStage.SETTLED.ordinal());
        return base * (1 + stagesPastSettled);
    }

    private static boolean researched(Colony colony, Blueprint blueprint) {
        return blueprint.research().isEmpty()
                || colony.researchUnlocked().contains(blueprint.research().get().toString());
    }

    /** Whether the colony may start this blueprint on its own right now. */
    static boolean eligible(Colony colony, ColonyStage stage, ColonyConstruction.Plan plan,
            Blueprint blueprint) {
        // Buildings under way count as standing, so concurrent sites never overshoot a max (since 1.0.3).
        int standing = plan.builtCountWithUpgrades(blueprint, ColonyDefinitions.blueprints())
                + plan.newBuildsOf(blueprint.id());
        if (!blueprint.hasGrid() || blueprint.max() <= 0 || standing >= blueprint.max()) {
            return false;
        }
        if (!blueprint.availableTo(colony.colonyType())) {
            return false; // filtered to another kind of colony (colony_types)
        }
        if (stage == ColonyStage.FOUNDING ? !blueprint.starter() : !stage.atLeast(blueprint.stage())) {
            return false;
        }
        if (blueprint.level() > 1) {
            return false; // higher levels arrive only as upgrades of the level below
        }
        if (!wonderAllows(colony, stage, blueprint, standing)) {
            return false; // a wonder: its stage and colony types, and one of it per colony
        }
        if (blueprint.width() > NeroColoniesConfig.MAX_BLUEPRINT_FOOTPRINT.get()
                || blueprint.depth() > NeroColoniesConfig.MAX_BLUEPRINT_FOOTPRINT.get()
                || blueprint.height() > NeroColoniesConfig.MAX_BLUEPRINT_HEIGHT.get()) {
            return false;
        }
        if (!researched(colony, blueprint)) {
            return false;
        }
        if (blueprint.category() == Blueprint.Category.HOUSING && !blueprint.starter()) {
            // One new house at a time: the headroom it answers is only read once it stands.
            return colony.housingCapacity() - colony.population() < HOUSING_HEADROOM && !housingUnderWay(plan);
        }
        return true;
    }

    /** Whether a new (not upgraded) house is being built right now. */
    private static boolean housingUnderWay(ColonyConstruction.Plan plan) {
        for (ColonyConstruction.Plan.Build build : plan.builds()) {
            if (!build.isUpgrade() && ColonyDefinitions.blueprint(build.active())
                    .map(b -> b.category() == Blueprint.Category.HOUSING && !b.starter()).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A chosen site: the building's minimum corner (with its Y), its rotation, and the plot set aside for
     * its bigger levels ({@code null} when its upgrade chain never grows).
     */
    public record Site(BlockPos corner, Rotation rotation, ColonyConstruction.PlotRect plot) {
    }

    /**
     * The ground {@code blueprint}'s upgrade chain needs, unrotated, under the server's size limits. The
     * chain is read from the standard blueprints: a style keeps every building's width and depth.
     */
    public static Plots.Reserve reserveFor(MinecraftServer server, Blueprint blueprint) {
        java.util.Map<Identifier, Blueprint> standard = ColonyDefinitions.blueprintsForServer(server);
        Blueprint base = standard.get(blueprint.id());
        return Plots.reserve(standard, base == null ? blueprint : base,
                NeroColoniesConfig.MAX_BLUEPRINT_FOOTPRINT.get(), NeroColoniesConfig.MAX_BLUEPRINT_HEIGHT.get());
    }

    @Nullable
    private static Site findSite(MinecraftServer server, ServerLevel level, Colony colony, State state,
            Blueprint blueprint) {
        Plots.Reserve reserve = reserveFor(server, blueprint);
        Plots.Reserve own = Plots.grows(reserve, blueprint) ? footprintOf(blueprint) : null;
        int stride = Math.max(reserve.width(), reserve.depth()) + SITE_GAP;
        int rings = Math.max(1, colony.claimRadius() / stride);
        int cells = (2 * rings + 1) * (2 * rings + 1);
        BlockPos beacon = colony.beaconPos();
        int above = SiteHeights.above(level);
        int below = SiteHeights.below(level);
        boolean climbs = above > NEAR_HEIGHT || below > NEAR_HEIGHT;
        // Round the claim once near the beacon's own height, then once more up the hills and down the valleys.
        int limit = climbs ? SiteHeights.sweep(cells) : cells;
        SiteHeights.Way way = new SiteHeights.Way(level, colony);

        int examined = 0;
        while (examined < CANDIDATES_PER_CYCLE && state.candidateCursor < limit) {
            int index = state.candidateCursor++;
            examined++;
            int place = SiteHeights.cellAt(index, cells);
            if (place < 0) {
                continue;
            }
            boolean far = index >= cells;
            int up = far ? above : Math.min(above, NEAR_HEIGHT);
            int down = far ? below : Math.min(below, NEAR_HEIGHT);
            int[] cell = ringCell(place);
            int centreX = beacon.getX() + cell[0] * stride;
            int centreZ = beacon.getZ() + cell[1] * stride;
            Rotation rotation = blueprint.rotate() ? faceBeacon(cell[0], cell[1]) : Rotation.NONE;
            int w = Plots.turnedWidth(reserve.width(), reserve.depth(), rotation);
            int d = Plots.turnedDepth(reserve.width(), reserve.depth(), rotation);
            Site site = evaluate(server, level, colony, blueprint, rotation, centreX - w / 2, centreZ - d / 2,
                    reserve, up, down, null);
            if (site != null && !way.reaches(site.corner(), w, d, centreX - w / 2, centreZ - d / 2, rotation)) {
                continue;
            }
            if (site == null && own != null) {
                // No room for the whole plot here: build on the footprint alone. It can still grow later
                // if the ground around it is free.
                int ow = blueprint.width(rotation);
                int od = blueprint.depth(rotation);
                site = evaluate(server, level, colony, blueprint, rotation, centreX - ow / 2, centreZ - od / 2, own,
                        up, down, null);
                if (site != null && !way.reaches(site.corner(), ow, od, centreX - ow / 2, centreZ - od / 2, rotation)) {
                    continue;
                }
            }
            if (site != null) {
                return site;
            }
        }
        if (state.candidateCursor >= limit) {
            state.sweptOut = true;
        }
        return null;
    }

    /**
     * The rotation that turns a blueprint's front (its +Z, south face) towards the beacon, for a site
     * offset {@code (dx, dz)} from it. Pure; unit-tested.
     */
    public static Rotation faceBeacon(int dx, int dz) {
        if (Math.abs(dz) >= Math.abs(dx)) {
            return dz > 0 ? Rotation.CLOCKWISE_180 : Rotation.NONE;
        }
        return dx > 0 ? Rotation.CLOCKWISE_90 : Rotation.COUNTERCLOCKWISE_90;
    }

    /**
     * Checks a hand-picked corner (from a plan or the planner preview) and returns it with its
     * resolved Y, or null if the building will not fit there now. {@code corner} is the building's own
     * minimum corner; when its upgrade chain grows, the plot around it is reserved if the ground allows,
     * and otherwise the building is placed on its own footprint.
     */
    @Nullable
    public static BlockPos evaluateAt(MinecraftServer server, ServerLevel level, Colony colony,
            Blueprint blueprint, BlockPos corner, Rotation rotation) {
        return evaluateAt(server, level, colony, blueprint, corner, rotation, null);
    }

    /** The same, telling {@code why} the reason when the building doesn't fit (the last one told counts). */
    @Nullable
    static BlockPos evaluateAt(MinecraftServer server, ServerLevel level, Colony colony,
            Blueprint blueprint, BlockPos corner, Rotation rotation, @Nullable Consumer<PlanRefusal> why) {
        Site site = evaluateSiteAt(server, level, colony, blueprint, corner, rotation, why);
        return site == null ? null : site.corner();
    }

    /** {@link #evaluateAt}, returning the plot as well. */
    @Nullable
    static Site evaluateSiteAt(MinecraftServer server, ServerLevel level, Colony colony, Blueprint blueprint,
            BlockPos corner, Rotation rotation, @Nullable Consumer<PlanRefusal> why) {
        Plots.Reserve reserve = reserveFor(server, blueprint);
        BlockPos plotCorner = Plots.plotCorner(corner, reserve.width(), reserve.depth(), blueprint.width(),
                blueprint.depth(), rotation);
        Site site = evaluate(server, level, colony, blueprint, rotation, plotCorner.getX(), plotCorner.getZ(),
                reserve, SiteHeights.above(level), SiteHeights.below(level), why);
        if (site == null && Plots.grows(reserve, blueprint)) {
            // The whole plot does not fit: a hand plan is never refused over it.
            site = evaluate(server, level, colony, blueprint, rotation, corner.getX(), corner.getZ(),
                    footprintOf(blueprint), SiteHeights.above(level), SiteHeights.below(level), why);
        }
        return site;
    }

    /** A building's own unrotated footprint as a reserve: no plot beyond it. */
    private static Plots.Reserve footprintOf(Blueprint blueprint) {
        return new Plots.Reserve(blueprint.width(), blueprint.depth());
    }

    /**
     * Whether a turned building fits with its plot's minimum corner at {@code (plotX, plotZ)}. When the
     * reserve is no bigger than the blueprint, the plot is the building's own footprint and no plot is
     * recorded. The ground checks (claim, loaded, level, near the beacon, the street) run over the whole
     * plot; the per-block checks run over the building's own cells.
     */
    @Nullable
    private static Site evaluate(MinecraftServer server, ServerLevel level, Colony colony,
            Blueprint blueprint, Rotation rotation, int plotX, int plotZ, Plots.Reserve reserve,
            int above, int below, @Nullable Consumer<PlanRefusal> why) {
        boolean plotted = Plots.grows(reserve, blueprint);
        int beaconY = colony.beaconPos().getY();
        int areaX = Plots.turnedWidth(reserve.width(), reserve.depth(), rotation);
        int areaZ = Plots.turnedDepth(reserve.width(), reserve.depth(), rotation);
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        int highX = 0;
        int highZ = 0;
        int lowX = 0;
        int lowZ = 0;

        for (int dx = 0; dx < areaX; dx++) {
            for (int dz = 0; dz < areaZ; dz++) {
                int x = plotX + dx;
                int z = plotZ + dz;
                if (!colony.contains(new BlockPos(x, beaconY, z))) {
                    return refuse(why, PlanRefusal.Kind.CLAIM, x, z);
                }
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    return refuse(why, PlanRefusal.Kind.NOT_LOADED);
                }
                int ground = groundAt(level, x, z);
                if (ground < lowest) {
                    lowest = ground;
                    lowX = x;
                    lowZ = z;
                }
                if (ground > highest) {
                    highest = ground;
                    highX = x;
                    highZ = z;
                }
            }
        }
        if (lowest == Integer.MAX_VALUE || highest - lowest > FLATNESS) {
            // Heights as a player reads them: the block on top, not the air above it.
            return refuse(why, PlanRefusal.Kind.UNEVEN, new BlockPos(lowX, lowest - 1, lowZ),
                    new BlockPos(highX, highest - 1, highZ), FLATNESS);
        }
        int baseY = lowest;
        PlanRefusal height = PlanRefusal.height(baseY - 1, beaconY - 1, below, above);
        if (height != null) {
            return refuse(why, height);
        }
        if (plotted) {
            // The bigger levels will stand on the whole plot: solid ground under every column of it.
            for (int dx = 0; dx < areaX; dx++) {
                for (int dz = 0; dz < areaZ; dz++) {
                    BlockPos under = new BlockPos(plotX + dx, baseY - 1, plotZ + dz);
                    if (level.getBlockState(under).canBeReplaced()) {
                        return refuse(why, PlanRefusal.Kind.HOLLOW, under);
                    }
                }
            }
        }
        PlanRefusal neighbour = neighbour(server, colony, plotX, plotZ, areaX, areaZ, -1);
        if (neighbour != null) {
            return refuse(why, neighbour);
        }
        BlockPos offset = plotted
                ? Plots.tierOffset(reserve.width(), reserve.depth(), blueprint.width(), blueprint.depth(), rotation)
                : BlockPos.ZERO;
        BlockPos origin = new BlockPos(plotX + offset.getX(), baseY, plotZ + offset.getZ());
        boolean clearing = NeroColoniesConfig.LAND_CLEARING_ENABLED.get();
        for (BlockPos cell : blueprint.buildOrder()) {
            BlockPos pos = origin.offset(blueprint.rotate(cell, rotation));
            BlockState existing = level.getBlockState(pos);
            if (!givesWay(existing) && !(clearing && clearable(level, pos, existing))) {
                return refuse(why, PlanRefusal.Kind.IN_THE_WAY, existing.getBlock(), pos);
            }
            if (cell.getY() == 0 && level.getBlockState(pos.below()).canBeReplaced()) {
                return refuse(why, PlanRefusal.Kind.HOLLOW, pos.below()); // no floating structures
            }
        }
        if (livingTreeInside(level, blueprint, origin, rotation, pos -> false)) {
            return refuse(why, PlanRefusal.Kind.LIVING_TREE);
        }
        ColonyConstruction.PlotRect plot = plotted
                ? new ColonyConstruction.PlotRect(new BlockPos(plotX, baseY, plotZ), areaX, areaZ) : null;
        return new Site(origin, rotation, plot);
    }

    /** Tells {@code why} the reason when somebody asked for it, and answers "no site" either way. */
    @Nullable
    private static Site refuse(@Nullable Consumer<PlanRefusal> why, PlanRefusal.Kind kind, Object... args) {
        return why == null ? null : refuse(why, PlanRefusal.of(kind, args));
    }

    @Nullable
    private static Site refuse(@Nullable Consumer<PlanRefusal> why, PlanRefusal refusal) {
        if (why != null) {
            why.accept(refusal);
        }
        return null;
    }

    /**
     * Where the next level of a standing building goes, or {@code null} when it cannot be built now.
     * Inside the building's plot when it has one. Without a plot, a level of the same size goes on the
     * same corner, and a bigger one first sets aside a plot around the standing building
     * ({@link #adoptPlot}); when the ground for it is not free the upgrade simply waits.
     */
    @Nullable
    private static BlockPos upgradeCorner(MinecraftServer server, ServerLevel level, Colony colony,
            ColonyConstruction.Plan plan, int structureIndex, ColonyConstruction.Structure structure,
            Blueprint current, Blueprint next) {
        Rotation rotation = structure.rotation();
        ColonyConstruction.PlotRect plot = structure.plotOrNull();
        if (plot == null) {
            if (next.width() == current.width() && next.depth() == current.depth()) {
                return structure.origin();
            }
            plot = adoptPlot(server, level, colony, plan, structureIndex, structure, current, next);
            if (plot == null) {
                return null;
            }
            plan.setPlot(structureIndex, plot);
        }
        Plots.Reserve size = Plots.unturned(plot.sizeX(), plot.sizeZ(), rotation);
        if (!size.fits(next.width(), next.depth())) {
            return null;
        }
        BlockPos corner = Plots.tierCorner(plot.origin(), size.width(), size.depth(), next.width(), next.depth(),
                rotation);
        return new BlockPos(corner.getX(), structure.origin().getY(), corner.getZ());
    }

    /**
     * Sets aside a plot around a standing building that has none (built before its bigger levels
     * existed). Conservative: every column in the claim and loaded, the ground around the building
     * within {@value #FLATNESS} of its base, clear of every other building's ground, and every cell of
     * the next level outside the standing footprint free or clearable. Cheap checks first.
     */
    @Nullable
    private static ColonyConstruction.PlotRect adoptPlot(MinecraftServer server, ServerLevel level, Colony colony,
            ColonyConstruction.Plan plan, int structureIndex, ColonyConstruction.Structure structure,
            Blueprint current, Blueprint next) {
        Plots.Reserve reserve = reserveFor(server, current);
        if (!reserve.fits(next.width(), next.depth())) {
            return null; // the next level is over the server's limits
        }
        Rotation rotation = structure.rotation();
        BlockPos standing = structure.origin();
        int baseY = standing.getY();
        BlockPos corner = Plots.plotCorner(standing, reserve.width(), reserve.depth(), current.width(),
                current.depth(), rotation);
        int areaX = Plots.turnedWidth(reserve.width(), reserve.depth(), rotation);
        int areaZ = Plots.turnedDepth(reserve.width(), reserve.depth(), rotation);
        for (int dx = 0; dx < areaX; dx++) {
            for (int dz = 0; dz < areaZ; dz++) {
                int x = corner.getX() + dx;
                int z = corner.getZ() + dz;
                if (!colony.contains(new BlockPos(x, baseY, z)) || !level.hasChunk(x >> 4, z >> 4)) {
                    return null;
                }
            }
        }
        if (overlapsStructure(server, colony, corner.getX(), corner.getZ(), areaX, areaZ, structureIndex)) {
            return null;
        }
        int oldX = current.width(rotation);
        int oldZ = current.depth(rotation);
        for (int dx = 0; dx < areaX; dx++) {
            for (int dz = 0; dz < areaZ; dz++) {
                int x = corner.getX() + dx;
                int z = corner.getZ() + dz;
                if (insideColumn(x, z, standing, oldX, oldZ)) {
                    continue; // the standing building: its roof is not the ground
                }
                if (Math.abs(groundAt(level, x, z) - baseY) > FLATNESS) {
                    return null;
                }
            }
        }
        BlockPos nextCorner = Plots.tierCorner(corner, reserve.width(), reserve.depth(), next.width(), next.depth(),
                rotation);
        BlockPos origin = new BlockPos(nextCorner.getX(), baseY, nextCorner.getZ());
        boolean clearing = NeroColoniesConfig.LAND_CLEARING_ENABLED.get();
        for (BlockPos cell : next.buildOrder()) {
            BlockPos pos = origin.offset(next.rotate(cell, rotation));
            if (insideColumn(pos.getX(), pos.getZ(), standing, oldX, oldZ)) {
                continue;
            }
            BlockState existing = level.getBlockState(pos);
            if (!givesWay(existing) && !(clearing && clearable(level, pos, existing))) {
                return null;
            }
            if (cell.getY() == 0 && level.getBlockState(pos.below()).canBeReplaced()) {
                return null; // no floating structures
            }
        }
        if (livingTreeInside(level, next, origin, rotation,
                pos -> insideColumn(pos.getX(), pos.getZ(), standing, oldX, oldZ))) {
            return null;
        }
        return new ColonyConstruction.PlotRect(new BlockPos(corner.getX(), baseY, corner.getZ()), areaX, areaZ);
    }

    /** Whether the column {@code (x, z)} lies in the {@code sizeX × sizeZ} rectangle at {@code corner}. */
    private static boolean insideColumn(int x, int z, BlockPos corner, int sizeX, int sizeZ) {
        return x >= corner.getX() && x < corner.getX() + sizeX && z >= corner.getZ() && z < corner.getZ() + sizeZ;
    }

    /** The ground surface at a column, ignoring vegetation (trees, plants, snow). */
    public static int groundAt(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, y - 1, z);
        int floor = level.getMinY();
        while (cursor.getY() > floor) {
            BlockState state = level.getBlockState(cursor);
            if (!state.isAir() && !state.is(VEGETATION)) {
                break;
            }
            cursor.move(Direction.DOWN);
        }
        return cursor.getY() + 1;
    }

    /**
     * Whether a rectangle of ground (minimum corner {@code (x, z)}, turned size), widened by the street
     * gap, touches another finished structure's ground: its plot when it has one, else its footprint.
     * The structure at index {@code skip} is left out (-1 for none).
     */
    private static boolean overlapsStructure(MinecraftServer server, Colony colony, int x, int z, int sizeX,
            int sizeZ, int skip) {
        return neighbour(server, colony, x, z, sizeX, sizeZ, skip) != null;
    }

    /** {@link #overlapsStructure}, naming what is in the way; {@code null} when the ground is free. */
    @Nullable
    private static PlanRefusal neighbour(MinecraftServer server, Colony colony, int x, int z, int sizeX,
            int sizeZ, int skip) {
        ColonyConstruction.Plan plan = planOf(server, colony.colonyId());
        if (plan == null) {
            return WorkSiteWork.overlapsReserve(server, colony.colonyId(), x, z, sizeX, sizeZ, SITE_GAP)
                    ? PlanRefusal.of(PlanRefusal.Kind.WORK_SITE, SITE_GAP) : null;
        }
        List<ColonyConstruction.Structure> structures = plan.structures();
        for (int i = 0; i < structures.size(); i++) {
            if (i == skip) {
                continue;
            }
            ColonyConstruction.Structure structure = structures.get(i);
            Blueprint other = ColonyStyles.look(server, structure.blueprint(), structure.styleOrNull());
            ColonyConstruction.PlotRect area = structure.area(
                    other == null ? 1 : other.width(structure.rotation()),
                    other == null ? 1 : other.depth(structure.rotation()));
            if (!Plots.apart(x, z, sizeX, sizeZ, area.origin().getX(), area.origin().getZ(), area.sizeX(),
                    area.sizeZ(), SITE_GAP)) {
                return tooClose(other);
            }
        }
        // Every site under way keeps the same street (since 1.0.3 there may be several). An upgrade's own
        // site stands on its structure's ground, which the caller already leaves out.
        for (ColonyConstruction.Plan.Build build : plan.builds()) {
            if (build.isUpgrade() && build.upgradingIndex() == skip) {
                continue;
            }
            ColonyConstruction.PlotRect area = areaOf(server, build);
            if (area != null && !Plots.apart(x, z, sizeX, sizeZ, area.origin().getX(), area.origin().getZ(),
                    area.sizeX(), area.sizeZ(), SITE_GAP)) {
                return tooClose(ColonyStyles.look(server, build.active(), build.activeStyle()));
            }
        }
        // Work sites (quarries and fields) keep the same street gap as buildings.
        return WorkSiteWork.overlapsReserve(server, colony.colonyId(), x, z, sizeX, sizeZ, SITE_GAP)
                ? PlanRefusal.of(PlanRefusal.Kind.WORK_SITE, SITE_GAP) : null;
    }

    private static PlanRefusal tooClose(@Nullable Blueprint other) {
        return other == null ? PlanRefusal.of(PlanRefusal.Kind.NEIGHBOUR_UNKNOWN, SITE_GAP)
                : PlanRefusal.of(PlanRefusal.Kind.NEIGHBOUR,
                        net.minecraft.network.chat.Component.translatable(other.nameKey()), SITE_GAP);
    }

    /** Whether the colony keeps its hands off this block: it is protected or part of a living tree. */
    public static boolean offLimits(BlockState state) {
        return state.is(PROTECTED) || state.is(LIVING_TREES);
    }

    /** Whether an upgrade leaves this block where it is: it is protected or holds something. */
    public static boolean staysInUpgrades(BlockState state) {
        return state.is(PROTECTED) || state.hasBlockEntity();
    }

    /** Whether a new block may simply take this one's place. The hanging parts of a living tree may not go. */
    private static boolean givesWay(BlockState state) {
        return state.canBeReplaced() && !state.is(LIVING_TREES);
    }

    /**
     * Whether part of a living tree grows into the cells {@code blueprint} wants empty. Cells {@code skip}
     * accepts belong to the building that already stands there.
     */
    private static boolean livingTreeInside(ServerLevel level, Blueprint blueprint, BlockPos origin,
            Rotation rotation, Predicate<BlockPos> skip) {
        for (BlockPos cell : blueprint.clearCells()) {
            BlockPos pos = origin.offset(blueprint.rotate(cell, rotation));
            if (!skip.test(pos) && level.getBlockState(pos).is(LIVING_TREES)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the colony may break this block to make room: natural, unprotected, no block entity. */
    static boolean clearable(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(CLEARABLE) && !offLimits(state) && !state.hasBlockEntity()
                && level.getBlockEntity(pos) == null;
    }

    /** The {@code index}-th cell of a square spiral out from the origin. */
    private static int[] ringCell(int index) {
        if (index <= 0) {
            return new int[] {0, 0};
        }
        int ring = 1;
        int start = 1;
        while (index >= start + 8 * ring) {
            start += 8 * ring;
            ring++;
        }
        int offset = index - start;
        int side = 2 * ring;
        return switch (offset / side) {
            case 0 -> new int[] {-ring + offset % side, -ring};
            case 1 -> new int[] {ring, -ring + offset % side};
            case 2 -> new int[] {ring - offset % side, ring};
            default -> new int[] {-ring, ring - offset % side};
        };
    }

    // --- clearing and building ------------------------------------------------

    /**
     * Clears natural blocks from the blueprint's clear cells, top down. During an upgrade it also takes
     * down what the old level itself placed in a cell the new level wants empty (an old wall inside a
     * bigger building); anything else there stays. Returns budget used.
     */
    private static int clearSite(ServerLevel level, Colony colony, Blueprint blueprint,
            ColonyConstruction.Plan.Build plan, SiteMemory state, int budget) {
        boolean clearing = NeroColoniesConfig.LAND_CLEARING_ENABLED.get();
        OldLevel old = OldLevel.of(level.getServer(), plan);
        if ((!clearing && old == null) || plan.origin() == null || budget <= 0) {
            return 0;
        }
        List<BlockPos> cells = blueprint.clearCells();
        int used = 0;
        int examined = 0;
        while (used < budget && state.clearCursor < cells.size() && examined < MAX_CLEAR_CELLS_PER_CYCLE) {
            examined++;
            // Top down, so trees come down from the crown and sand never ends up floating.
            BlockPos cell = cells.get(cells.size() - 1 - state.clearCursor);
            BlockPos pos = plan.origin().offset(blueprint.rotate(cell, plan.rotation()));
            if (!level.isLoaded(pos)) {
                break;
            }
            state.clearCursor++;
            if (!colony.contains(pos)) {
                continue;
            }
            BlockState existing = level.getBlockState(pos);
            if (existing.isAir() || existing.canBeReplaced()) {
                continue;
            }
            if ((clearing && clearable(level, pos, existing))
                    || (old != null && old.placed(level, pos, existing))) {
                breakToStorage(level, colony, pos, existing);
                used++;
            }
        }
        return used;
    }

    // --- fluids (since 1.0.0) ----------------------------------------------------

    /**
     * Takes water and lava away from the active site's band (its footprint and {@value FluidRules#MARGIN} block
     * round it, up to its height), a few cells a cycle, wrapping round so fluid that flows back in is met again.
     * A wet building (see {@link FluidRules#wetPalette}) keeps its fluids, and so does the level it upgrades.
     */
    private static void clearFluids(ServerLevel level, Colony colony, Blueprint blueprint,
            ColonyConstruction.Plan.Build plan, SiteMemory state) {
        if (!NeroColoniesConfig.FLUID_CLEARING_ENABLED.get() || plan.origin() == null || wet(blueprint)) {
            return;
        }
        OldLevel old = OldLevel.of(level.getServer(), plan);
        if (old != null && wet(old.look())) {
            return;
        }
        FluidBand band = new FluidBand(blueprint, plan.origin(), plan.rotation());
        int size = band.size();
        if (size <= 0) {
            return;
        }
        int cleared = 0;
        for (int n = 0; n < Math.min(size, MAX_FLUID_CELLS_PER_CYCLE) && cleared < MAX_FLUID_CLEARS_PER_CYCLE; n++) {
            int index = Math.floorMod(state.fluidCursor, size);
            BlockPos pos = band.cell(index);
            if (pos == null || !level.isLoaded(pos)) {
                state.fluidCursor = 0; // the chunk is away: start again from the top next cycle
                return;
            }
            state.fluidCursor = index + 1;
            FluidRules.Action action = fluidAction(level, colony, band, pos);
            if (action != FluidRules.Action.LEAVE && applyFluid(level, colony, pos, action)) {
                cleared++;
            }
        }
    }

    /** Whether a building keeps its own fluids: its blueprint places water, lava or a waterlogged block. */
    static boolean wet(@Nullable Blueprint look) {
        return look != null && FluidRules.wetPalette(look.palette().values());
    }

    /**
     * One building's fluid band, in world axes: its footprint (turned) from {@code origin}, grown by
     * {@value FluidRules#MARGIN}, from its base layer up to its height.
     */
    record FluidBand(Blueprint look, BlockPos origin, Rotation rotation) {

        int sizeX() {
            return this.look.width(this.rotation);
        }

        int sizeZ() {
            return this.look.depth(this.rotation);
        }

        int size() {
            return FluidRules.bandSize(sizeX(), sizeZ(), this.look.height(), FluidRules.MARGIN);
        }

        @Nullable
        BlockPos cell(int index) {
            int[] rel = FluidRules.bandCell(index, sizeX(), sizeZ(), this.look.height(), FluidRules.MARGIN);
            return rel == null ? null : this.origin.offset(rel[0], rel[1], rel[2]);
        }

        boolean contains(BlockPos pos) {
            return FluidRules.inBand(pos.getX() - this.origin.getX(), pos.getY() - this.origin.getY(),
                    pos.getZ() - this.origin.getZ(), sizeX(), sizeZ(), this.look.height(), FluidRules.MARGIN);
        }

        boolean inFootprint(BlockPos pos) {
            return FluidRules.inFootprint(pos.getX() - this.origin.getX(), pos.getZ() - this.origin.getZ(),
                    sizeX(), sizeZ());
        }

        /** The state the blueprint has at a cell of the footprint, or null (air, a clear cell, or outside). */
        @Nullable
        BlockState expectedAt(BlockPos pos) {
            int rx = pos.getX() - this.origin.getX();
            int ry = pos.getY() - this.origin.getY();
            int rz = pos.getZ() - this.origin.getZ();
            if (rx < 0 || ry < 0 || rz < 0 || rx >= sizeX() || rz >= sizeZ() || ry >= this.look.height()) {
                return null;
            }
            BlockPos cell = Blueprint.unrotate(new BlockPos(rx, ry, rz), this.look.width(), this.look.depth(),
                    this.rotation);
            return this.look.stateAt(cell.getX(), cell.getY(), cell.getZ(), this.rotation);
        }
    }

    /** What a cell holds, fluid-wise, as {@link FluidRules} sees it. */
    static FluidRules.Kind fluidKind(BlockState state) {
        boolean waterOrLava = !state.getFluidState().isEmpty()
                && (state.getFluidState().is(FluidTags.WATER) || state.getFluidState().is(FluidTags.LAVA));
        return FluidRules.kind(waterOrLava, state.getBlock() instanceof LiquidBlock, waterlogged(state),
                state.canBeReplaced());
    }

    private static boolean waterlogged(BlockState state) {
        return state.hasProperty(BlockStateProperties.WATERLOGGED)
                && state.getValue(BlockStateProperties.WATERLOGGED);
    }

    private static boolean guarded(ServerLevel level, BlockPos pos, BlockState state) {
        return offLimits(state) || state.hasBlockEntity() || level.getBlockEntity(pos) != null;
    }

    /**
     * What to do with the fluid in one cell of a building's band, re-reading the world: the claim, a protected
     * block or block entity, the building's own block there, and whether a neighbour the colony leaves feeds it.
     * Cells of the margin that belong to another of the colony's buildings are left to that building.
     */
    static FluidRules.Action fluidAction(ServerLevel level, Colony colony, FluidBand band, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        FluidRules.Kind kind = fluidKind(state);
        if (kind == FluidRules.Kind.NONE || kind == FluidRules.Kind.OTHER) {
            return FluidRules.Action.LEAVE;
        }
        BlockState expected = band.expectedAt(pos);
        boolean own = expected != null && state.is(expected.getBlock()) && !waterlogged(expected);
        boolean fed = false;
        if (kind != FluidRules.Kind.WATERLOGGED) {
            for (Direction side : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST,
                    Direction.WEST, Direction.UP}) {
                BlockPos next = pos.relative(side);
                if (!level.isLoaded(next)) {
                    fed = true; // unknown: leave it
                    break;
                }
                BlockState near = level.getBlockState(next);
                FluidRules.Kind nearKind = fluidKind(near);
                if (FluidRules.feeds(nearKind != FluidRules.Kind.NONE, band.contains(next), colony.contains(next),
                        nearKind, nearKind != FluidRules.Kind.NONE && guarded(level, next, near))) {
                    fed = true;
                    break;
                }
            }
        }
        FluidRules.Action action = FluidRules.decide(kind, colony.contains(pos), guarded(level, pos, state), fed,
                expected != null, own);
        if (action != FluidRules.Action.LEAVE && !band.inFootprint(pos) && level.getServer() != null
                && insideOtherStructure(level.getServer(), colony.colonyId(), pos, band.origin())) {
            return FluidRules.Action.LEAVE;
        }
        return action;
    }

    /**
     * Takes the fluid out of one cell: a liquid or a water plant becomes air (a plant's drops go to colony
     * storage), the building's own waterlogged block is drained. The caller decided the cell with
     * {@link #fluidAction}. Returns whether anything changed.
     */
    static boolean applyFluid(ServerLevel level, Colony colony, BlockPos pos, FluidRules.Action action) {
        BlockState state = level.getBlockState(pos);
        switch (action) {
            case REMOVE -> {
                if (!(state.getBlock() instanceof LiquidBlock)) {
                    breakToStorage(level, colony, pos, state); // seagrass and the like: drops to storage
                }
                return level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            case DRAIN -> {
                if (!waterlogged(state)) {
                    return false;
                }
                return level.setBlock(pos, state.setValue(BlockStateProperties.WATERLOGGED, false),
                        Block.UPDATE_ALL);
            }
            default -> {
                return false;
            }
        }
    }

    /** Whether {@code pos} lies in the footprint of a finished structure other than the one at {@code ownOrigin}. */
    private static boolean insideOtherStructure(MinecraftServer server, UUID colonyId, BlockPos pos,
            BlockPos ownOrigin) {
        ColonyConstruction.Plan plan = planOf(server, colonyId);
        if (plan == null) {
            return false;
        }
        for (ColonyConstruction.Structure structure : plan.structures()) {
            if (structure.origin().equals(ownOrigin)) {
                continue;
            }
            Blueprint look = ColonyStyles.look(server, structure.blueprint(), structure.styleOrNull());
            if (look != null && inside(pos, structure.origin(), look, structure.rotation(), 0)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The level a build is upgrading, as it stands: its look (in the building's style), corner and
     * facing. Only ever read during an upgrade.
     */
    private record OldLevel(Blueprint look, BlockPos origin, Rotation rotation) {

        @Nullable
        static OldLevel of(@Nullable MinecraftServer server, ColonyConstruction.Plan.Build plan) {
            ColonyConstruction.Structure target = plan.upgradeTarget();
            if (server == null || target == null) {
                return null;
            }
            Blueprint look = ColonyStyles.look(server, target.blueprint(), target.styleOrNull());
            return look == null || !look.hasGrid() ? null : new OldLevel(look, target.origin(), target.rotation());
        }

        /** Whether the column {@code (x, z)} lies inside the old level's footprint. */
        boolean coversColumn(int x, int z) {
            return insideColumn(x, z, this.origin, this.look.width(this.rotation), this.look.depth(this.rotation));
        }

        /**
         * Whether {@code existing} at {@code pos} is the block the old level placed there, and the colony
         * may take it down (not protected, no block entity).
         */
        boolean placed(ServerLevel level, BlockPos pos, BlockState existing) {
            int rx = pos.getX() - this.origin.getX();
            int ry = pos.getY() - this.origin.getY();
            int rz = pos.getZ() - this.origin.getZ();
            if (rx < 0 || rz < 0 || ry < 0 || rx >= this.look.width(this.rotation)
                    || rz >= this.look.depth(this.rotation) || ry >= this.look.height()) {
                return false;
            }
            if (staysInUpgrades(existing) || level.getBlockEntity(pos) != null) {
                return false;
            }
            BlockPos cell = Blueprint.unrotate(new BlockPos(rx, ry, rz), this.look.width(), this.look.depth(),
                    this.rotation);
            BlockState was = this.look.stateAt(cell.getX(), cell.getY(), cell.getZ(), this.rotation);
            return was != null && existing.is(was.getBlock());
        }
    }

    /** Most designs that may stand waiting for materials next to the builds under way. */
    private static final int MAX_WAITING_SITES = 2;

    /** How many of each material storage must hold before a colony's own design is begun. */
    private static final int DESIGN_START_ITEMS = 64;

    /**
     * Lays the next blocks of a build, at most {@code budget}.
     *
     * @param unpaid set to true when a colony's own design stopped because storage lacks the next block
     */
    private static int place(ServerLevel level, Colony colony, Blueprint blueprint,
            ColonyConstruction.Plan.Build plan, List<BlockPos> order, int budget, boolean[] unpaid) {
        BlockPos origin = plan.origin();
        if (origin == null || budget <= 0) {
            return 0;
        }
        boolean clearing = NeroColoniesConfig.LAND_CLEARING_ENABLED.get();
        // An upgrade may swap what stands inside the old building's footprint; past it, in the plot,
        // only what the colony may clear makes way.
        OldLevel old = plan.isUpgrade() ? OldLevel.of(level.getServer(), plan) : null;
        boolean upgrade = plan.isUpgrade();
        boolean own = DesignBlueprints.isOwn(blueprint.id());
        int placed = 0;
        int examined = 0;
        while (placed < budget && plan.cursor() < order.size() && examined < MAX_CELLS_PER_CYCLE) {
            examined++;
            BlockPos cell = order.get(plan.cursor());
            BlockPos pos = origin.offset(blueprint.rotate(cell, plan.rotation()));
            if (!level.isLoaded(pos)) {
                break; // the chunk is away; hold the cursor
            }
            BlockState target = blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ(), plan.rotation());
            BlockState existing = level.getBlockState(pos);
            boolean needed = target != null && colony.contains(pos) && !existing.equals(target)
                    && !(own && PlanBlocks.stands(existing, target));
            if (needed && occupied(level, pos)) {
                moveNeransOut(level, colony, origin, blueprint, plan.rotation(), pos);
                if (occupied(level, pos)) {
                    break; // never place a block into anybody
                }
                // Laid at once: a Neran whose way leads across the site would be back before the next cycle.
            }
            plan.advanceCursor(1);
            if (!needed || target == null) {
                continue;
            }
            if (existing.is(target.getBlock()) && (!own || DesignCosts.sameCost(existing, target))) {
                level.setBlock(pos, target, Block.UPDATE_ALL); // same block, new orientation
                continue;
            }
            if (!givesWay(existing)) {
                boolean mayClear = clearing && clearable(level, pos, existing);
                // Living wood the old level was built of goes with it; a living tree never does.
                boolean mayReplace = upgrade && (old == null || old.coversColumn(pos.getX(), pos.getZ()))
                        && (!offLimits(existing) || (old != null && old.placed(level, pos, existing)))
                        && !existing.hasBlockEntity() && level.getBlockEntity(pos) == null;
                if (!mayClear && !mayReplace) {
                    continue; // somebody built here; the player wins
                }
            }
            if (own) {
                DesignCosts.Share share = DesignCosts.share(level, pos, target,
                        blueprint.stateAt(cell.getX(), cell.getY(), cell.getZ()));
                DesignCosts.Cost cost = DesignCosts.of(target);
                if (share == DesignCosts.Share.SKIP || cost == null
                        || share == DesignCosts.Share.PAY && !target.canSurvive(level, pos)) {
                    continue;
                }
                if (share == DesignCosts.Share.PAY && !ColonyStorage.consume(level.getServer(), colony.colonyId(),
                        List.of(cost.target()))) {
                    plan.advanceCursor(-1); // this block waits until somebody brings it
                    unpaid[0] = true;
                    break;
                }
            }
            layBlock(level, colony, pos, existing, target);
            placed++;
        }
        return placed;
    }

    /**
     * Lays one blueprint block once the caller has decided the cell gets it: a block that does not give way
     * goes to colony storage first, then the block is set. The one placement path the build loop and the
     * Nerans' repairs share ({@link ColonyRepairs}).
     */
    static void layBlock(ServerLevel level, Colony colony, BlockPos pos, BlockState existing, BlockState target) {
        if (!existing.canBeReplaced()) {
            breakToStorage(level, colony, pos, existing);
        }
        level.setBlock(pos, target, Block.UPDATE_ALL);
    }

    /** Breaks a block and puts its drops in colony storage; what does not fit is dropped, never voided. */
    public static void breakToStorage(ServerLevel level, Colony colony, BlockPos pos, BlockState state) {
        //? if >=26.4 {
        List<ItemStack> drops = Block.getDrops(state, level, pos, null, null, ItemStack.EMPTY);
        //?} else {
        /*List<ItemStack> drops = Block.getDrops(state, level, pos, null);
        *///?}
        level.removeBlock(pos, false);
        MinecraftServer server = level.getServer();
        int slots = ColonyStorage.usableSlots(level, colony);
        for (ItemStack drop : drops) {
            int left = ColonyStorage.insert(server, colony.colonyId(), drop.copy(), slots);
            if (left > 0) {
                ItemStack rest = drop.copy();
                rest.setCount(left);
                Block.popResource(level, pos, rest);
            }
        }
    }

    /** Whether any living entity's box overlaps the cell. */
    public static boolean occupied(ServerLevel level, BlockPos pos) {
        return !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty();
    }

    private static void moveNeransOut(ServerLevel level, Colony colony, BlockPos origin, Blueprint blueprint,
            Rotation rotation, BlockPos pos) {
        BlockPos spot = accessSpot(level, colony, origin, blueprint, rotation);
        if (spot == null) {
            return;
        }
        for (ColonistEntity colonist : level.getEntitiesOfClass(ColonistEntity.class, new AABB(pos))) {
            colonist.getNavigation().stop();
            colonist.teleportTo(spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D);
        }
        MakeRoom.at(level, pos, spot); // an animal walks out of the building site
    }

    /**
     * A standable cell just outside a turned footprint, preferring the front face, then nearest the
     * beacon: where the builder stands and where anyone in the way is moved to.
     */
    @Nullable
    public static BlockPos accessSpot(ServerLevel level, Colony colony, @Nullable BlockPos origin,
            Blueprint blueprint, Rotation rotation) {
        if (origin == null) {
            return null;
        }
        BlockPos beacon = colony.beaconPos();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        int width = blueprint.width(rotation);
        int depth = blueprint.depth(rotation);
        int minX = origin.getX() - 1;
        int maxX = origin.getX() + width;
        int minZ = origin.getZ() - 1;
        int maxZ = origin.getZ() + depth;
        BlockPos front = frontCentre(origin, width, depth, rotation);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (x != minX && x != maxX && z != minZ && z != maxZ) {
                    continue;
                }
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos candidate = new BlockPos(x, origin.getY() + dy, z);
                    if (!colony.contains(candidate) || !level.isLoaded(candidate)
                            || !Population.standable(level, candidate)) {
                        continue;
                    }
                    double score = candidate.distSqr(front) * 4.0D + candidate.distSqr(beacon) * 0.01D;
                    if (score < bestScore) {
                        bestScore = score;
                        best = candidate;
                    }
                    break;
                }
            }
        }
        return best;
    }

    /** The cell just outside the middle of a turned footprint's front face. */
    public static BlockPos frontCentre(BlockPos origin, int width, int depth, Rotation rotation) {
        Direction front = rotation.rotate(Direction.SOUTH);
        int cx = origin.getX() + width / 2;
        int cz = origin.getZ() + depth / 2;
        return switch (front) {
            case NORTH -> new BlockPos(cx, origin.getY(), origin.getZ() - 1);
            case EAST -> new BlockPos(origin.getX() + width, origin.getY(), cz);
            case WEST -> new BlockPos(origin.getX() - 1, origin.getY(), cz);
            default -> new BlockPos(cx, origin.getY(), origin.getZ() + depth);
        };
    }

    // --- entrance check ---------------------------------------------------------

    /**
     * Makes sure a finished building with an interior can be walked into from its access spot. If a
     * bounded flood fill cannot reach any interior cell, a 1×2 doorway is opened in the face nearest
     * the access spot (its blocks go to colony storage).
     */
    private static void ensureEntrance(ServerLevel level, Colony colony, Blueprint blueprint, BlockPos origin,
            Rotation rotation) {
        BlockPos spot = accessSpot(level, colony, origin, blueprint, rotation);
        if (spot == null) {
            return;
        }
        int width = blueprint.width(rotation);
        int depth = blueprint.depth(rotation);
        if (!hasInterior(level, origin, width, depth, blueprint.height()) || reachesInterior(level, spot,
                origin, width, depth, blueprint.height())) {
            return;
        }
        // Open the wall cell between the access spot and the footprint.
        int x = Math.clamp(spot.getX(), origin.getX(), origin.getX() + width - 1);
        int z = Math.clamp(spot.getZ(), origin.getZ(), origin.getZ() + depth - 1);
        for (int dy = 0; dy <= 1; dy++) {
            BlockPos pos = new BlockPos(x, spot.getY() + dy, z);
            BlockState state = level.getBlockState(pos);
            if (!state.isAir() && !offLimits(state) && !state.hasBlockEntity()) {
                breakToStorage(level, colony, pos, state);
            }
        }
    }

    private static boolean passable(ServerLevel level, BlockPos pos) {
        BlockState feet = level.getBlockState(pos);
        BlockState head = level.getBlockState(pos.above());
        return (feet.isAir() || !feet.isSolid() || feet.is(net.minecraft.tags.BlockTags.DOORS))
                && (head.isAir() || !head.isSolid() || head.is(net.minecraft.tags.BlockTags.DOORS));
    }

    private static boolean hasInterior(ServerLevel level, BlockPos origin, int width, int depth, int height) {
        for (int y = 1; y < Math.min(height, 4); y++) {
            for (int x = 1; x < width - 1; x++) {
                for (int z = 1; z < depth - 1; z++) {
                    if (passable(level, origin.offset(x, y, z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean reachesInterior(ServerLevel level, BlockPos start, BlockPos origin, int width,
            int depth, int height) {
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        open.add(start);
        seen.add(start);
        while (!open.isEmpty() && seen.size() < ENTRANCE_FILL_LIMIT) {
            BlockPos pos = open.poll();
            if (pos.getX() > origin.getX() && pos.getX() < origin.getX() + width - 1
                    && pos.getZ() > origin.getZ() && pos.getZ() < origin.getZ() + depth - 1) {
                return true;
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = pos.relative(direction).above(dy);
                    if (next.getX() < origin.getX() - 2 || next.getX() > origin.getX() + width + 1
                            || next.getZ() < origin.getZ() - 2 || next.getZ() > origin.getZ() + depth + 1
                            || next.getY() < origin.getY() - 1 || next.getY() > origin.getY() + height) {
                        continue;
                    }
                    if (!seen.contains(next) && passable(level, next)) {
                        seen.add(next);
                        open.add(next);
                    }
                }
            }
        }
        return false;
    }

    // --- materials and builders -------------------------------------------------

    /** Professional Builders standing near the access spot (capped). */
    private static int buildersOnSite(ServerLevel level, Colony colony, @Nullable BlockPos spot) {
        if (spot == null) {
            return 0;
        }
        int count = 0;
        for (ColonistEntity colonist : Population.colonistsOf(level, colony)) {
            if ((BUILDER_PROFESSION.equals(colonist.professionId()) || BUILDER_JOB.equals(colonist.jobId()))
                    && colonist.blockPosition().distSqr(spot) <= BUILDER_RANGE_SQR) {
                count++;
            }
        }
        return Math.min(count, MAX_COUNTED_BUILDERS);
    }

    /**
     * Points Builders, and every adult with no trade of its own (the founders, before the colony has
     * workplaces), at the build sites' access spots: they go and lay the buildings by hand. With more than one
     * site they are spread over the sites in turn, Builders first (since 1.0.3, see {@link ConcurrentBuilds}).
     */
    private static void assignBuilders(ServerLevel level, Colony colony, List<BlockPos> spots) {
        List<BlockPos> live = new java.util.ArrayList<>();
        for (BlockPos spot : spots) {
            if (spot != null) {
                live.add(spot);
            }
        }
        if (live.isEmpty()) {
            return;
        }
        List<ColonistEntity> builders = new java.util.ArrayList<>();
        List<ColonistEntity> idle = new java.util.ArrayList<>();
        for (ColonistEntity colonist : Population.colonistsOf(level, colony)) {
            if (colonist.isChildNeran()) {
                continue;
            }
            if (BUILDER_PROFESSION.equals(colonist.professionId())) {
                builders.add(colonist);
            } else if (colonist.professionId() == null
                    && (colonist.jobStationPos() == null || BUILDER_JOB.equals(colonist.jobId()))) {
                idle.add(colonist);
            }
        }
        builders.sort(java.util.Comparator.comparingInt(ColonistEntity::getId));
        idle.sort(java.util.Comparator.comparingInt(ColonistEntity::getId));
        builders.addAll(idle);
        for (int k = 0; k < builders.size(); k++) {
            ColonistEntity colonist = builders.get(k);
            colonist.setJobStationPos(live.get(ConcurrentBuilds.siteFor(k, live.size())));
            colonist.setJobId(BUILDER_JOB);
        }
    }

    private static void releaseBuilders(ServerLevel level, Colony colony, State state) {
        if (!state.hadSite) {
            return;
        }
        state.hadSite = false;
        for (ColonistEntity colonist : Population.colonistsOf(level, colony)) {
            if (BUILDER_JOB.equals(colonist.jobId())) {
                colonist.setJobStationPos(null);
                colonist.setJobId(null);
            }
        }
    }
}
