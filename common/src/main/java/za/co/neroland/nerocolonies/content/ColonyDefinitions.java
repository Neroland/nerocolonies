package za.co.neroland.nerocolonies.content;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.ColonyType;
import za.co.neroland.nerocolonies.content.effect.ResearchEffect;
import za.co.neroland.nerocolonies.content.effect.ResearchEffectTypes;

/**
 * The active set of colony content — jobs, research nodes, housing tiers and export entries — loaded
 * from datapacks. One JSON per definition under
 * {@code data/<namespace>/nerocolonies/{jobs,research,housing,exports}/<path>.json}; in every case
 * the id is the file's namespace + path without the extension, so a pack overrides a definition
 * simply by shipping the same id.
 *
 * <p>Lifecycle follows the NeroQuests {@code QuestDefinitions} pattern (itself derived from Core's
 * {@code GateDefinitions}): definitions are read from the running server's {@link ResourceManager}
 * lazily on first use and cached, so a colony that never opens its research screen costs no I/O. The
 * cache is keyed on the <em>{@link ResourceManager} instance</em> as well as the server, and
 * {@code MinecraftServer.reloadResources} replaces that instance wholesale — so {@code /reload} is
 * detected by an identity comparison in pure common code, with no per-loader reload-listener API to
 * register three different ways and no divergence between loaders.
 *
 * <p>{@link #generation()} counts loads, so anything that caches something derived from the
 * definitions (the client sync snapshot, once it exists) can tell when to rebuild it.
 *
 * <p><b>Nothing here ever crashes on bad content.</b> Every malformed file, unknown effect type,
 * dangling reference, cycle and duplicate is logged at warn level against its resource id and the
 * offending entry is dropped or pruned. The same complaints are collected as
 * {@link ValidationIssue}s ({@link #issuesForServer}) so an operator command can show what a pack
 * got wrong without making them read the server log.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> everything logged from this class is a resource id or a codec
 * message. No player data reaches this path at all — content definitions are not player-scoped.
 */
public final class ColonyDefinitions {

    private static final String JOB_DIRECTORY = "nerocolonies/jobs";
    private static final String RESEARCH_DIRECTORY = "nerocolonies/research";
    private static final String HOUSING_DIRECTORY = "nerocolonies/housing";
    private static final String EXPORT_DIRECTORY = "nerocolonies/exports";
    private static final String BLUEPRINT_DIRECTORY = "nerocolonies/blueprints";
    private static final String PROFESSION_DIRECTORY = "nerocolonies/professions";
    private static final String STYLE_DIRECTORY = "nerocolonies/styles";
    private static final String WONDER_DIRECTORY = "nerocolonies/wonders";
    private static final String TENDING_DIRECTORY = "nerocolonies/tending";
    private static final String MAKING_DIRECTORY = "nerocolonies/making";
    private static final String DUTIES_DIRECTORY = "nerocolonies/duties";
    private static final String ATTRACTIONS_DIRECTORY = "nerocolonies/attractions";
    private static final String TOUR_DIRECTORY = "nerocolonies/tour";
    private static final String MINE_ORES_DIRECTORY = "nerocolonies/mine_ores";
    private static final String PRESET_DIRECTORY = "nerocolonies/machine_presets";
    private static final String CROPS_DIRECTORY = "nerocolonies/crops";
    private static final String EXPORT_SALES_DIRECTORY = "nerocolonies/export_sales";
    private static final String MORALE_DIRECTORY = "nerocolonies/morale";
    private static final String EXTENSION = ".json";

    /** Stands in for "the whole load", which belongs to no single resource. */
    private static final Identifier LOAD_ISSUE_ID =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "load");

    /** The server whose datapacks produced the current maps, or null before the first load. */
    private static MinecraftServer loadedFor;

    /**
     * The resource-manager instance the current maps were read from. {@code /reload} replaces the
     * server's whole reloadable-resources object (and with it this one), so an identity change here
     * means "the datapacks were reloaded" — the loader-free reload signal.
     */
    private static ResourceManager loadedFrom;

    /** Incremented on every (re)load, so derived caches can tell when they are stale. */
    private static int generation;

    private static Map<Identifier, JobDefinition> jobs = Map.of();
    private static Map<Identifier, ResearchNode> research = Map.of();
    private static Map<Identifier, HousingTier> housing = Map.of();
    private static Map<Identifier, ExportEntry> exports = Map.of();
    /** What the datapacks hold. */
    private static Map<Identifier, Blueprint> packBlueprints = Map.of();

    /** The datapacks' blueprints and the designs of this server's colonies (since 2.0.0) in one map. */
    private static Map<Identifier, Blueprint> blueprints = Map.of();

    /** The colonies' own designs changed, or were never read: worked out again on the next question. */
    private static boolean designsStale = true;
    private static Map<Identifier, ProfessionDefinition> professions = Map.of();
    private static Map<Identifier, ColonyStyle> styles = Map.of();
    private static Map<Identifier, WonderDefinition> wonders = Map.of();

    /** The loaded tending files (since 1.0.0), keyed by id. */
    private static Map<Identifier, TendingDefinition> tending = Map.of();

    /** What each trade can make for an order (since 2.0.0), keyed by file id. */
    private static Map<Identifier, MakingDefinition> making = Map.of();
    private static Map<Identifier, DutyDefinition> duties = Map.of();
    private static TourDefinition.Lines tourLines = TourDefinition.Lines.NONE;
    private static Map<Identifier, MineOre> mineOres = Map.of();
    private static Map<Identifier, List<DutyDefinition>> dutiesByBuilding = Map.of();
    /** Building id to what visitors do there (since 2.0.0). */
    private static Map<Identifier, AttractionDefinition> attractionByBuilding = Map.of();

    /** Each tended building's tending file (since 1.0.0), rebuilt with the definitions. */
    private static Map<Identifier, TendingDefinition> tendingByBuilding = Map.of();

    /** The settings a machine starts with when a player tags it (since 2.0.0), keyed by block id. */
    private static Map<Identifier, MachinePreset.Machine> machinePresets = Map.of();

    /** Each wonder phase blueprint's wonder (since 1.0.0), rebuilt with the definitions. */
    private static Map<Identifier, WonderDefinition> wonderByPhase = Map.of();

    /** The loaded colony crops files (since 1.0.0), keyed by id. */
    private static Map<Identifier, CropDefinition> crops = Map.of();

    /** Each crops building's crops file (since 1.0.0), rebuilt with the definitions. */
    private static Map<Identifier, CropDefinition> cropsByBuilding = Map.of();

    /** The loaded export sales files (since 1.0.0), keyed by id. */
    private static Map<Identifier, ExportSaleDefinition> exportSales = Map.of();

    /** Each selling building's entry (since 1.0.0), rebuilt with the definitions. */
    private static Map<Identifier, ExportSaleDefinition.Post> exportSaleByBuilding = Map.of();

    /** The loaded building morale files (since 1.0.0), keyed by id. */
    private static Map<Identifier, MoraleBonusDefinition> moraleBonuses = Map.of();

    /** Each morale building's entry (since 1.0.0), rebuilt with the definitions. */
    private static Map<Identifier, MoraleBonusDefinition.Entry> moraleBonusByBuilding = Map.of();

    /** Housing lookup by block id — the housing sweep's hot path, rebuilt with the definitions. */
    private static Map<Identifier, HousingTier> housingByBlock = Map.of();

    /**
     * Blueprints in the order the construction planner considers them: lowest {@code priority} first,
     * ties broken by id so the order is stable across loads and across servers. Built once per load
     * because the planner walks it on every colony tick that has a free build slot.
     */
    private static List<Blueprint> blueprintsByPriority = List.of();

    /**
     * The loaded blueprints that are mod buildings (since 1.0.0): namespace not {@code nerocolonies} or
     * {@code minecraft} and the id of a loaded mod. Derived at load from the id alone; see
     * {@link ModBuildingRules}.
     */
    private static Set<Identifier> modBuildings = Set.of();

    /** Whether the last load threw and left no content active (orphan cleanup must then stand still). */
    private static boolean loadFailed;

    /** What the last load complained about, in the order it complained. Replaced wholesale. */
    private static List<ValidationIssue> issues = List.of();

    private ColonyDefinitions() {
    }

    // --- lifecycle ----------------------------------------------------------

    public static synchronized Map<Identifier, JobDefinition> jobsForServer(MinecraftServer server) {
        ensureLoaded(server);
        return jobs;
    }

    public static synchronized Map<Identifier, ResearchNode> researchForServer(MinecraftServer server) {
        ensureLoaded(server);
        return research;
    }

    public static synchronized Map<Identifier, HousingTier> housingForServer(MinecraftServer server) {
        ensureLoaded(server);
        return housing;
    }

    public static synchronized Map<Identifier, ExportEntry> exportsForServer(MinecraftServer server) {
        ensureLoaded(server);
        return exports;
    }

    public static synchronized Map<Identifier, Blueprint> blueprintsForServer(MinecraftServer server) {
        ensureLoaded(server);
        return blueprints;
    }

    public static synchronized Map<Identifier, ProfessionDefinition> professionsForServer(
            MinecraftServer server) {
        ensureLoaded(server);
        return professions;
    }

    /** The building styles this server's datapacks define, in id order. The standard look is not one. */
    public static synchronized Map<Identifier, ColonyStyle> stylesForServer(MinecraftServer server) {
        ensureLoaded(server);
        return styles;
    }

    /**
     * The blueprints in build-priority order — what the construction planner walks. Sorted once per
     * load; the planner filters this list rather than sorting one of its own.
     */
    public static synchronized List<Blueprint> blueprintsByPriority(MinecraftServer server) {
        ensureLoaded(server);
        return blueprintsByPriority;
    }

    /**
     * Housing tiers keyed by the block id they match — what the housing sweep walks per block. Built
     * once per load so a scan is a map lookup and never a pass over the tier list.
     */
    public static synchronized Map<Identifier, HousingTier> housingByBlock(MinecraftServer server) {
        ensureLoaded(server);
        return housingByBlock;
    }

    /** The validation problems this server's content produced (loads + caches on first use). */
    public static synchronized List<ValidationIssue> issuesForServer(MinecraftServer server) {
        ensureLoaded(server);
        return issues;
    }

    /** Re-reads every definition from {@code server}'s current datapacks. Safe at any time. */
    public static synchronized void reload(MinecraftServer server) {
        loadFrom(server);
    }

    /**
     * Re-reads the definitions if — and only if — {@code server}'s datapacks have been reloaded (or
     * this is a different server) since the last load. Cheap enough to call from a colony tick: the
     * common case is one reference comparison.
     *
     * @return {@code true} if the definitions were re-read
     */
    public static synchronized boolean refreshIfReloaded(MinecraftServer server) {
        if (server == loadedFor && server.getResourceManager() == loadedFrom) {
            return false;
        }
        loadFrom(server);
        addDesigns(server);
        return true;
    }

    /** How many times the definitions have been loaded; changes whenever the content may have. */
    public static synchronized int generation() {
        return generation;
    }

    /** Drops the cache so the next access re-reads. Called when a server shuts down. */
    public static synchronized void forgetServer() {
        loadedFor = null;
        loadedFrom = null;
        blueprints = packBlueprints;
        designsStale = true;
    }

    /** A colony changed its own designs (since 2.0.0): reads them again and lets every cache know. */
    public static synchronized void designsChanged(MinecraftServer server) {
        designsStale = true;
        ensureLoaded(server);
    }

    /** The datapacks' blueprints alone, without what the colonies designed themselves. */
    public static synchronized Map<Identifier, Blueprint> packBlueprints(MinecraftServer server) {
        ensureLoaded(server);
        return packBlueprints;
    }

    private static void addDesigns(MinecraftServer server) {
        if (!designsStale || server.overworld() == null) {
            return;
        }
        designsStale = false;
        generation++;
        Map<Identifier, Blueprint> own = za.co.neroland.nerocolonies.colony.designs.DesignBlueprints
                .all(server, packBlueprints, professions);
        if (own.isEmpty()) {
            blueprints = packBlueprints;
            return;
        }
        Map<Identifier, Blueprint> merged = new LinkedHashMap<>(packBlueprints);
        merged.putAll(own);
        blueprints = java.util.Collections.unmodifiableMap(merged);
    }

    private static void ensureLoaded(MinecraftServer server) {
        if (server != loadedFor || server.getResourceManager() != loadedFrom) {
            loadFrom(server);
        }
        addDesigns(server);
    }

    private static void loadFrom(MinecraftServer server) {
        load(server);
        loadedFor = server;
        loadedFrom = server.getResourceManager();
        generation++;
    }

    // --- accessors ----------------------------------------------------------

    public static Optional<JobDefinition> job(Identifier id) {
        return Optional.ofNullable(jobs.get(id));
    }

    public static Optional<ResearchNode> researchNode(Identifier id) {
        return Optional.ofNullable(research.get(id));
    }

    public static Optional<ExportEntry> exportEntry(Identifier id) {
        return Optional.ofNullable(exports.get(id));
    }

    public static Optional<Blueprint> blueprint(Identifier id) {
        return Optional.ofNullable(blueprints.get(id));
    }

    public static Optional<ProfessionDefinition> profession(Identifier id) {
        return id == null ? Optional.empty() : Optional.ofNullable(professions.get(id));
    }

    public static Map<Identifier, ProfessionDefinition> professions() {
        return professions;
    }

    /** The currently loaded jobs, keyed by id (empty until a server loads its datapacks). */
    public static Map<Identifier, JobDefinition> jobs() {
        return jobs;
    }

    public static Map<Identifier, ResearchNode> research() {
        return research;
    }

    public static Map<Identifier, HousingTier> housing() {
        return housing;
    }

    public static Map<Identifier, ExportEntry> exports() {
        return exports;
    }

    public static Map<Identifier, Blueprint> blueprints() {
        return blueprints;
    }

    public static Map<Identifier, ColonyStyle> styles() {
        return styles;
    }

    /** The loaded wonders, keyed by id (since 1.0.0). */
    public static Map<Identifier, WonderDefinition> wonders() {
        return wonders;
    }

    /** The loaded wonders for this server, loading first if needed. */
    public static synchronized Map<Identifier, WonderDefinition> wondersForServer(MinecraftServer server) {
        ensureLoaded(server);
        return wonders;
    }

    public static Optional<WonderDefinition> wonder(@org.jetbrains.annotations.Nullable Identifier id) {
        return id == null ? Optional.empty() : Optional.ofNullable(wonders.get(id));
    }

    /** The wonder whose phase this blueprint is, if any (since 1.0.0). */
    public static Optional<WonderDefinition> wonderOfPhase(@org.jetbrains.annotations.Nullable Identifier blueprint) {
        return blueprint == null ? Optional.empty() : Optional.ofNullable(wonderByPhase.get(blueprint));
    }

    /** Whether the loaded blueprint with this id is a phase of a loaded wonder (since 1.0.0). */
    public static boolean isWonderPhase(@org.jetbrains.annotations.Nullable Identifier blueprint) {
        return blueprint != null && wonderByPhase.containsKey(blueprint);
    }

    /** The loaded tending files, keyed by id (since 1.0.0). */
    public static Map<Identifier, TendingDefinition> tending() {
        return tending;
    }

    /** The ores a Deep Mine can look for, keyed by id, in the order they are offered (since 2.0.0). */
    public static Map<Identifier, MineOre> mineOres() {
        return mineOres;
    }

    /** What visitors do in a building (since 2.0.0), or null when it is not worth a visit. */
    @Nullable
    public static AttractionDefinition attraction(Identifier building) {
        return attractionByBuilding.get(building);
    }

    /** Every building visitors go to (since 2.0.0). */
    public static Map<Identifier, AttractionDefinition> attractions() {
        return attractionByBuilding;
    }

    /** What a guide says about buildings, trades and roles, from every tour file (since 2.0.0). */
    public static TourDefinition.Lines tourLines() {
        return tourLines;
    }

    /** The loaded duties files, keyed by id (since 2.0.0). */
    public static Map<Identifier, DutyDefinition> duties() {
        return duties;
    }

    /** The jobs one building gives. */
    public static List<DutyDefinition> dutiesOf(Identifier building) {
        return dutiesByBuilding.getOrDefault(building, List.of());
    }

    /** The loaded making files, keyed by id (since 2.0.0). */
    public static Map<Identifier, MakingDefinition> making() {
        return making;
    }

    /** The preset for a machine a player tags, or null when no file names the block (since 2.0.0). */
    public static MachinePreset.@org.jetbrains.annotations.Nullable Machine machinePreset(MinecraftServer server,
            Identifier block) {
        synchronized (ColonyDefinitions.class) {
            ensureLoaded(server);
            return machinePresets.get(block);
        }
    }

    /** The tending file for a building, if its machines are tended (since 1.0.0). */
    public static Optional<TendingDefinition> tendingFor(@org.jetbrains.annotations.Nullable Identifier blueprint) {
        return blueprint == null ? Optional.empty() : Optional.ofNullable(tendingByBuilding.get(blueprint));
    }

    /** Whether any building's machines are tended in this load (since 1.0.0). */
    public static boolean anyTending() {
        return !tendingByBuilding.isEmpty();
    }

    /** The loaded colony crops files, keyed by id (since 1.0.0). */
    public static Map<Identifier, CropDefinition> crops() {
        return crops;
    }

    /** The crops file a building brings, if any (since 1.0.0). */
    public static Optional<CropDefinition> cropsFor(@org.jetbrains.annotations.Nullable Identifier blueprint) {
        return blueprint == null ? Optional.empty() : Optional.ofNullable(cropsByBuilding.get(blueprint));
    }

    /** Whether any building brings colony crops in this load (since 1.0.0). */
    public static boolean anyCrops() {
        return !cropsByBuilding.isEmpty();
    }

    /** The loaded export sales files, keyed by id (since 1.0.0). */
    public static Map<Identifier, ExportSaleDefinition> exportSales() {
        return exportSales;
    }

    /** A selling building's export sales entry, if any (since 1.0.0). */
    public static Optional<ExportSaleDefinition.Post> exportSaleFor(
            @org.jetbrains.annotations.Nullable Identifier blueprint) {
        return blueprint == null ? Optional.empty() : Optional.ofNullable(exportSaleByBuilding.get(blueprint));
    }

    /** Whether any building sells exports on its own in this load (since 1.0.0). */
    public static boolean anyExportSales() {
        return !exportSaleByBuilding.isEmpty();
    }

    /** The loaded building morale files, keyed by id (since 1.0.0). */
    public static Map<Identifier, MoraleBonusDefinition> moraleBonuses() {
        return moraleBonuses;
    }

    /** A morale building's entry, if any (since 1.0.0). */
    public static Optional<MoraleBonusDefinition.Entry> moraleBonusFor(
            @org.jetbrains.annotations.Nullable Identifier blueprint) {
        return blueprint == null ? Optional.empty() : Optional.ofNullable(moraleBonusByBuilding.get(blueprint));
    }

    /** Whether any building raises morale in this load (since 1.0.0). */
    public static boolean anyMoraleBonuses() {
        return !moraleBonusByBuilding.isEmpty();
    }

    /** Whether the loaded blueprint with this id is a mod building (since 1.0.0). */
    public static boolean isModBuilding(@org.jetbrains.annotations.Nullable Identifier id) {
        return id != null && modBuildings.contains(id);
    }

    /** The ids of the loaded mod buildings. */
    public static Set<Identifier> modBuildings() {
        return modBuildings;
    }

    /**
     * Whether the last load produced usable content: it did not fail and at least one blueprint survived.
     * Forgetting buildings whose blueprint is gone is only safe when this holds; a load that failed, or one
     * that found no blueprints at all, says nothing about which mods are installed.
     */
    public static boolean contentHealthy() {
        return !loadFailed && !packBlueprints.isEmpty();
    }

    /** The platform's answer to "is this mod loaded?", asked only while content loads. */
    private static boolean modLoaded(String namespace) {
        try {
            return za.co.neroland.nerocolonies.platform.Services.PLATFORM.isModLoaded(namespace);
        } catch (RuntimeException | LinkageError e) {
            return false; // treated as a plain datapack namespace: today's behaviour
        }
    }

    // --- loading ------------------------------------------------------------

    private static void load(MinecraftServer server) {
        // Effect types must exist before any research node is decoded, or every effect would fall
        // through to Unknown. init() is idempotent, so calling it here as well as from common init
        // costs nothing and removes an ordering trap.
        ResearchEffectTypes.init();
        BlockStateText.clearCache();

        Map<Identifier, JobDefinition> loadedJobs = Map.of();
        Map<Identifier, ResearchNode> loadedResearch = Map.of();
        Map<Identifier, HousingTier> loadedHousing = Map.of();
        Map<Identifier, ExportEntry> loadedExports = Map.of();
        Map<Identifier, Blueprint> loadedBlueprints = Map.of();
        Map<Identifier, ProfessionDefinition> loadedProfessions = Map.of();
        Map<Identifier, ColonyStyle> loadedStyles = Map.of();
        Map<Identifier, WonderDefinition> loadedWonders = Map.of();
        Map<Identifier, TendingDefinition> loadedTending = Map.of();
        Map<Identifier, MakingDefinition> loadedMaking = Map.of();
        Map<Identifier, DutyDefinition> loadedDuties = Map.of();
        Map<Identifier, AttractionDefinition> loadedAttractions = Map.of();
        TourDefinition.Lines loadedTour = TourDefinition.Lines.NONE;
        Map<Identifier, MineOre> loadedOres = Map.of();
        Map<Identifier, MachinePreset.Machine> loadedPresets = Map.of();
        Map<Identifier, CropDefinition> loadedCrops = Map.of();
        Map<Identifier, ExportSaleDefinition> loadedExportSales = Map.of();
        Map<Identifier, MoraleBonusDefinition> loadedMoraleBonuses = Map.of();
        Set<Identifier> loadedModBuildings = new HashSet<>();
        boolean failed = false;
        List<ValidationIssue> collected = new ArrayList<>();
        try {
            ResourceManager resources = server.getResourceManager();
            loadedHousing = validateHousing(
                    read(resources, HOUSING_DIRECTORY, HousingTier.CODEC, HousingTier::withId,
                            "housing tier", collected),
                    collected);
            loadedJobs = validateJobs(
                    cleanColonyTypes(read(resources, JOB_DIRECTORY, JobDefinition.CODEC, JobDefinition::withId,
                            "job", collected), JobDefinition::colonyTypes, JobDefinition::withColonyTypes,
                            collected),
                    collected, Presence.LIVE);
            loadedExports = validateExports(
                    cleanColonyTypes(read(resources, EXPORT_DIRECTORY, ExportEntry.CODEC, ExportEntry::withId,
                            "export", collected), ExportEntry::colonyTypes, ExportEntry::withColonyTypes,
                            collected),
                    collected, Presence.LIVE);
            loadedResearch = validateResearch(
                    cleanColonyTypes(read(resources, RESEARCH_DIRECTORY, ResearchNode.CODEC,
                            ResearchNode::withId, "research node", collected), ResearchNode::colonyTypes,
                            ResearchNode::withColonyTypes, collected),
                    loadedJobs, loadedHousing, loadedExports, collected);
            // Blueprints last: their optional research prerequisite is checked against the research
            // that actually survived, so a blueprint gated behind a node that was dropped for a cycle
            // is reported rather than silently unbuildable.
            loadedBlueprints = validateBlueprints(resources,
                    cleanColonyTypes(read(resources, BLUEPRINT_DIRECTORY, Blueprint.CODEC, Blueprint::withId,
                            "blueprint", collected), Blueprint::colonyTypes, Blueprint::withColonyTypes,
                            collected),
                    loadedResearch, collected, ColonyDefinitions::modLoaded, loadedModBuildings);
            // Tending (1.0.0) after blueprints and before professions and styles: a tended building opens the
            // Engineer, so its looks (styles) and the profession check see the trade.
            loadedTending = validateTending(read(resources, TENDING_DIRECTORY, TendingDefinition.CODEC,
                    TendingDefinition::withId, "tending file", collected), loadedBlueprints, collected,
                    ColonyDefinitions::modLoaded);
            loadedBlueprints = withEngineer(loadedBlueprints, loadedTending);
            // Making (2.0.0) the same way: a building that makes things opens places for the trade that does it.
            loadedMaking = validateMaking(read(resources, MAKING_DIRECTORY, MakingDefinition.CODEC,
                    MakingDefinition::withId, "making file", collected), loadedBlueprints, collected,
                    ColonyDefinitions::modLoaded);
            loadedBlueprints = MakingRules.withMakers(loadedBlueprints, loadedMaking.values());
            // Duties (2.0.0) the same way: a building with a job opens places for the trade that does it.
            loadedDuties = validateDuties(read(resources, DUTIES_DIRECTORY, DutyDefinition.CODEC,
                    DutyDefinition::withId, "duties file", collected), loadedBlueprints, collected,
                    ColonyDefinitions::modLoaded);
            loadedBlueprints = DutyRules.withWorkers(loadedBlueprints, loadedDuties.values());
            loadedAttractions = validateAttractions(read(resources, ATTRACTIONS_DIRECTORY, AttractionDefinition.CODEC,
                    AttractionDefinition::withId, "attraction file", collected), loadedBlueprints, collected,
                    ColonyDefinitions::modLoaded);
            // The tour (2.0.0) only puts words to what stands: a line for a building nobody has is left alone.
            loadedTour = TourDefinition.Lines.of(validateTour(read(resources, TOUR_DIRECTORY, TourDefinition.CODEC,
                    TourDefinition::withId, "tour file", collected), collected));
            loadedOres = sortOres(read(resources, MINE_ORES_DIRECTORY, MineOre.CODEC, MineOre::withId,
                    "mine ore file", collected));
            loadedPresets = MachinePresetRules.index(read(resources, PRESET_DIRECTORY, MachinePreset.CODEC,
                    MachinePreset::withId, "machine preset file", collected).values(),
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK::containsKey,
                    (id, reason) -> warn(collected, id, reason, true));
            // Colony crops (1.0.0) after blueprints: every building a file names must be a loaded mod building.
            loadedCrops = validateCrops(read(resources, CROPS_DIRECTORY, CropDefinition.CODEC,
                    CropDefinition::withId, "crops file", collected), loadedBlueprints, loadedModBuildings, collected,
                    ColonyDefinitions::modLoaded, ColonyDefinitions::itemExists, ColonyDefinitions::plantable);
            // Export sales (1.0.0) after blueprints: every building a file names must be a loaded mod building.
            loadedExportSales = validateExportSales(read(resources, EXPORT_SALES_DIRECTORY,
                    ExportSaleDefinition.CODEC, ExportSaleDefinition::withId, "export sales file", collected),
                    loadedBlueprints, loadedModBuildings, collected, ColonyDefinitions::modLoaded);
            // Building morale (1.0.0) after blueprints: every building a file names must be a loaded mod building.
            loadedMoraleBonuses = validateMoraleBonuses(read(resources, MORALE_DIRECTORY,
                    MoraleBonusDefinition.CODEC, MoraleBonusDefinition::withId, "building morale file", collected),
                    loadedBlueprints, loadedModBuildings, collected, ColonyDefinitions::modLoaded);
            loadedProfessions = validateProfessions(
                    read(resources, PROFESSION_DIRECTORY, ProfessionDefinition.CODEC,
                            ProfessionDefinition::withId, "profession", collected),
                    loadedBlueprints, collected);
            // Styles after blueprints: each look is applied to the blueprint it names.
            loadedStyles = validateStyles(resources,
                    read(resources, STYLE_DIRECTORY, ColonyStyle.CODEC, ColonyStyle::withId, "style", collected),
                    loadedBlueprints, loadedModBuildings, collected);
            // Wonders after blueprints: every phase must be a blueprint that survived.
            loadedWonders = validateWonders(
                    cleanColonyTypes(read(resources, WONDER_DIRECTORY, WonderDefinition.CODEC,
                            WonderDefinition::withId, "wonder", collected), WonderDefinition::colonyTypes,
                            WonderDefinition::withColonyTypes, collected),
                    loadedBlueprints, collected, ColonyDefinitions::modLoaded);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony content load failed; no colony content is active.", e);
            loadedJobs = Map.of();
            loadedResearch = Map.of();
            loadedHousing = Map.of();
            loadedExports = Map.of();
            loadedBlueprints = Map.of();
            loadedProfessions = Map.of();
            loadedStyles = Map.of();
            loadedWonders = Map.of();
            loadedTending = Map.of();
            loadedMaking = Map.of();
            loadedDuties = Map.of();
            loadedAttractions = Map.of();
            loadedTour = TourDefinition.Lines.NONE;
            loadedOres = Map.of();
            loadedPresets = Map.of();
            loadedCrops = Map.of();
            loadedExportSales = Map.of();
            loadedMoraleBonuses = Map.of();
            loadedModBuildings.clear();
            failed = true;
            collected.clear();
            // The exception's own message can carry a filesystem path, so only its type is kept for
            // the operator-facing report; the full trace stays in the log line above.
            collected.add(ValidationIssue.dropped(LOAD_ISSUE_ID,
                    "load failed (" + e.getClass().getSimpleName() + "); no colony content is active"));
        }
        jobs = loadedJobs;
        research = loadedResearch;
        housing = loadedHousing;
        exports = loadedExports;
        packBlueprints = loadedBlueprints;
        blueprints = loadedBlueprints;
        designsStale = true;
        loadedModBuildings.retainAll(loadedBlueprints.keySet());
        modBuildings = Set.copyOf(loadedModBuildings);
        loadFailed = failed;
        professions = loadedProfessions;
        styles = loadedStyles;
        wonders = loadedWonders;
        wonderByPhase = indexWonderPhases(loadedWonders);
        tending = loadedTending;
        making = loadedMaking;
        duties = loadedDuties;
        attractionByBuilding = loadedAttractions;
        tourLines = loadedTour;
        mineOres = loadedOres;
        dutiesByBuilding = loadedDuties.values().stream()
                .flatMap(file -> file.buildings().stream().map(building -> Map.entry(building, file)))
                .collect(java.util.stream.Collectors.groupingBy(Map.Entry::getKey,
                        java.util.stream.Collectors.mapping(Map.Entry::getValue,
                                java.util.stream.Collectors.toUnmodifiableList())));
        tendingByBuilding = indexTending(loadedTending);
        machinePresets = loadedPresets;
        crops = loadedCrops;
        cropsByBuilding = indexCrops(loadedCrops);
        exportSales = loadedExportSales;
        exportSaleByBuilding = indexExportSales(loadedExportSales);
        moraleBonuses = loadedMoraleBonuses;
        moraleBonusByBuilding = indexMoraleBonuses(loadedMoraleBonuses);
        housingByBlock = indexHousingByBlock(loadedHousing);
        blueprintsByPriority = orderBlueprints(loadedBlueprints);
        issues = List.copyOf(collected);
        NeroColoniesCommon.LOGGER.info(
                "[NeroColonies] Loaded {} job(s), {} research node(s), {} housing tier(s), "
                        + "{} export entr(ies), {} blueprint(s) ({} from other mods), {} profession(s), "
                        + "{} style(s), {} wonder(s), {} tending file(s), {} making file(s), {} duties file(s), {} attraction(s), {} crops file(s), {} export sales file(s), "
                        + "{} building morale file(s), {} machine preset(s){}.",
                jobs.size(), research.size(), housing.size(), exports.size(), blueprints.size(),
                modBuildings.size(), professions.size(), styles.size(), wonders.size(), tending.size(), making.size(), duties.size(),
                attractionByBuilding.size(), crops.size(), exportSales.size(), moraleBonuses.size(), machinePresets.size(),
                issues.isEmpty() ? "" : " with " + issues.size() + " validation issue(s)");
    }

    /**
     * Reads one content directory. Generic over the four definition kinds because they differ only
     * in their codec and their "stamp the file-derived id on" function.
     */
    private static <T> Map<Identifier, T> read(ResourceManager resources, String directory,
            Codec<T> codec, BiFunction<T, Identifier, T> withId, String kind,
            List<ValidationIssue> collected) {
        Map<Identifier, T> loaded = new LinkedHashMap<>();
        for (Map.Entry<Identifier, Resource> file
                : resources.listResources(directory, path -> path.getPath().endsWith(EXTENSION))
                        .entrySet()) {
            Identifier definitionId = toDefinitionId(file.getKey(), directory);
            if (definitionId == null) {
                continue;
            }
            try (BufferedReader reader = file.getValue().openAsReader()) {
                JsonElement json = JsonParser.parseReader(reader);
                List<String> errors = new ArrayList<>(1);
                Optional<T> parsed = codec.parse(JsonOps.INSTANCE, json)
                        .resultOrPartial(error -> {
                            NeroColoniesCommon.LOGGER.warn("[NeroColonies] Bad {} {}: {}", kind,
                                    definitionId, error);
                            errors.add(error);
                        });
                parsed.ifPresent(value -> loaded.put(definitionId, withId.apply(value, definitionId)));
                recordParseErrors(collected, definitionId, kind, parsed.isPresent(), errors);
            } catch (Exception e) {
                NeroColoniesCommon.LOGGER.warn("[NeroColonies] Could not read {} {}", kind,
                        definitionId, e);
                collected.add(ValidationIssue.dropped(definitionId,
                        "could not be read (" + e.getClass().getSimpleName() + ")"));
            }
        }
        return loaded;
    }

    /**
     * Turns a codec's complaints into report rows. A codec may complain and still produce a value (a
     * partial decode), so the severity follows whether anything survived rather than whether
     * anything was said.
     */
    private static void recordParseErrors(List<ValidationIssue> collected, Identifier id, String kind,
            boolean survived, List<String> errors) {
        if (errors.isEmpty()) {
            if (!survived) {
                collected.add(ValidationIssue.dropped(id, "not a readable " + kind + " definition"));
            }
            return;
        }
        String prefix = survived ? "partly bad " + kind + ": " : "bad " + kind + ": ";
        for (String error : errors) {
            collected.add(survived
                    ? ValidationIssue.ignored(id, prefix + error)
                    : ValidationIssue.dropped(id, prefix + error));
        }
    }

    // --- validation ---------------------------------------------------------

    /**
     * Whether content a definition names exists in this launch. {@code LIVE} asks the game's registries;
     * a unit test passes its own answers so the validation rules can be checked without a game.
     */
    interface Presence {

        boolean station(JobDefinition job);

        boolean target(ItemTarget target);

        boolean amount(ItemAmount amount);

        Presence LIVE = new Presence() {

            @Override
            public boolean station(JobDefinition job) {
                return job.stationPresent();
            }

            @Override
            public boolean target(ItemTarget target) {
                return target.present();
            }

            @Override
            public boolean amount(ItemAmount amount) {
                return amount.present();
            }
        };
    }

    /**
     * Checks every definition's optional {@code colony_types} filter. Unknown names are a validation issue,
     * never a decode failure: they are reported and removed, and the definition keeps its known names. A
     * filter that named <em>only</em> unknown types drops the definition, because an empty filter would turn
     * content meant for one kind of colony into content for every colony.
     */
    static <T> Map<Identifier, T> cleanColonyTypes(Map<Identifier, T> parsed,
            Function<T, List<String>> types, BiFunction<T, List<String>, T> withTypes,
            List<ValidationIssue> collected) {
        Map<Identifier, T> accepted = new LinkedHashMap<>();
        for (Map.Entry<Identifier, T> entry : parsed.entrySet()) {
            T definition = entry.getValue();
            List<String> declared = types.apply(definition);
            if (declared.isEmpty()) {
                accepted.put(entry.getKey(), definition);
                continue;
            }
            ColonyType.FilterCheck check = ColonyType.checkFilter(declared);
            for (String unknown : check.unknown()) {
                warn(collected, entry.getKey(), "names unknown colony type '" + unknown + "' (ignored)", false);
            }
            if (check.matchesNothing()) {
                warn(collected, entry.getKey(), "names no known colony type and can never be used", true);
                continue;
            }
            accepted.put(entry.getKey(), check.known().equals(declared) ? definition
                    : withTypes.apply(definition, check.known()));
        }
        return accepted;
    }

    /** Drops housing tiers whose block is not registered — an unmatchable tier is dead weight. */
    private static Map<Identifier, HousingTier> validateHousing(Map<Identifier, HousingTier> parsed,
            List<ValidationIssue> collected) {
        Map<Identifier, HousingTier> accepted = new LinkedHashMap<>();
        for (HousingTier tier : parsed.values()) {
            if (!tier.blockPresent()) {
                warn(collected, tier.id(), "names unregistered housing block " + tier.block(), true);
                continue;
            }
            if (tier.capacity() <= 0) {
                warn(collected, tier.id(), "houses nobody (capacity 0)", true);
                continue;
            }
            accepted.put(tier.id(), tier);
        }
        return Collections.unmodifiableMap(accepted);
    }

    /**
     * Drops jobs that can never run — no outputs, an unregistered station block, or an input naming
     * content that is not installed. A job whose only problem is a missing input is dropped rather
     * than pruned: a recipe missing an ingredient is not a cheaper recipe, it is a broken one.
     */
    static Map<Identifier, JobDefinition> validateJobs(Map<Identifier, JobDefinition> parsed,
            List<ValidationIssue> collected, Presence presence) {
        Map<Identifier, JobDefinition> accepted = new LinkedHashMap<>();
        for (JobDefinition job : parsed.values()) {
            if (job.outputs().isEmpty()) {
                warn(collected, job.id(), "produces nothing (no outputs)", true);
                continue;
            }
            if (!presence.station(job)) {
                warn(collected, job.id(), "names unregistered station block " + job.station(), true);
                continue;
            }
            ItemTarget missingInput = null;
            for (ItemTarget input : job.inputs()) {
                if (!presence.target(input)) {
                    missingInput = input;
                    break;
                }
            }
            if (missingInput != null) {
                dropMissing(collected, job.id(), "input " + missingInput.label()
                        + " is not present in this launch", !job.colonyTypes().isEmpty());
                continue;
            }
            ItemAmount missingOutput = null;
            for (ItemAmount output : job.outputs()) {
                if (!presence.amount(output)) {
                    missingOutput = output;
                    break;
                }
            }
            if (missingOutput != null) {
                dropMissing(collected, job.id(), "output " + missingOutput.item()
                        + " is not registered in this launch", !job.colonyTypes().isEmpty());
                continue;
            }
            accepted.put(job.id(), job);
        }
        return Collections.unmodifiableMap(accepted);
    }

    /** Drops export entries whose target resolves to nothing — an empty tag sells nothing. */
    static Map<Identifier, ExportEntry> validateExports(Map<Identifier, ExportEntry> parsed,
            List<ValidationIssue> collected, Presence presence) {
        Map<Identifier, ExportEntry> accepted = new LinkedHashMap<>();
        for (ExportEntry entry : parsed.values()) {
            if (!presence.target(entry.target())) {
                dropMissing(collected, entry.id(),
                        "target " + entry.target().label() + " resolves to no item in this launch",
                        !entry.colonyTypes().isEmpty());
                continue;
            }
            accepted.put(entry.id(), entry);
        }
        return Collections.unmodifiableMap(accepted);
    }

    /**
     * Validates research in three passes: prune effects that point at content which did not survive
     * (the node stays), prune dangling prerequisites (the node stays), then peel the graph with
     * Kahn's algorithm — anything left is in, or behind, a cycle and can never be unlocked, so it is
     * dropped. The surviving map is in dependency order.
     */
    static Map<Identifier, ResearchNode> validateResearch(Map<Identifier, ResearchNode> parsed,
            Map<Identifier, JobDefinition> validJobs, Map<Identifier, HousingTier> validHousing,
            Map<Identifier, ExportEntry> validExports, List<ValidationIssue> collected) {

        // Pass 1: report effects that reference content which is not loaded. They stay in the node
        // (they simply match nothing) so that removing one mod does not silently reshape a tree.
        for (ResearchNode node : parsed.values()) {
            // Colony-type content may unlock a job that names another mod's items and was skipped with it
            // (see dropMissing); that is expected, so it is not reported.
            boolean typeFiltered = !node.colonyTypes().isEmpty();
            for (ResearchEffect effect : node.effects()) {
                if (effect instanceof ResearchEffect.Unknown unknown) {
                    warn(collected, node.id(), "unknown effect type " + unknown.unresolvedType() + " (ignored)", false);
                } else if (effect instanceof ResearchEffect.JobUnlock unlock) {
                    if (!validJobs.containsKey(unlock.job()) && !typeFiltered) {
                        warn(collected, node.id(), "unlocks unknown job " + unlock.job() + " (ignored)", false);
                    }
                } else if (effect instanceof ResearchEffect.HousingTierUnlock unlock) {
                    if (!validHousing.containsKey(unlock.tier())) {
                        warn(collected, node.id(), "unlocks unknown housing tier " + unlock.tier() + " (ignored)", false);
                    }
                } else if (effect instanceof ResearchEffect.ExportUnlock unlock) {
                    if (!validExports.containsKey(unlock.export()) && !typeFiltered) {
                        warn(collected, node.id(), "unlocks unknown export " + unlock.export() + " (ignored)", false);
                    }
                }
            }
        }

        // Pass 2: prune dangling prerequisites.
        Map<Identifier, ResearchNode> pruned = new LinkedHashMap<>();
        for (ResearchNode node : parsed.values()) {
            List<Identifier> kept = new ArrayList<>(node.requires().size());
            for (Identifier prerequisite : node.requires()) {
                if (parsed.containsKey(prerequisite)) {
                    kept.add(prerequisite);
                } else {
                    warn(collected, node.id(),
                            "requires unknown node " + prerequisite + " (that prerequisite is ignored)",
                            false);
                }
            }
            pruned.put(node.id(),
                    kept.size() == node.requires().size() ? node : node.withRequires(kept));
        }

        // Pass 3: Kahn peel. Whatever cannot be peeled is in or behind a cycle, and unreachable.
        Map<Identifier, ResearchNode> accepted = new LinkedHashMap<>();
        Set<Identifier> resolved = new HashSet<>();
        Map<Identifier, ResearchNode> remaining = new LinkedHashMap<>(pruned);
        boolean progressed = true;
        while (progressed && !remaining.isEmpty()) {
            progressed = false;
            Iterator<Map.Entry<Identifier, ResearchNode>> it = remaining.entrySet().iterator();
            while (it.hasNext()) {
                ResearchNode node = it.next().getValue();
                if (resolved.containsAll(node.requires())) {
                    accepted.put(node.id(), node);
                    resolved.add(node.id());
                    it.remove();
                    progressed = true;
                }
            }
        }
        for (ResearchNode node : remaining.values()) {
            warn(collected, node.id(),
                    "is in (or behind) a prerequisite cycle and can never unlock", true);
        }
        return Collections.unmodifiableMap(accepted);
    }

    /**
     * Drops blueprints that would place nothing and reports the rest of their problems without
     * dropping them.
     *
     * <p>The severity split is the important part. A palette entry naming a block from a mod that is
     * not installed leaves a <b>hole</b> — the rest of the structure still builds, which is exactly
     * what you want when somebody removes one mod from a pack — so it is {@code IGNORED}. A missing
     * research prerequisite is {@code IGNORED} too: the blueprint stays, it simply never becomes
     * eligible, and saying so in the report is more use than deleting it. Only a blueprint whose
     * every cell is a hole is {@code DROPPED}, because it can never do anything at all.
     */
    private static Map<Identifier, Blueprint> validateBlueprints(ResourceManager resources,
            Map<Identifier, Blueprint> parsed, Map<Identifier, ResearchNode> validResearch,
            List<ValidationIssue> collected, java.util.function.Predicate<String> modLoaded,
            Set<Identifier> modBuildingsOut) {
        Map<Identifier, Blueprint> accepted = new LinkedHashMap<>();
        for (Blueprint declared : parsed.values()) {
            Blueprint blueprint = declared;
            if (declared.structure().isPresent() && !declared.hasGrid()) {
                var grid = StructureNbt.load(resources, declared.structure().get());
                if (grid.result().isEmpty()) {
                    warn(collected, declared.id(), grid.error().map(e -> e.message())
                            .orElse("structure could not be read"), true);
                    continue;
                }
                blueprint = declared.withGrid(grid.result().get());
            }
            // Mod buildings (1.0.0): another mod's blueprint, of its own, Core and NeroColonies blocks only.
            if (!acceptModBuilding(blueprint, modLoaded, collected, modBuildingsOut)) {
                continue;
            }
            // Colony-type content may name another mod's blocks and items on purpose; reported quietly.
            boolean typeFiltered = !blueprint.colonyTypes().isEmpty();
            for (Identifier missing : blueprint.missingBlocks()) {
                noteMissing(collected, blueprint.id(),
                        "names unregistered block " + missing + " (those cells are left empty)", typeFiltered);
            }
            if (blueprint.blockCount() <= 0) {
                warn(collected, blueprint.id(), "places no blocks at all", true);
                continue;
            }
            Identifier needsResearch = blueprint.research().orElse(null);
            if (needsResearch != null && !validResearch.containsKey(needsResearch)) {
                warn(collected, blueprint.id(),
                        "requires unknown research " + needsResearch + " and can never be built", false);
            }
            for (ItemTarget material : blueprint.materials()) {
                if (!material.present()) {
                    noteMissing(collected, blueprint.id(), "material " + material.label()
                            + " is not present in this launch (it will always build unsupplied)", typeFiltered);
                }
            }
            accepted.put(blueprint.id(), blueprint);
        }
        // Namespaces that ship blueprints: a level another mod provides (1.0.0) is expected to be missing
        // when that mod is absent or ships none, and is then noted quietly instead of warned about.
        Set<String> blueprintNamespaces = new HashSet<>();
        for (Identifier id : accepted.keySet()) {
            blueprintNamespaces.add(id.getNamespace());
        }
        for (Blueprint blueprint : accepted.values()) {
            blueprint.upgradeTo().ifPresent(next -> {
                Blueprint successor = accepted.get(next);
                if (successor == null) {
                    noteMissing(collected, blueprint.id(), "upgrades to unknown blueprint " + next
                            + " (it simply has no upgrade)", ModBuildingRules.absentOptionalTarget(
                                    blueprint.id(), next, modLoaded, blueprintNamespaces));
                } else if (za.co.neroland.nerocolonies.colony.Plots.shrinks(blueprint, successor)) {
                    warn(collected, blueprint.id(), "upgrades to " + next + ", which is narrower or shallower ("
                            + successor.width() + " x " + successor.depth() + " against " + blueprint.width()
                            + " x " + blueprint.depth() + "; it simply has no upgrade)", false);
                }
            });
        }
        return Collections.unmodifiableMap(accepted);
    }

    /**
     * Applies the mod-building rules to one blueprint (see {@link ModBuildingRules}). A blueprint that is not
     * a mod building passes untouched; a mod building that keeps the rules passes and is recorded in
     * {@code modBuildingsOut}; one that breaks them is dropped with the reason. Package-private for the tests.
     *
     * @return whether the blueprint stays
     */
    static boolean acceptModBuilding(Blueprint blueprint, java.util.function.Predicate<String> modLoaded,
            List<ValidationIssue> collected, Set<Identifier> modBuildingsOut) {
        if (!ModBuildingRules.isModBuilding(blueprint.id(), modLoaded)) {
            return true;
        }
        String reason = ModBuildingRules.violation(blueprint);
        if (reason != null) {
            warn(collected, blueprint.id(), reason, true);
            return false;
        }
        modBuildingsOut.add(blueprint.id());
        return true;
    }

    /**
     * Checks every wonder against {@link WonderRules} (since 1.0.0). A wonder in a namespace that is neither
     * NeroColonies' nor a loaded mod's loads nothing: one in {@code minecraft} is dropped with a reason, an absent
     * mod's or a plain datapack's is skipped quietly. A wonder that breaks a rule is dropped with the reason; one
     * whose effect type is unknown is kept without its effect. Wonders are checked in id order, so which of two
     * wonders naming the same phase wins is the same on every server. Package-private for the tests.
     */
    static Map<Identifier, WonderDefinition> validateWonders(Map<Identifier, WonderDefinition> parsed,
            Map<Identifier, Blueprint> validBlueprints, List<ValidationIssue> collected,
            java.util.function.Predicate<String> modLoaded) {
        List<Identifier> ids = new ArrayList<>(parsed.keySet());
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        Map<Identifier, WonderDefinition> accepted = new LinkedHashMap<>();
        Set<Identifier> claimed = new HashSet<>();
        for (Identifier id : ids) {
            WonderDefinition wonder = parsed.get(id);
            String ns = id.getNamespace();
            if (!WonderRules.namespaceLoads(ns, modLoaded)) {
                if (ModBuildingRules.VANILLA.equals(ns)) {
                    warn(collected, id, "is in the minecraft namespace (a wonder belongs to NeroColonies or a mod)",
                            true);
                } else {
                    // An absent mod's wonder, or a plain datapack namespace: nothing to raise.
                    NeroColoniesCommon.LOGGER.debug(
                            "[NeroColonies] Wonder {} is in a namespace no loaded mod has; it loads nothing.", id);
                }
                continue;
            }
            String reason = WonderRules.violation(wonder, validBlueprints, claimed);
            if (reason == null) {
                reason = WonderRules.effectViolation(wonder);
            }
            if (reason != null) {
                warn(collected, id, reason, true);
                continue;
            }
            if (WonderRules.unknownEffect(wonder)) {
                warn(collected, id, "has unknown effect type '" + wonder.effect().get().type()
                        + "' (the wonder is raised without an effect)", false);
                wonder = wonder.withoutEffect();
            }
            claimed.addAll(wonder.phases());
            accepted.put(id, wonder);
        }
        return Collections.unmodifiableMap(accepted);
    }

    /**
     * Checks every tending file against {@link TendingRules} (since 1.0.0). The namespace rule is the wonder's:
     * {@code minecraft} is dropped with a reason, an absent mod's or a plain datapack's namespace loads nothing.
     * A file that breaks a rule is dropped with the reason; a budget out of range is clamped and reported. Files
     * are checked in id order, so which of two files naming one building wins is the same on every server.
     * Package-private for the tests.
     */
    static Map<Identifier, TendingDefinition> validateTending(Map<Identifier, TendingDefinition> parsed,
            Map<Identifier, Blueprint> validBlueprints, List<ValidationIssue> collected,
            java.util.function.Predicate<String> modLoaded) {
        List<Identifier> ids = new ArrayList<>(parsed.keySet());
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        Map<Identifier, TendingDefinition> accepted = new LinkedHashMap<>();
        Set<Identifier> claimed = new HashSet<>();
        for (Identifier id : ids) {
            TendingDefinition file = parsed.get(id);
            String ns = id.getNamespace();
            if (!TendingRules.namespaceLoads(ns, modLoaded)) {
                if (ModBuildingRules.VANILLA.equals(ns)) {
                    warn(collected, id,
                            "is in the minecraft namespace (a tending file belongs to NeroColonies or a mod)", true);
                } else {
                    NeroColoniesCommon.LOGGER.debug(
                            "[NeroColonies] Tending file {} is in a namespace no loaded mod has; it loads nothing.", id);
                }
                continue;
            }
            String reason = TendingRules.violation(file, validBlueprints,
                    (blueprint, block) -> blueprint == null ? 0 : blueprint.cellsOf(block).size(), claimed);
            if (reason != null) {
                warn(collected, id, reason, true);
                continue;
            }
            for (TendingDefinition.Machine machine : file.machines()) {
                if (TendingRules.budgetClamped(machine)) {
                    warn(collected, id, "machine " + machine.block() + ": budget " + machine.budget()
                            + " clamped to " + machine.clampedBudget(), false);
                }
            }
            claimed.addAll(file.buildings());
            accepted.put(id, file);
        }
        return Collections.unmodifiableMap(accepted);
    }

    /**
     * Checks every making file against {@link MakingRules} (since 2.0.0). A building that is not loaded is left
     * out with a note, so a file can name buildings of a newer version; a file left with none loads nothing.
     */
    static Map<Identifier, MakingDefinition> validateMaking(Map<Identifier, MakingDefinition> parsed,
            Map<Identifier, Blueprint> validBlueprints, List<ValidationIssue> collected,
            java.util.function.Predicate<String> modLoaded) {
        List<Identifier> ids = new ArrayList<>(parsed.keySet());
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        Map<Identifier, MakingDefinition> accepted = new LinkedHashMap<>();
        for (Identifier id : ids) {
            MakingDefinition file = parsed.get(id);
            if (!TendingRules.namespaceLoads(id.getNamespace(), modLoaded)) {
                if (ModBuildingRules.VANILLA.equals(id.getNamespace())) {
                    warn(collected, id,
                            "is in the minecraft namespace (a making file belongs to NeroColonies or a mod)", true);
                }
                continue;
            }
            String reason = MakingRules.violation(file);
            if (reason != null) {
                warn(collected, id, reason, true);
                continue;
            }
            List<Identifier> buildings = new ArrayList<>();
            for (Identifier building : file.buildings()) {
                if (validBlueprints.containsKey(building)) {
                    buildings.add(building);
                } else {
                    warn(collected, id, "names building " + building + ", which is not loaded (left out)", false);
                }
            }
            if (buildings.isEmpty()) {
                warn(collected, id, "none of its buildings is loaded", true);
                continue;
            }
            accepted.put(id, new MakingDefinition(id, buildings, file.trade(), file.crafts(), file.smelts(),
                    file.makes()));
        }
        return Collections.unmodifiableMap(accepted);
    }

    /** NeroColonies' own ores first, each part by name: a screen shows them in this order. */
    private static Map<Identifier, MineOre> sortOres(Map<Identifier, MineOre> loaded) {
        Map<Identifier, MineOre> out = new LinkedHashMap<>();
        loaded.values().stream().sorted(java.util.Comparator
                .comparing((MineOre ore) -> !NeroColoniesCommon.MOD_ID.equals(ore.id().getNamespace()))
                .thenComparing(ore -> !"minecraft".equals(ore.icon().getNamespace()))
                .thenComparing(ore -> ore.id().toString())).forEach(ore -> out.put(ore.id(), ore));
        return Collections.unmodifiableMap(out);
    }

    /** The tour files that can be used (since 2.0.0). */
    static List<TourDefinition> validateTour(Map<Identifier, TourDefinition> parsed,
            List<ValidationIssue> collected) {
        List<TourDefinition> accepted = new ArrayList<>();
        parsed.forEach((id, file) -> {
            String reason = TourDefinition.violation(file);
            if (reason == null) {
                accepted.add(file);
            } else {
                warn(collected, id, reason, true);
            }
        });
        return accepted;
    }

    /**
     * Checks every duties file against {@link DutyRules} (since 2.0.0). A building that is not loaded is left out.
     * NeroColonies' own files name other mods' buildings, so with those nothing is said about a missing one.
     */
    static Map<Identifier, DutyDefinition> validateDuties(Map<Identifier, DutyDefinition> parsed,
            Map<Identifier, Blueprint> validBlueprints, List<ValidationIssue> collected,
            java.util.function.Predicate<String> modLoaded) {
        List<Identifier> ids = new ArrayList<>(parsed.keySet());
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        Map<Identifier, DutyDefinition> accepted = new LinkedHashMap<>();
        for (Identifier id : ids) {
            DutyDefinition file = parsed.get(id);
            if (!TendingRules.namespaceLoads(id.getNamespace(), modLoaded)) {
                if (ModBuildingRules.VANILLA.equals(id.getNamespace())) {
                    warn(collected, id,
                            "is in the minecraft namespace (a duties file belongs to NeroColonies or a mod)", true);
                }
                continue;
            }
            String reason = DutyRules.violation(file);
            if (reason != null) {
                warn(collected, id, reason, true);
                continue;
            }
            boolean own = NeroColoniesCommon.MOD_ID.equals(id.getNamespace());
            List<Identifier> buildings = new ArrayList<>();
            for (Identifier building : file.buildings()) {
                if (validBlueprints.containsKey(building)) {
                    buildings.add(building);
                } else if (!own || NeroColoniesCommon.MOD_ID.equals(building.getNamespace())) {
                    warn(collected, id, "names building " + building + ", which is not loaded (left out)", false);
                }
            }
            if (!buildings.isEmpty()) {
                accepted.put(id, file.withBuildings(buildings));
            } else if (!own) {
                warn(collected, id, "none of its buildings is loaded", true);
            }
        }
        return Collections.unmodifiableMap(accepted);
    }

    /**
     * Checks every attraction file (since 2.0.0) and files it under each of its buildings. The first file in the order
     * of their ids wins a building. NeroColonies' own files name other mods' buildings, and nothing is said about one
     * that is not there.
     */
    static Map<Identifier, AttractionDefinition> validateAttractions(Map<Identifier, AttractionDefinition> parsed,
            Map<Identifier, Blueprint> validBlueprints, List<ValidationIssue> collected,
            java.util.function.Predicate<String> modLoaded) {
        List<Identifier> ids = new ArrayList<>(parsed.keySet());
        // A mod's own file about its building goes before ours.
        ids.sort(java.util.Comparator.comparing((Identifier id) -> NeroColoniesCommon.MOD_ID.equals(id.getNamespace()))
                .thenComparing(Identifier::toString));
        Map<Identifier, AttractionDefinition> out = new LinkedHashMap<>();
        for (Identifier id : ids) {
            AttractionDefinition file = parsed.get(id);
            if (!TendingRules.namespaceLoads(id.getNamespace(), modLoaded)) {
                continue;
            }
            String reason = AttractionDefinition.violation(file);
            if (reason != null) {
                warn(collected, id, reason, true);
                continue;
            }
            boolean own = NeroColoniesCommon.MOD_ID.equals(id.getNamespace());
            for (Identifier building : file.buildings()) {
                if (validBlueprints.containsKey(building)) {
                    out.putIfAbsent(building, file);
                } else if (!own || NeroColoniesCommon.MOD_ID.equals(building.getNamespace())) {
                    warn(collected, id, "names building " + building + ", which is not loaded (left out)", false);
                }
            }
        }
        return Collections.unmodifiableMap(out);
    }

    /** Tended building id to its tending file. */
    static Map<Identifier, TendingDefinition> indexTending(Map<Identifier, TendingDefinition> loaded) {
        Map<Identifier, TendingDefinition> out = new LinkedHashMap<>();
        for (TendingDefinition file : loaded.values()) {
            for (Identifier building : file.buildings()) {
                out.putIfAbsent(building, file);
            }
        }
        return Collections.unmodifiableMap(out);
    }

    /**
     * The blueprints with the Engineer added to every tended building's {@code unlocks} (since 1.0.0), so the
     * trade's places, workplaces, link counts and gallery labels all come from the one unlock list. Derived at
     * load; the files on disk and the blueprint codec are untouched. Package-private for the tests.
     */
    static Map<Identifier, Blueprint> withEngineer(Map<Identifier, Blueprint> blueprints,
            Map<Identifier, TendingDefinition> loaded) {
        if (loaded.isEmpty()) {
            return blueprints;
        }
        Set<Identifier> tended = new HashSet<>(TendingRules.tendedBuildings(loaded.values()));
        Map<Identifier, Blueprint> out = new LinkedHashMap<>();
        for (Map.Entry<Identifier, Blueprint> entry : blueprints.entrySet()) {
            Blueprint blueprint = entry.getValue();
            if (tended.contains(entry.getKey()) && !blueprint.unlocks().contains(TendingRules.ENGINEER)) {
                List<Identifier> unlocks = new ArrayList<>(blueprint.unlocks());
                unlocks.add(TendingRules.ENGINEER);
                blueprint = blueprint.withUnlocks(unlocks);
            }
            out.put(entry.getKey(), blueprint);
        }
        return Collections.unmodifiableMap(out);
    }

    /**
     * Checks every colony crops file against {@link CropRules} (since 1.0.0). A file belongs to a mod: one in the
     * {@code minecraft} or {@code nerocolonies} namespace is dropped with a reason, one in an absent mod's or a
     * plain datapack's namespace loads nothing. A file that breaks a rule is dropped with the reason. Files are
     * checked in id order, so which of two files naming one building wins is the same on every server.
     * Package-private for the tests.
     */
    static Map<Identifier, CropDefinition> validateCrops(Map<Identifier, CropDefinition> parsed,
            Map<Identifier, Blueprint> validBlueprints, Set<Identifier> modBuildings, List<ValidationIssue> collected,
            java.util.function.Predicate<String> modLoaded, java.util.function.Predicate<Identifier> itemExists,
            java.util.function.Predicate<Identifier> plantable) {
        List<Identifier> ids = new ArrayList<>(parsed.keySet());
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        Map<Identifier, CropDefinition> accepted = new LinkedHashMap<>();
        Set<Identifier> claimed = new HashSet<>();
        for (Identifier id : ids) {
            CropDefinition file = parsed.get(id);
            String ns = id.getNamespace();
            if (!CropRules.namespaceLoads(ns, modLoaded)) {
                if (ModBuildingRules.VANILLA.equals(ns) || ModBuildingRules.OWN.equals(ns)) {
                    warn(collected, id, "is in the " + ns + " namespace (a crops file belongs to a mod)", true);
                } else {
                    NeroColoniesCommon.LOGGER.debug(
                            "[NeroColonies] Crops file {} is in a namespace no loaded mod has; it loads nothing.", id);
                }
                continue;
            }
            String reason = CropRules.violation(file, validBlueprints, modBuildings, itemExists, plantable, claimed);
            if (reason != null) {
                warn(collected, id, reason, true);
                continue;
            }
            claimed.addAll(file.buildings());
            accepted.put(id, file);
        }
        return Collections.unmodifiableMap(accepted);
    }

    /** Crops building id to its crops file. */
    static Map<Identifier, CropDefinition> indexCrops(Map<Identifier, CropDefinition> loaded) {
        Map<Identifier, CropDefinition> out = new LinkedHashMap<>();
        for (CropDefinition file : loaded.values()) {
            for (Identifier building : file.buildings()) {
                out.putIfAbsent(building, file);
            }
        }
        return Collections.unmodifiableMap(out);
    }

    /**
     * Checks every export sales file against {@link ExportSaleRules} (since 1.0.0). A file belongs to a mod: one in
     * the {@code minecraft} or {@code nerocolonies} namespace is dropped with a reason, one in an absent mod's or a
     * plain datapack's namespace loads nothing. A file that breaks a rule is dropped with the reason. Files are
     * checked in id order, so which of two files naming one building wins is the same on every server.
     * Package-private for the tests.
     */
    static Map<Identifier, ExportSaleDefinition> validateExportSales(Map<Identifier, ExportSaleDefinition> parsed,
            Map<Identifier, Blueprint> validBlueprints, Set<Identifier> modBuildings, List<ValidationIssue> collected,
            java.util.function.Predicate<String> modLoaded) {
        List<Identifier> ids = new ArrayList<>(parsed.keySet());
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        Map<Identifier, ExportSaleDefinition> accepted = new LinkedHashMap<>();
        Set<Identifier> claimed = new HashSet<>();
        for (Identifier id : ids) {
            ExportSaleDefinition file = parsed.get(id);
            String ns = id.getNamespace();
            if (!ExportSaleRules.namespaceLoads(ns, modLoaded)) {
                if (ModBuildingRules.VANILLA.equals(ns) || ModBuildingRules.OWN.equals(ns)) {
                    warn(collected, id, "is in the " + ns + " namespace (an export sales file belongs to a mod)",
                            true);
                } else {
                    NeroColoniesCommon.LOGGER.debug(
                            "[NeroColonies] Export sales file {} is in a namespace no loaded mod has; it loads "
                                    + "nothing.", id);
                }
                continue;
            }
            String reason = ExportSaleRules.violation(file, validBlueprints, modBuildings, claimed);
            if (reason != null) {
                warn(collected, id, reason, true);
                continue;
            }
            for (ExportSaleDefinition.Post post : file.buildings()) {
                claimed.add(post.building());
            }
            accepted.put(id, file);
        }
        return Collections.unmodifiableMap(accepted);
    }

    /** Selling building id to its export sales entry. */
    static Map<Identifier, ExportSaleDefinition.Post> indexExportSales(Map<Identifier, ExportSaleDefinition> loaded) {
        Map<Identifier, ExportSaleDefinition.Post> out = new LinkedHashMap<>();
        for (ExportSaleDefinition file : loaded.values()) {
            for (ExportSaleDefinition.Post post : file.buildings()) {
                out.putIfAbsent(post.building(), post);
            }
        }
        return Collections.unmodifiableMap(out);
    }

    /**
     * Checks every building morale file against {@link MoraleBonusRules} (since 1.0.0). A file belongs to a mod:
     * one in the {@code minecraft} or {@code nerocolonies} namespace is dropped with a reason, one in an absent
     * mod's or a plain datapack's namespace loads nothing. A file that breaks a rule is dropped with the reason.
     * Files are checked in id order, so which of two files naming one building wins is the same on every server.
     * Package-private for the tests.
     */
    static Map<Identifier, MoraleBonusDefinition> validateMoraleBonuses(Map<Identifier, MoraleBonusDefinition> parsed,
            Map<Identifier, Blueprint> validBlueprints, Set<Identifier> modBuildings, List<ValidationIssue> collected,
            java.util.function.Predicate<String> modLoaded) {
        List<Identifier> ids = new ArrayList<>(parsed.keySet());
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        Map<Identifier, MoraleBonusDefinition> accepted = new LinkedHashMap<>();
        Set<Identifier> claimed = new HashSet<>();
        for (Identifier id : ids) {
            MoraleBonusDefinition file = parsed.get(id);
            String ns = id.getNamespace();
            if (!MoraleBonusRules.namespaceLoads(ns, modLoaded)) {
                if (ModBuildingRules.VANILLA.equals(ns) || ModBuildingRules.OWN.equals(ns)) {
                    warn(collected, id, "is in the " + ns + " namespace (a building morale file belongs to a mod)",
                            true);
                } else {
                    NeroColoniesCommon.LOGGER.debug(
                            "[NeroColonies] Building morale file {} is in a namespace no loaded mod has; it loads "
                                    + "nothing.", id);
                }
                continue;
            }
            String reason = MoraleBonusRules.violation(file, validBlueprints, modBuildings, claimed);
            if (reason != null) {
                warn(collected, id, reason, true);
                continue;
            }
            for (MoraleBonusDefinition.Entry entry : file.buildings()) {
                claimed.add(entry.building());
            }
            accepted.put(id, file);
        }
        return Collections.unmodifiableMap(accepted);
    }

    /** Morale building id to its building morale entry. */
    static Map<Identifier, MoraleBonusDefinition.Entry> indexMoraleBonuses(
            Map<Identifier, MoraleBonusDefinition> loaded) {
        Map<Identifier, MoraleBonusDefinition.Entry> out = new LinkedHashMap<>();
        for (MoraleBonusDefinition file : loaded.values()) {
            for (MoraleBonusDefinition.Entry entry : file.buildings()) {
                out.putIfAbsent(entry.building(), entry);
            }
        }
        return Collections.unmodifiableMap(out);
    }

    /** Whether an item with this id exists in this launch (asked only while content loads). */
    private static boolean itemExists(Identifier id) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id);
    }

    /**
     * Whether a block with this id exists and is a plain crop: a vanilla {@code CropBlock} (so the Farmer can tell
     * when it is ripe) with no block entity (the colony never places or breaks a block entity).
     */
    private static boolean plantable(Identifier id) {
        if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id)) {
            return false;
        }
        net.minecraft.world.level.block.Block block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(id);
        return block instanceof net.minecraft.world.level.block.CropBlock
                && !(block instanceof net.minecraft.world.level.block.EntityBlock);
    }

    /** Phase blueprint id to its wonder. */
    static Map<Identifier, WonderDefinition> indexWonderPhases(Map<Identifier, WonderDefinition> loaded) {
        Map<Identifier, WonderDefinition> out = new LinkedHashMap<>();
        for (WonderDefinition wonder : loaded.values()) {
            for (Identifier phase : wonder.phases()) {
                out.putIfAbsent(phase, wonder);
            }
        }
        return Collections.unmodifiableMap(out);
    }

    /**
     * Resolves every style's looks against the loaded blueprints. A look for an unknown blueprint, one
     * whose structure cannot be read, one with a different footprint or one that places nothing is
     * dropped from its style (the building keeps its standard look); the style itself stays. A file
     * that claims the reserved standard id is dropped. Styles come out in id order, so every server and
     * the beacon screen cycle them the same way.
     */
    private static Map<Identifier, ColonyStyle> validateStyles(ResourceManager resources,
            Map<Identifier, ColonyStyle> parsed, Map<Identifier, Blueprint> validBlueprints,
            Set<Identifier> modBuildingIds, List<ValidationIssue> collected) {
        List<Identifier> ids = new ArrayList<>(parsed.keySet());
        ids.sort(java.util.Comparator.comparing(Identifier::toString));
        Map<Identifier, ColonyStyle> accepted = new LinkedHashMap<>();
        for (Identifier styleId : ids) {
            ColonyStyle style = parsed.get(styleId);
            if (ColonyStyle.STANDARD.equals(styleId)) {
                warn(collected, styleId, "uses the reserved id of the standard look", true);
                continue;
            }
            Map<Identifier, Blueprint> variants = new LinkedHashMap<>();
            for (Map.Entry<Identifier, ColonyStyle.Look> entry : style.looks().entrySet()) {
                Identifier baseId = entry.getKey();
                ColonyStyle.Look look = entry.getValue();
                Blueprint base = validBlueprints.get(baseId);
                if (base == null) {
                    warn(collected, styleId, "restyles unknown blueprint " + baseId + " (ignored)", false);
                    continue;
                }
                if (modBuildingIds.contains(baseId) && !baseId.getNamespace().equals(styleId.getNamespace())) {
                    warn(collected, styleId, "restyles mod building " + baseId
                            + ", which only its own mod may restyle (it keeps its standard look)", false);
                    continue;
                }
                var grid = look.usesStructure()
                        ? StructureNbt.load(resources, look.structure().get())
                        : Blueprint.grid(look.palette(), look.layers());
                if (grid.result().isEmpty()) {
                    warn(collected, styleId, "building " + baseId + ": " + grid.error().map(e -> e.message())
                            .orElse("layout could not be read") + " (it keeps its standard look)", false);
                    continue;
                }
                var applied = ColonyStyle.apply(base, grid.result().get(), look.materials());
                if (applied.result().isEmpty()) {
                    warn(collected, styleId, "building " + baseId + " " + applied.error().map(e -> e.message())
                            .orElse("does not fit") + " (it keeps its standard look)", false);
                    continue;
                }
                Blueprint variant = applied.result().get();
                String impure = modBuildingIds.contains(baseId) ? ModBuildingRules.violation(variant) : null;
                if (impure != null) {
                    warn(collected, styleId, "building " + baseId + " " + impure + " (it keeps its standard look)",
                            false);
                    continue;
                }
                for (Identifier missing : variant.missingBlocks()) {
                    warn(collected, styleId, "building " + baseId + " names unregistered block " + missing
                            + " (those cells are left empty)", false);
                }
                if (variant.blockCount() <= 0) {
                    warn(collected, styleId, "building " + baseId
                            + " places no blocks at all (it keeps its standard look)", false);
                    continue;
                }
                for (ItemTarget material : variant.materials()) {
                    if (!material.present()) {
                        warn(collected, styleId, "building " + baseId + " material " + material.label()
                                + " is not present in this launch (it will always build unsupplied)", false);
                    }
                }
                variants.put(baseId, variant);
            }
            if (!style.blocks().isEmpty()) {
                for (Identifier to : style.blocks().values()) {
                    if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(to)) {
                        warn(collected, styleId, "swaps to unregistered block " + to
                                + " (those cells are left empty)", false);
                    }
                }
                List<Identifier> baseIds = new ArrayList<>(validBlueprints.keySet());
                baseIds.sort(java.util.Comparator.comparing(Identifier::toString));
                for (Identifier baseId : baseIds) {
                    if (style.looks().containsKey(baseId) || modBuildingIds.contains(baseId)) {
                        continue; // a block swap never reaches into a mod building (its purity rule)
                    }
                    Blueprint base = validBlueprints.get(baseId);
                    Blueprint swapped = ColonyStyle.swapBlocks(base, style.blocks());
                    if (swapped != base && swapped.blockCount() > 0) {
                        variants.put(baseId, swapped);
                    }
                }
            }
            if (variants.isEmpty()) {
                warn(collected, styleId, "restyles no building (it is not offered)", true);
                continue;
            }
            accepted.put(styleId, style.withVariants(variants));
        }
        return Collections.unmodifiableMap(accepted);
    }

    private static Map<Identifier, ProfessionDefinition> validateProfessions(
            Map<Identifier, ProfessionDefinition> parsed, Map<Identifier, Blueprint> validBlueprints,
            List<ValidationIssue> collected) {
        Map<Identifier, ProfessionDefinition> accepted = new LinkedHashMap<>();
        for (ProfessionDefinition profession : parsed.values()) {
            profession.tool().ifPresent(tool -> {
                if (!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(tool)) {
                    warn(collected, profession.id(), "names unregistered tool " + tool
                            + " (Nerans of this trade work empty-handed)", false);
                }
            });
            for (ItemAmount output : profession.outputs()) {
                if (!output.present()) {
                    warn(collected, profession.id(), "output " + output.item()
                            + " is not registered in this launch (ignored)", false);
                }
            }
            boolean unlockable = false;
            for (Blueprint blueprint : validBlueprints.values()) {
                if (blueprint.unlocks().contains(profession.id())) {
                    unlockable = true;
                    break;
                }
            }
            // The Engineer (1.0.0) is opened by tending files, not by a blueprint's own unlocks: without a mod
            // that ships one it simply has no workplace, which is no fault of the content.
            if (!unlockable && !TendingRules.ENGINEER.equals(profession.id())) {
                warn(collected, profession.id(),
                        "is unlocked by no blueprint and can never be assigned", false);
            }
            accepted.put(profession.id(), profession);
        }
        for (Blueprint blueprint : validBlueprints.values()) {
            for (Identifier unlock : blueprint.unlocks()) {
                if (!accepted.containsKey(unlock)) {
                    warn(collected, blueprint.id(), "unlocks unknown profession " + unlock + " (ignored)",
                            false);
                }
            }
        }
        return Collections.unmodifiableMap(accepted);
    }

    /** Lowest priority first, ties broken by id so the planner's order never depends on file order. */
    private static List<Blueprint> orderBlueprints(Map<Identifier, Blueprint> loaded) {
        List<Blueprint> ordered = new ArrayList<>(loaded.values());
        ordered.sort((a, b) -> {
            int byPriority = Integer.compare(a.priority(), b.priority());
            return byPriority != 0 ? byPriority : a.id().toString().compareTo(b.id().toString());
        });
        return List.copyOf(ordered);
    }

    private static Map<Identifier, HousingTier> indexHousingByBlock(Map<Identifier, HousingTier> tiers) {
        Map<Identifier, HousingTier> index = new LinkedHashMap<>();
        for (HousingTier tier : tiers.values()) {
            HousingTier previous = index.put(tier.block(), tier);
            if (previous != null && previous.tier() > tier.tier()) {
                // Two tiers claiming one block: the higher tier wins, deterministically.
                index.put(tier.block(), previous);
            }
        }
        return Collections.unmodifiableMap(index);
    }

    /**
     * Drops a definition that names content missing from this launch. Content filtered to particular colony
     * types (the planetary profiles) names another mod's items on purpose and is expected to vanish when that
     * mod is absent, so it is dropped quietly: a debug line and no validation issue. Everything else is
     * reported as before.
     */
    private static void dropMissing(List<ValidationIssue> collected, Identifier id, String detail,
            boolean typeFiltered) {
        if (typeFiltered) {
            NeroColoniesCommon.LOGGER.debug("[NeroColonies] {} {}; colony-type content, skipped.", id, detail);
            return;
        }
        warn(collected, id, detail, true);
    }

    /**
     * The non-dropping counterpart of {@link #dropMissing}: a part of a definition that names missing
     * content is ignored, quietly for colony-type content and as an IGNORED issue otherwise.
     */
    private static void noteMissing(List<ValidationIssue> collected, Identifier id, String detail,
            boolean typeFiltered) {
        if (typeFiltered) {
            NeroColoniesCommon.LOGGER.debug("[NeroColonies] {} {}; colony-type content, ignored.", id, detail);
            return;
        }
        warn(collected, id, detail, false);
    }

    private static void warn(List<ValidationIssue> collected, Identifier id, String detail,
            boolean dropped) {
        NeroColoniesCommon.LOGGER.warn("[NeroColonies] {} {}{}", id, detail,
                dropped ? "; dropped." : ".");
        collected.add(dropped ? ValidationIssue.dropped(id, detail) : ValidationIssue.ignored(id, detail));
    }

    /** {@code <ns>:nerocolonies/jobs/foo/bar.json} -> {@code <ns>:foo/bar}. */
    private static Identifier toDefinitionId(Identifier file, String directory) {
        String path = file.getPath();
        if (!path.startsWith(directory + "/") || !path.endsWith(EXTENSION)) {
            return null;
        }
        String trimmed = path.substring(directory.length() + 1, path.length() - EXTENSION.length());
        return Identifier.fromNamespaceAndPath(file.getNamespace(), trimmed);
    }
}
