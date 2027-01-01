package za.co.neroland.nerocolonies.config;

import za.co.neroland.nerolandcore.config.ConfigManager;
import za.co.neroland.nerolandcore.config.ConfigSchema;
import za.co.neroland.nerolandcore.config.ConfigValue;

import za.co.neroland.nerocolonies.NeroColoniesCommon;

/**
 * NeroColonies config schema, built on Neroland Core's config framework (file
 * {@code config/nerocolonies.properties}, hot-reloadable via {@code /neroland config reload}).
 * Registered once from {@link NeroColoniesCommon#init()}, before anything else — every other
 * subsystem reads it, including telemetry's opt-out flag.
 *
 * <p>The whole schema lands here in one go even though later stages are the ones that read most of
 * it: a config file that grows key by key across stages is a config file players have to keep
 * re-reading. Every gameplay key is {@code serverAuthoritative} — colonies are decided by the
 * server and clients are told the values rather than choosing them.
 *
 * <p><b>POPIA/GDPR:</b> {@code telemetryEnabled} is deliberately <b>not</b> server-authoritative —
 * anonymous crash reporting is a per-client opt-out that a server must never force on or off.
 * {@code accessLogEnabled} defaults to <b>false</b>: nothing player-shaped is recorded unless an
 * operator turns it on, and what it records then is bounded by {@code accessLogRetentionDays}.
 */
public final class NeroColoniesConfig {

    public static final ConfigSchema SCHEMA =
            ConfigSchema.create(NeroColoniesCommon.MOD_ID, "NeroColonies configuration.");

    // --- Crash telemetry (client-local opt-out) -----------------------------

    private static final ConfigValue<Boolean> TELEMETRY = SCHEMA.bool(
            "telemetryEnabled", true, false,
            "send anonymous, NeroColonies-only crash reports (Sentry, EU servers) - stack trace, "
                    + "mod/MC/loader/OS/Java versions, your other installed mods, this mod's config, "
                    + "an anonymous per-launch session marker; no IP, username, UUID, world "
                    + "data, colony ownership or chat; file paths scrubbed of your account name. "
                    + "On by default; false = opt out of all of it "
                    + "(client-local, takes effect on restart). "
                    + "See PRIVACY.md");

    // --- Claims and caps (server-authoritative) -----------------------------

    public static final ConfigValue<Integer> MAX_COLONIES_PER_PLAYER = SCHEMA.intRange(
            "maxColoniesPerPlayer", 3, 0, 64, true,
            "How many colonies one player may own at once. 0 disables founding new colonies.");

    public static final ConfigValue<Integer> MAX_COLONIES_TOTAL = SCHEMA.intRange(
            "maxColoniesTotal", 200, 1, 10000, true,
            "Server-wide colony cap. The safety net behind the per-player cap; also bounds how much "
                    + "work the colony tick can ever create.");

    public static final ConfigValue<Integer> CLAIM_RADIUS = SCHEMA.intRange(
            "claimRadius", 48, 8, 512, true,
            "Beacon claim radius in blocks. RANGE upgrade modules add to this per colony.");

    public static final ConfigValue<Integer> MIN_COLONY_SPACING = SCHEMA.intRange(
            "minColonySpacing", 192, 0, 8192, true,
            "Minimum distance between two colony beacons in the same dimension. A placement inside "
                    + "this radius is refused with a translated message rather than silently allowed.");

    // --- Population and performance (server-authoritative) ------------------

    public static final ConfigValue<Integer> COLONISTS_PER_COLONY = SCHEMA.intRange(
            "colonistsPerColony", 48, 0, 256, true,
            "Population cap per colony. Housing capacity can never raise the roster above this. "
                    + "The default leaves room for the Metropolis stage thresholds.");

    public static final ConfigValue<Integer> FOUNDER_COLONIST_COUNT = SCHEMA.intRange(
            "founderColonistCount", 2, 0, 8, true,
            "Colonists that arrive with a newly placed colony beacon. They exist without housing "
                    + "(they are what builds the first housing) but still count toward "
                    + "colonistsPerColony and maxLoadedColonists. 0 disables founders, which also "
                    + "means autonomous construction never starts until you build housing by hand.");

    public static final ConfigValue<Integer> MAX_LOADED_COLONISTS = SCHEMA.intRange(
            "maxLoadedColonists", 300, 0, 5000, true,
            "Global cap on colonist entities alive at once across all loaded colonies.");

    public static final ConfigValue<Integer> COLONY_TICK_INTERVAL_TICKS = SCHEMA.intRange(
            "colonyTickIntervalTicks", 100, 20, 12000, true,
            "How often a colony processes production, food and morale. Colonies are staggered across "
                    + "this interval so N colonies never tick on the same game tick.");

    public static final ConfigValue<Integer> COLONY_TICK_BUDGET_MS = SCHEMA.intRange(
            "colonyTickBudgetMs", 5, 1, 200, true,
            "Millisecond budget for colony processing per game tick. The remainder of a batch is "
                    + "deferred to the next tick rather than blowing the tick time.");

    public static final ConfigValue<Integer> AI_ACTIVE_RADIUS = SCHEMA.intRange(
            "aiActiveRadius", 64, 0, 512, true,
            "Distance from an owner or access-list member within which Neran AI runs at full rate. "
                    + "Beyond it Nerans start new walks far less often, but a walk already under way "
                    + "always finishes. Production carries on regardless.");

    public static final ConfigValue<Boolean> FIXED_TIME_IS_DAY = SCHEMA.bool(
            "fixedTimeIsDay", true, true,
            "In dimensions with a fixed time of day (no day/night cycle), whether Nerans keep a "
                    + "working day (true) or stay home as if it were always night (false).");

    public static final ConfigValue<Boolean> DEBUG_FAST_GROWTH = SCHEMA.bool(
            "debugFastGrowth", false, true,
            "TESTING ONLY - leave false. Compresses colony timings for runtime verification: colony "
                    + "cycles and housing sweeps run five times as often and construction places four "
                    + "times as many blocks per cycle.");

    public static final ConfigValue<Integer> HOUSING_SCAN_INTERVAL_TICKS = SCHEMA.intRange(
            "housingScanIntervalTicks", 600, 100, 24000, true,
            "How often the claim is rescanned for housing blocks to recompute capacity and comfort.");

    // --- Offline catch-up (server-authoritative) ----------------------------

    public static final ConfigValue<Integer> CATCH_UP_MAX_HOURS = SCHEMA.intRange(
            "catchUpMaxHours", 24, 0, 720, true,
            "Cap on the offline window a colony catches up on when its chunk reloads. 0 disables "
                    + "catch-up entirely (colonies then only ever produce while loaded).");

    public static final ConfigValue<Double> CATCH_UP_EFFICIENCY = SCHEMA.doubleRange(
            "catchUpEfficiency", 0.5D, 0.0D, 1.0D, true,
            "Multiplier applied to consumption, life support and construction credit during offline "
                    + "catch-up (job stations do not produce while unloaded). Below 1.0 so "
                    + "there is no incentive to chunk-load a planet for free yield.");

    // --- Life support and food (server-authoritative) -----------------------

    public static final ConfigValue<Integer> FOOD_PER_COLONIST_PER_CYCLE = SCHEMA.intRange(
            "foodPerColonistPerCycle", 1, 0, 64, true,
            "Food items consumed per colonist per colony tick. 0 makes colonies never hungry.");

    public static final ConfigValue<Integer> OXYGEN_MB_PER_COLONIST_PER_CYCLE = SCHEMA.intRange(
            "oxygenMbPerColonistPerCycle", 20, 0, 10000, true,
            "Millibuckets of oxygen gas burnt per colonist per colony tick to hold life support.");

    public static final ConfigValue<Long> OXYGEN_GENERATOR_ENERGY_PER_TICK = SCHEMA.longRange(
            "oxygenGeneratorEnergyPerTick", 40L, 0L, 1_000_000L, true,
            "Energy per tick the colony oxygen generator draws while running.");

    public static final ConfigValue<Integer> OXYGEN_GENERATOR_AIR_RADIUS = SCHEMA.intRange(
            "oxygenGeneratorAirRadius", 16, 0, 64, true,
            "Radius in blocks of the breathable air a Colony Oxygen Generator supplies to players in a world "
                    + "that needs life support (Neroland Core's breathable-air contract; Nerospace answers it). "
                    + "0 turns the air off.");

    public static final ConfigValue<Integer> OXYGEN_GENERATOR_AIR_MB_PER_REFRESH = SCHEMA.intRange(
            "oxygenGeneratorAirMbPerRefresh", 40, 0, 16000, true,
            "Millibuckets of oxygen a Colony Oxygen Generator burns every 40 ticks to keep its breathable air "
                    + "up. A generator in a colony's claim keeps 1000 mB back for colony life support.");

    public static final ConfigValue<Integer> LIFE_SUPPORT_GRACE_TICKS = SCHEMA.intRange(
            "lifeSupportGraceTicks", 1200, 0, 72000, true,
            "How long life support stays DEGRADED before it is considered FAILED. Failure drives "
                    + "morale decay; it never kills a colonist.");

    // --- Morale (server-authoritative) --------------------------------------

    public static final ConfigValue<Double> MORALE_BASE = SCHEMA.doubleRange(
            "moraleBase", 50.0D, 0.0D, 100.0D, true,
            "Morale baseline before any weighted term is applied.");

    public static final ConfigValue<Double> MORALE_WEIGHT_HOUSING = SCHEMA.doubleRange(
            "moraleWeightHousing", 20.0D, 0.0D, 100.0D, true,
            "Weight of the housing-comfort term in the morale sum.");

    public static final ConfigValue<Double> MORALE_WEIGHT_FOOD = SCHEMA.doubleRange(
            "moraleWeightFood", 20.0D, 0.0D, 100.0D, true,
            "Weight of the food-stock term in the morale sum.");

    public static final ConfigValue<Double> MORALE_WEIGHT_LIFE_SUPPORT = SCHEMA.doubleRange(
            "moraleWeightLifeSupport", 30.0D, 0.0D, 100.0D, true,
            "Weight of the life-support term in the morale sum.");

    public static final ConfigValue<Double> MORALE_WEIGHT_CROWDING = SCHEMA.doubleRange(
            "moraleWeightCrowding", 15.0D, 0.0D, 100.0D, true,
            "Weight of the overcrowding penalty in the morale sum.");

    public static final ConfigValue<Double> MORALE_WEIGHT_HAZARD = SCHEMA.doubleRange(
            "moraleWeightHazard", 10.0D, 0.0D, 100.0D, true,
            "Weight of the planet-hazard penalty in the morale sum. Only ever non-zero when Nerospace "
                    + "is installed and reports a hazardous planet.");

    public static final ConfigValue<Double> MORALE_CHANGE_RATE = SCHEMA.doubleRange(
            "moraleChangeRate", 2.0D, 0.01D, 100.0D, true,
            "Points morale moves toward its target per colony tick. Morale is never snapped.");

    public static final ConfigValue<Double> MORALE_WORK_STOP_THRESHOLD = SCHEMA.doubleRange(
            "moraleWorkStopThreshold", 20.0D, 0.0D, 100.0D, true,
            "Below this morale jobs halt and colonists idle. Colonists are never deleted.");

    public static final ConfigValue<Double> MORALE_MIN_MULTIPLIER = SCHEMA.doubleRange(
            "moraleMinMultiplier", 0.25D, 0.0D, 1.0D, true,
            "Output multiplier floor at zero morale. Production is a curve down to this, not a cliff.");

    public static final ConfigValue<Boolean> MORALE_BUILDING_BONUS = SCHEMA.bool(
            "moraleBuildingBonus", true, true,
            "Whether a colony's finished morale buildings (mod buildings a building morale file names, such as "
                    + "NeroDecor's Promenade) raise its morale target. false turns building morale off.");

    public static final ConfigValue<Integer> MORALE_BUILDING_BONUS_CAP = SCHEMA.intRange(
            "moraleBuildingBonusCap", 10, 0, 10, true,
            "The most morale points a colony's buildings may add to its morale target. Only the best morale "
                    + "building counts, never a sum. 0 adds nothing.");

    // --- Jobs and exports (server-authoritative) ----------------------------

    public static final ConfigValue<Integer> JOB_SLOTS_PER_COLONY = SCHEMA.intRange(
            "jobSlotsPerColony", 4, 0, 64, true,
            "Base number of simultaneously worked job slots per colony. Research raises it.");

    public static final ConfigValue<Double> JOB_BASE_RATE_MULTIPLIER = SCHEMA.doubleRange(
            "jobBaseRateMultiplier", 1.0D, 0.0D, 100.0D, true,
            "Global scalar on every job's production rate.");

    public static final ConfigValue<Integer> EXPORT_BUFFER_SLOTS = SCHEMA.intRange(
            "exportBufferSlots", 18, 1, 54, true,
            "Slots in the beacon's export buffer. Overflow blocks further export production rather "
                    + "than voiding items.");

    public static final ConfigValue<Double> EXPORT_VALUE_MULTIPLIER = SCHEMA.doubleRange(
            "exportValueMultiplier", 1.0D, 0.0D, 1000.0D, true,
            "Scalar on the credits paid when an export entry is sold from the datapack export table. "
                    + "With NeroEconomy installed, an item its Merchant Houses buy is priced at their "
                    + "live bid instead, and this multiplier does not apply to it.");

    public static final ConfigValue<Integer> EXPORT_PAYOUT_CHUNK = SCHEMA.intRange(
            "exportPayoutChunk", 1000, 1, 1_000_000, true,
            "With NeroEconomy installed, the largest single payout one export sale is split into. "
                    + "Keep it at or below NeroEconomy's siblingMaxSinglePayout (1000 by default); a "
                    + "larger value is halved automatically when NeroEconomy refuses it. A sale stops at "
                    + "the first refused payout and the unpaid goods stay in the buffer.");

    public static final ConfigValue<Boolean> EXPORT_AUTO_SALE = SCHEMA.bool(
            "exportAutoSale", true, true,
            "Whether a colony with a finished selling building (a mod building an export sales file names, such "
                    + "as NeroEconomy's Trading Post) sells its export buffer on its own, through the same sale "
                    + "as the beacon's Sell button. false turns it off; selling by hand still works.");

    public static final ConfigValue<Integer> EXPORT_AUTO_SALE_INTERVAL_CYCLES = SCHEMA.intRange(
            "exportAutoSaleIntervalCycles", 60, 1, 10000, true,
            "Colony cycles between a colony's automatic export sales. Each sale takes at most the selling "
                    + "building's items_per_sale.");

    public static final ConfigValue<Integer> STAGE_REWARD_CREDITS = SCHEMA.intRange(
            "stageRewardCredits", 0, 0, 1000, true,
            "A one-off credit reward paid to a colony's owner each time the colony reaches a new stage "
                    + "(Settled, Growing, Thriving, Metropolis). Needs NeroEconomy; paid from its Reserve "
                    + "under the colony's daily budget. 0 (the default) turns it off.");

    // --- Autonomous construction (server-authoritative) ---------------------

    public static final ConfigValue<Boolean> CONSTRUCTION_ENABLED = SCHEMA.bool(
            "constructionEnabled", true, true,
            "Whether colonies build their own structures from the datapack blueprints. false leaves "
                    + "every structure to the player; nothing else changes.");

    public static final ConfigValue<Integer> CONSTRUCTION_BLOCKS_PER_CYCLE = SCHEMA.intRange(
            "constructionBlocksPerCycle", 2, 0, 64, true,
            "Blocks a colony may place per colony tick while building. Deliberately small: a colony "
                    + "growing visibly over minutes reads as a colony, one that snaps into existence "
                    + "reads as a command block.");

    public static final ConfigValue<Double> CONSTRUCTION_UNSUPPLIED_FACTOR = SCHEMA.doubleRange(
            "constructionUnsuppliedFactor", 0.25D, 0.0D, 1.0D, true,
            "Build-rate multiplier while a structure's materials are NOT in colony storage - the "
                    + "colonists fabricate from scrap instead, for free but slowly. Put the materials "
                    + "in storage (or the beacon) and the same build runs at full speed. 0 means an "
                    + "unsupplied colony never builds at all.");

    public static final ConfigValue<Boolean> CONSTRUCTION_REQUIRES_COLONIST = SCHEMA.bool(
            "constructionRequiresColonist", true, true,
            "Whether a colony needs at least one living colonist to build. This is a roster check, "
                    + "not a proximity one: block placement is colony-tick logic and never depends on "
                    + "a colonist actually reaching the site.");

    public static final ConfigValue<Integer> MAX_AUTO_STRUCTURES = SCHEMA.intRange(
            "maxAutoStructures", 12, 0, 128, true,
            "Structures a Settled colony may build for itself; each stage after Settled adds the same "
                    + "again. Each blueprint also carries its own smaller cap.");

    public static final ConfigValue<Integer> BUILD_HEIGHT_ABOVE = SCHEMA.intRange(
            "buildHeightAbove", 32, 4, 128, true,
            "How many blocks above the Colony Beacon a colony may build. Where the world has a ceiling, as in the "
                    + "Nether, it is never more than 4.");

    public static final ConfigValue<Integer> BUILD_HEIGHT_BELOW = SCHEMA.intRange(
            "buildHeightBelow", 32, 4, 128, true,
            "How many blocks below the Colony Beacon a colony may build. Where the world has a ceiling, as in the "
                    + "Nether, it is never more than 4.");

    public static final ConfigValue<Integer> MAX_CONCURRENT_BUILDS = SCHEMA.intRange(
            "maxConcurrentBuilds", 3, 1, 8, true,
            "Buildings a colony may build at once. A colony keeps one site going per professional Builder, "
                    + "never fewer than one and never more than this. The next building in the queue starts "
                    + "only once every building already under way has been started.");

    // --- Outposts (server-authoritative) ------------------------------------

    public static final ConfigValue<Integer> OUTPOSTS_PER_COLONY = SCHEMA.intRange(
            "outpostsPerColony", 4, 0, 64, true,
            "How many outposts one colony may parent.");

    public static final ConfigValue<Integer> OUTPOST_CLAIM_RADIUS = SCHEMA.intRange(
            "outpostClaimRadius", 16, 4, 256, true,
            "Claim radius of an outpost beacon.");

    public static final ConfigValue<Integer> OUTPOST_COLONIST_CAP = SCHEMA.intRange(
            "outpostColonistCap", 2, 0, 64, true,
            "Colonists an outpost may hold.");

    public static final ConfigValue<Integer> OUTPOST_JOB_SLOTS = SCHEMA.intRange(
            "outpostJobSlots", 1, 0, 16, true,
            "Job slots an outpost may work.");

    public static final ConfigValue<Integer> OUTPOST_MAX_DISTANCE = SCHEMA.intRange(
            "outpostMaxDistance", 512, 16, 16384, true,
            "Maximum distance between an outpost and its parent colony, same dimension only.");

    // --- Privacy (server-authoritative except where noted) ------------------

    public static final ConfigValue<Boolean> ACCESS_LOG_ENABLED = SCHEMA.bool(
            "accessLogEnabled", false, true,
            "OFF by default. When on, a colony records {player UUID, action, timestamp} rows for "
                    + "administrative review - never chat, never IP, never coordinates. Rows expire "
                    + "after accessLogRetentionDays. See PRIVACY.md.");

    public static final ConfigValue<Integer> ACCESS_LOG_RETENTION_DAYS = SCHEMA.intRange(
            "accessLogRetentionDays", 7, 1, 365, true,
            "How long an access-log row is kept before the retention sweep deletes it.");

    public static final ConfigValue<String> ERASURE_OWNED_COLONY_POLICY = SCHEMA.string(
            "erasureOwnedColonyPolicy", "transfer_to_server", true,
            "What happens to colonies owned by a player who requests erasure: transfer_to_server "
                    + "(the colony keeps running, ownerless - a co-op server is not griefed) or "
                    + "dissolve (the colony record is deleted).");

    // --- Ecosystem integration (server-authoritative) -----------------------

    public static final ConfigValue<Boolean> GATE_WRITES_ENABLED = SCHEMA.bool(
            "gateWritesEnabled", true, true,
            "Whether founding a colony opens Core's first_colony progression gate. NeroColonies never "
                    + "REQUIRES a gate to be open; this only controls the write.");

    public static final ConfigValue<Boolean> THRESHOLD_EVENTS_ENABLED = SCHEMA.bool(
            "thresholdEventsEnabled", true, true,
            "Whether colony food/oxygen/morale threshold crossings are published on Core's event bus "
                    + "for other mods (e.g. NeroQuests objectives). Scope is a colony id, never a person.");

    public static final ConfigValue<Boolean> LINK_MODULE_ENABLED = SCHEMA.bool(
            "linkModuleEnabled", true, true,
            "Whether the NeroLink companion module is registered. Snapshots are per-player scoped and "
                    + "never enumerate other players.");

    // --- Living colony: stages, growth, breeding (server-authoritative) ----------

    public static final ConfigValue<Integer> STAGE_GROWING_POPULATION = SCHEMA.intRange(
            "stageGrowingPopulation", 6, 1, 1000, true,
            "Nerans a Settled colony needs (with stageGrowingStructures) to become Growing.");

    public static final ConfigValue<Integer> STAGE_GROWING_STRUCTURES = SCHEMA.intRange(
            "stageGrowingStructures", 6, 1, 1000, true,
            "Finished structures a Settled colony needs (with stageGrowingPopulation) to become Growing.");

    public static final ConfigValue<Integer> STAGE_THRIVING_POPULATION = SCHEMA.intRange(
            "stageThrivingPopulation", 16, 1, 1000, true,
            "Nerans needed to become Thriving (unlocks the extravagant buildings).");

    public static final ConfigValue<Integer> STAGE_THRIVING_STRUCTURES = SCHEMA.intRange(
            "stageThrivingStructures", 14, 1, 1000, true,
            "Finished structures needed to become Thriving.");

    public static final ConfigValue<Integer> STAGE_METROPOLIS_POPULATION = SCHEMA.intRange(
            "stageMetropolisPopulation", 32, 1, 1000, true,
            "Nerans needed to become a Metropolis (unlocks the showpieces).");

    public static final ConfigValue<Integer> STAGE_METROPOLIS_STRUCTURES = SCHEMA.intRange(
            "stageMetropolisStructures", 24, 1, 1000, true,
            "Finished structures needed to become a Metropolis.");

    public static final ConfigValue<Double> GROWTH_MAX_BUILD_MULTIPLIER = SCHEMA.doubleRange(
            "growthMaxBuildMultiplier", 3.0D, 1.0D, 20.0D, true,
            "Ceiling of the construction-speed curve. A new colony builds at 1x; a large one approaches "
                    + "this. See the Progression wiki page for the formula.");

    public static final ConfigValue<Integer> GROWTH_MAX_CLAIM_BONUS = SCHEMA.intRange(
            "growthMaxClaimBonus", 32, 0, 512, true,
            "Ceiling of the claim-radius bonus a colony earns as it grows, in blocks.");

    public static final ConfigValue<Boolean> BREEDING_ENABLED = SCHEMA.bool(
            "breedingEnabled", true, true,
            "Whether Growing colonies with spare food and beds have children. Arrivals continue either way.");

    public static final ConfigValue<Double> BREEDING_BASE_CHANCE = SCHEMA.doubleRange(
            "breedingBaseChance", 0.08D, 0.0D, 1.0D, true,
            "Base chance per colony cycle of a birth when conditions allow; scaled up by colony size.");

    public static final ConfigValue<Integer> BREEDING_SURPLUS_CYCLES = SCHEMA.intRange(
            "breedingSurplusCycles", 10, 1, 1000, true,
            "Cycles of food for the whole colony that must be in store before a birth is possible.");

    public static final ConfigValue<Integer> IMMIGRATION_INTERVAL_CYCLES = SCHEMA.intRange(
            "immigrationIntervalCycles", 6, 1, 1000, true,
            "Once a colony is Growing (and breeding is on), a newcomer arrives only every this many "
                    + "cycles, so free beds go mostly to children. 1 = an arrival every cycle, as before "
                    + "Growing.");

    public static final ConfigValue<Double> BREEDING_MORALE_FLOOR = SCHEMA.doubleRange(
            "breedingMoraleFloor", 50.0D, 0.0D, 100.0D, true,
            "Morale a colony needs before children are born.");

    public static final ConfigValue<Integer> CHILD_GROWTH_DAYS = SCHEMA.intRange(
            "childGrowthDays", 2, 0, 100, true,
            "In-game days a child Neran takes to grow up and pick a trade. 0 = grown at once.");

    // --- Living colony: buildings and land (server-authoritative) ----------------

    public static final ConfigValue<Integer> MAX_BLUEPRINT_FOOTPRINT = SCHEMA.intRange(
            "maxBlueprintFootprint", 32, 4, 48, true,
            "Largest footprint (either axis) the colony will build. Bigger blueprints are skipped.");

    public static final ConfigValue<Integer> MAX_BLUEPRINT_HEIGHT = SCHEMA.intRange(
            "maxBlueprintHeight", 40, 4, 64, true,
            "Tallest blueprint the colony will build. Taller ones are skipped.");

    public static final ConfigValue<Boolean> OWN_DESIGNS = SCHEMA.bool(
            "ownDesigns", true, true,
            "Whether owners and Chiefs can add their own buildings to the colony's catalogue with a Design Book. "
                    + "Buildings that already stand keep working when this is off.");

    public static final ConfigValue<Integer> DESIGNS_PER_COLONY = SCHEMA.intRange(
            "designsPerColony", 16, 1, 64, true,
            "Most own designs a colony can have.");

    public static final ConfigValue<Integer> DESIGN_MAX_SIZE = SCHEMA.intRange(
            "designMaxSize", 24, 5, 48, true,
            "Longest side of an own design, in blocks. maxBlueprintFootprint and maxBlueprintHeight count as well.");

    public static final ConfigValue<Boolean> LAND_CLEARING_ENABLED = SCHEMA.bool(
            "landClearingEnabled", true, true,
            "Whether Nerans clear natural blocks (tag nerocolonies:clearable) from a building site. "
                    + "Drops go to colony storage. Never touches nerocolonies:protected or other structures.");

    public static final ConfigValue<Boolean> FLUID_CLEARING_ENABLED = SCHEMA.bool(
            "fluidClearingEnabled", true, true,
            "Whether the colony takes water and lava away from its buildings: the footprint and one block "
                    + "round it, up to the building's height, inside the claim only. A site is cleared as it is "
                    + "built; finished buildings through the repair queue (needs selfRepairEnabled) and "
                    + "/nerocolonies colony clearfluids. A building whose blueprint places fluid keeps it, and "
                    + "fluid fed from past the margin or the claim is left. false turns all of it off.");

    public static final ConfigValue<Integer> MAX_CONCURRENT_PLANS = SCHEMA.intRange(
            "maxConcurrentPlans", 4, 0, 16, true,
            "How many hand-placed building plans a colony may have queued at once.");

    // --- Living colony: paths (server-authoritative) -------------------------------

    public static final ConfigValue<Boolean> PATHS_ENABLED = SCHEMA.bool(
            "pathsEnabled", true, true,
            "Whether colonies plan and lay paths from their buildings to the beacon (from the Settled "
                    + "stage, while nothing is under construction). false stops new path work; paths "
                    + "already laid stay.");

    public static final ConfigValue<Integer> PATH_CELLS_PER_CYCLE = SCHEMA.intRange(
            "pathCellsPerCycle", 4, 0, 32, true,
            "Path cells the colony lays per colony tick when no Builder laid one during that tick. "
                    + "0 leaves all path laying to the Builders.");

    public static final ConfigValue<Integer> PATH_SPEED_BONUS_PERCENT = SCHEMA.intRange(
            "pathSpeedBonusPercent", 20, 0, 50, true,
            "How much faster (percent) a Neran walks on a colony path inside its own claim. Never "
                    + "applies to players. 0 turns the bonus off.");

    // --- Streets, bridges and trams (since 2.0.0, server-authoritative) -------------

    public static final ConfigValue<Boolean> STREETS_ENABLED = SCHEMA.bool(
            "streetsEnabled", true, true,
            "Whether busy colony paths become wide streets with kerbs, lamps and signs. false stops new "
                    + "streets, drawn ones too; streets that stand or are planned stay.");

    public static final ConfigValue<Integer> BUSY_PATH_STEPS = SCHEMA.intRange(
            "busyPathSteps", 24, 4, 1000, true,
            "How many steps Nerans must take on a path cell (counted about a day back) before it is widened. "
                    + "Three times as many make it a full street.");

    public static final ConfigValue<Integer> STREET_BLOCKS_PER_CYCLE = SCHEMA.intRange(
            "streetBlocksPerCycle", 12, 0, 64, true,
            "Blocks of streets, bridges and tram lines the colony lays per colony tick when no Builder laid "
                    + "one during that tick. 0 leaves them all to the Builders.");

    public static final ConfigValue<Boolean> BRIDGES_ENABLED = SCHEMA.bool(
            "bridgesEnabled", true, true,
            "Whether colonies build bridges over water and gaps, and stairs up slopes, where a path needs them.");

    public static final ConfigValue<Integer> MAX_BRIDGE_LENGTH = SCHEMA.intRange(
            "maxBridgeLength", 24, 2, 48, true,
            "The longest bridge or stairway a colony builds, in blocks.");

    public static final ConfigValue<Boolean> HANDCARTS_ENABLED = SCHEMA.bool(
            "handcartsEnabled", true, true,
            "Whether Porters push a handcart and carry more per trip once the colony has streets.");

    public static final ConfigValue<Boolean> TRAMS_ENABLED = SCHEMA.bool(
            "tramsEnabled", true, true,
            "Whether colonies build tram lines and run a tram. false stops the cars and lets everybody off; "
                    + "track and stops stay.");

    // --- Living colony: walls, gates and the alarm bell (server-authoritative) ---------

    public static final ConfigValue<Boolean> WALLS_ENABLED = SCHEMA.bool(
            "wallsEnabled", true, true,
            "Whether colonies build and repair walls and answer the alarm bell. false leaves standing walls alone "
                    + "and their gates open.");

    public static final ConfigValue<Integer> WALL_BLOCKS_PER_CYCLE = SCHEMA.intRange(
            "wallBlocksPerCycle", 12, 0, 64, true,
            "How many wall blocks a colony lays or takes down per colony cycle when no Builder got to them.");

    public static final ConfigValue<Boolean> GATES_CLOSE = SCHEMA.bool(
            "gatesClose", true, true,
            "Whether colony gates shut at night and while the alarm bell rings.");

    public static final ConfigValue<Boolean> BELL_RINGS_BY_ITSELF = SCHEMA.bool(
            "bellRingsByItself", true, true,
            "Whether the alarm bell rings by itself when danger comes near. Members can always ring it by hand.");

    public static final ConfigValue<Integer> BELL_MOBS = SCHEMA.intRange(
            "bellMobs", 3, 1, 64, true,
            "How many hostile mobs near the colony's buildings make the alarm bell ring.");

    public static final ConfigValue<Integer> BELL_LONGEST_TICKS = SCHEMA.intRange(
            "bellLongestTicks", 6000, 600, 72000, true,
            "The longest an alarm may last, in ticks. After that the all clear comes by itself.");

    // --- Living colony: work sites (server-authoritative) ---------------------------

    public static final ConfigValue<Boolean> WORK_SITES_ENABLED = SCHEMA.bool(
            "workSitesEnabled", true, true,
            "Whether a Mine Head's quarry and a farm's field are work sites that belong to the building: "
                    + "saved, shared by everyone who works there, kept clear of other buildings and paths, "
                    + "and widened as the building is upgraded. false gives each Miner and Farmer its own "
                    + "pit or field for the session, as before 1.0.0; saved sites stay reserved.");

    public static final ConfigValue<Boolean> WORK_SITE_DRESSING = SCHEMA.bool(
            "workSiteDressing", true, true,
            "Whether a work site's workers fence it (leaving a way in) and put lights on its corner posts, "
                    + "using fences, lanterns or torches from colony storage, when they have nothing else to do.");

    // --- Neran work (server-authoritative) ---------------------------------------

    public static final ConfigValue<String> MINING_PATTERN = SCHEMA.string(
            "miningPattern", "shaft", true,
            "How a Miner digs the quarry footprint. shaft (the default) sinks a one-block shaft at the "
                    + "centre and cuts a short branch toward each side every 4 layers, never outside that "
                    + "square. pit digs the open pit with a spiral stair, 16 layers deep. Any other word is "
                    + "read as shaft.");

    public static final ConfigValue<Integer> MINING_DEPTH = SCHEMA.intRange(
            "miningDepth", 24, 4, 48, true,
            "How many layers a shaft mine goes down inside the quarry footprint. The open pit stays 16 "
                    + "layers deep and ignores this.");

    public static final ConfigValue<Boolean> MINE_LIGHTING = SCHEMA.bool(
            "mineLighting", true, true,
            "Whether a Miner places a torch from colony storage on a dark branch floor. false leaves the "
                    + "shaft unlit. Torches already placed stay. The open pit is lit by its corner posts "
                    + "instead (workSiteDressing).");

    public static final ConfigValue<Integer> JOB_WORK_RADIUS = SCHEMA.intRange(
            "jobWorkRadius", 0, 0, 32, true,
            "How far, in blocks, a Farmer looks for loose crops and a Forester looks for trees. 0 keeps "
                    + "each trade's own reach: a Farmer uses its profession radius, a Forester looks 20 "
                    + "blocks. Any other value is the reach both use. A single search never scans further "
                    + "than 12 blocks in one cube.");

    public static final ConfigValue<String> DISABLED_JOBS = SCHEMA.string(
            "disabledJobs", "", true,
            "Trades that stand at their post instead of working, as a comma-separated list of profession "
                    + "paths: miner, forester, farmer, builder, hauler, fisher, rancher, guard, porter, "
                    + "lamplighter, engineer, mason, miller, cook, toolsmith, researcher, quartermaster, "
                    + "medic, beastkeeper. Empty means every trade works. A namespace in front of a path "
                    + "is ignored.");

    public static final ConfigValue<Boolean> TOOL_WEAR = SCHEMA.bool(
            "toolWear", true, true,
            "Whether a Neran wears the tool it works with. A worn-out tool is taken from its hands and, "
                    + "when colony storage has another, replaced. false leaves tools undamaged.");

    public static final ConfigValue<Integer> UNTOOLED_WORK_PACE = SCHEMA.intRange(
            "untooledWorkPace", 3, 1, 8, true,
            "How many times slower a Neran works when its trade needs a tool and it has none. 1 works at "
                    + "full speed. The Neran still works, only less often, and still draws a tool from "
                    + "colony storage when one is stored.");

    public static final ConfigValue<Boolean> FORESTER_FELLS_LEAVES = SCHEMA.bool(
            "foresterFellsLeaves", false, true,
            "Whether a Forester breaks the natural leaves of a tree after its logs, up to 48 leaves. "
                    + "false leaves them to decay and drop on their own. Player-placed leaves are never "
                    + "broken.");

    public static final ConfigValue<Boolean> ANIMAL_PENS_ENABLED = SCHEMA.bool(
            "animalPensEnabled", true, true,
            "Whether a Beastkeeper's building gets an animal pen as a work site (with work sites on): a "
                    + "fenced square with one gate, 7, 9 or 11 blocks across by the building's level, into "
                    + "which its Beastkeepers herd the colony's cows, sheep, pigs and chickens (tag "
                    + "nerocolonies:penned) and where they breed them, up to 6, 10 or 14 of a kind. false keeps "
                    + "the old open-range breeding; recorded pens stay reserved.");

    public static final ConfigValue<Boolean> PEN_CULLING = SCHEMA.bool(
            "penCulling", true, true,
            "Whether a Beastkeeper culls one grown animal of a kind that is over its pen's cap, so the drops "
                    + "go to colony storage. Never a young or named animal, and never below two grown "
                    + "animals of a kind.");

    // --- Living colony: goods on foot (server-authoritative) ------------------------

    public static final ConfigValue<Boolean> CARRY_GOODS_ON_FOOT = SCHEMA.bool(
            "carryGoodsOnFoot", true, true,
            "Whether Miners, Farmers and Foresters carry what they gather and walk it to the nearest Storage "
                    + "Crate or Colony Depot (when their nine slots are full, at 32 items, or when they run "
                    + "out of work). false puts every drop straight into colony storage, as before 1.0.0. "
                    + "With no crate or depot standing, or none reachable, goods go straight to storage.");

    // --- Living colony: the 1.0.0 trades (server-authoritative) --------------------

    public static final ConfigValue<Boolean> LAMPLIGHTER_ENABLED = SCHEMA.bool(
            "lamplighterEnabled", true, true,
            "Whether Lamplighters set lights beside the colony's laid paths: a fence post with a lantern "
                    + "when storage holds both, else a torch, about every 8th path cell, never on the path "
                    + "and never on a building, plot or work site. false keeps them at their post; lights "
                    + "already set stay.");

    public static final ConfigValue<Boolean> PORTER_ENABLED = SCHEMA.bool(
            "porterEnabled", true, true,
            "Whether Porters pick up loose items lying in the claim (not in a pen, not within 4 blocks of a "
                    + "player, not dropped in the last 5 seconds) and carry them to the nearest Storage Crate "
                    + "or Colony Depot, and take loads of 16 or more off Miners, Farmers and Foresters. false "
                    + "keeps them at their post.");

    public static final ConfigValue<Boolean> SELF_REPAIR_ENABLED = SCHEMA.bool(
            "selfRepairEnabled", true, true,
            "Whether the colony maintains what it built: a survey finds blocks of its finished buildings that "
                    + "are gone (air, fire, a plant or a fluid where the blueprint has a block) and Builders and "
                    + "Masons put them back from colony storage; dug-up path cells are laid again, lights are "
                    + "set again and broken work-site fences are mended. A cell holding any other block is "
                    + "left alone. false turns all of it off.");

    public static final ConfigValue<Integer> REPAIR_SURVEY_BLOCKS_PER_CYCLE = SCHEMA.intRange(
            "repairSurveyBlocksPerCycle", 2048, 0, 65536, true,
            "Building cells the repair survey looks at per colony per colony tick (loaded chunks only). "
                    + "0 stops the survey.");

    // --- Wonders (server-authoritative, since 1.0.0) ----------------------------

    public static final ConfigValue<Boolean> WONDER_TERRAFORM_PAST_CLAIM = SCHEMA.bool(
            "wonderTerraformPastClaim", true, true,
            "Whether a terraforming wonder's overlay may spread past the colony's claim, up to the radius of "
                    + "its completed phase. false keeps it inside the claim. Either way it never enters another "
                    + "colony's claim or outpost, and it needs Nerospace.");

    public static final ConfigValue<Integer> WONDER_RING_STEP_PER_CYCLE = SCHEMA.intRange(
            "wonderRingStepPerCycle", 2, 0, 16, true,
            "Blocks a terraforming wonder's overlay spreads outward per colony tick, while the wonder's chunk "
                    + "is loaded. 0 stops it spreading (what has spread stays).");

    // --- Colony power (server-authoritative, since 1.0.0) --------------------------

    public static final ConfigValue<Boolean> COLONY_POWER_SHARING = SCHEMA.bool(
            "colonyPowerSharing", true, true,
            "Whether a colony shares the energy of its power sources (blocks a mod's tending file marks as one, "
                    + "in the colony's own finished buildings) with the energy-taking blocks of its other "
                    + "finished buildings and its oxygen generators, once a colony tick, without cable. Only "
                    + "loaded chunks inside the claim. false turns it off; nothing else changes.");

    public static final ConfigValue<Long> COLONY_POWER_PER_CYCLE = SCHEMA.longRange(
            "colonyPowerPerCycle", 200_000L, 0L, 100_000_000L, true,
            "The most energy one colony shares in one colony tick, over all its power sources. 0 stops "
                    + "sharing.");

    // --- Linked crates (server-authoritative, since 1.9.0) -----------------------

    public static final ConfigValue<Boolean> LINKED_CRATES = SCHEMA.bool(
            "linkedCrates", true, true,
            "Whether a colony counts and takes from other mods' crates (block tag nerocolonies:linked_crates) "
                    + "that touch one of its Storage Crates or Colony Depots, once its own storage runs out. "
                    + "false makes it use its own storage only.");

    // --- Tagged machines (server-authoritative, since 2.0.0) --------------------

    public static final ConfigValue<Boolean> PLAYER_MACHINES = SCHEMA.bool(
            "playerMachines", true, true,
            "Whether a colony looks after machines that players built inside the claim and put a Machine Tag on. "
                    + "false leaves every tag in place but moves nothing in or out of those machines.");

    public static final ConfigValue<Integer> MAX_TAGGED_MACHINES = SCHEMA.intRange(
            "maxTaggedMachines", 32, 1, 256, true,
            "The most machines players may tag in one colony. Lowering it takes no tag off.");

    // --- Living colony: defence and gratitude (server-authoritative) -------------

    public static final ConfigValue<Boolean> GUARDS_ATTACK_ENEMY_PLAYERS = SCHEMA.bool(
            "guardsAttackEnemyPlayers", true, true,
            "Whether guards and guardian animals attack players on the colony's Enemy list. Hostile "
                    + "mobs are always fair game.");

    public static final ConfigValue<Integer> GUARD_PURSUIT_MARGIN = SCHEMA.intRange(
            "guardPursuitMargin", 16, 0, 128, true,
            "How far beyond the claim edge guards will chase a target.");

    public static final ConfigValue<Integer> CACHE_STOCK_INTERVAL_CYCLES = SCHEMA.intRange(
            "cacheStockIntervalCycles", 36, 1, 10000, true,
            "Colony cycles between Gratitude Cache rolls by the Quartermaster.");

    public static final ConfigValue<Boolean> WORKER_DEBUG = SCHEMA.bool(
            "workerDebug", false, true,
            "Whether each Neran reports why it is or is not working: a line in the server log when the "
                    + "reason changes, and the same line after its name. /nerocolonies debug workers "
                    + "toggles this for the current session without editing the file. Off by default.");

    public static final ConfigValue<Boolean> NERAN_NAMES_ENABLED = SCHEMA.bool(
            "neranNamesEnabled", true, true,
            "Whether new Nerans get a generated display name from the language file's name pool.");

    // --- colony orders (2.0.0) ------------------------------------------------

    public static final ConfigValue<Boolean> COLONY_ORDERS = SCHEMA.bool(
            "colonyOrders", true, true,
            "Whether colonies make things to order. false stops all work on orders; goods waiting at a Pickup Counter "
                    + "can still be collected.");

    public static final ConfigValue<Integer> ORDERS_PER_COLONY = SCHEMA.intRange(
            "ordersPerColony", 16, 1, 64, true,
            "The most orders one colony may have at a time.");

    /** The most any server can allow for one order. */
    public static final int LARGEST_ORDER = 100_000;

    public static final ConfigValue<Integer> ORDER_MAX_COUNT = SCHEMA.intRange(
            "orderMaxCount", 1024, 1, LARGEST_ORDER, true,
            "The most items one order may ask for or keep in stock.");

    // --- the Deep Mine (2.0.0) -------------------------------------------------

    public static final ConfigValue<Boolean> DEEP_MINE = SCHEMA.bool(
            "deepMine", true, true,
            "Whether a colony with a Mine Head can dig a Deep Mine. false stops all digging in it and Miners use their "
                    + "quarries again; the lift keeps running.");

    public static final ConfigValue<Integer> DEEP_MINE_BLOCKS = SCHEMA.intRange(
            "deepMineBlocksPerCycle", 48, 1, 256, true,
            "The most blocks one Deep Mine digs in a colony cycle, all its Miners together.");

    public static final ConfigValue<Integer> DEEP_MINE_MAX_DEPTH = SCHEMA.intRange(
            "deepMineMaxDepth", 160, 16, 320, true,
            "The deepest level any Deep Mine may open, in blocks below the ground. A Mine Head allows 48, 96 or 160 by "
                    + "its level, never more than this.");

    // --- the School and master crafters (2.0.0) --------------------------------

    public static final ConfigValue<Boolean> SCHOOL = SCHEMA.bool(
            "school", true, true,
            "Whether Nerans have lessons, learn beside each other and become masters. false stops all of it; what they "
                    + "have learned is kept.");

    public static final ConfigValue<Integer> MASTERY_PRACTICE = SCHEMA.intRange(
            "masteryPracticePercent", 300, 100, 2000, true,
            "How much experience makes a master, in percent of what the highest level of its trade takes.");

    public static final ConfigValue<Integer> SIGNED_BONUS = SCHEMA.intRange(
            "signedBonusPercent", 25, 0, 200, true,
            "How much longer an item signed by a master lasts, in percent. Before Minecraft 1.20.5 anything above 0 is "
                    + "Unbreaking I instead. 0 leaves only the signature.");

    // --- visitors and the Inn (2.0.0) -------------------------------------------

    public static final ConfigValue<Boolean> VISITORS = SCHEMA.bool(
            "visitors", true, true,
            "Whether visitors come to a colony with an Inn. false sends the guests home and keeps the fame.");

    public static final ConfigValue<Integer> VISITOR_INTERVAL = SCHEMA.intRange(
            "visitorInterval", 12000, 600, 240000, true,
            "Ticks between two visitors for a colony nobody has heard of. The most famous one gets them three times as "
                    + "often. An Inn takes 3, 5 or 8 guests by its level.");

    public static final ConfigValue<Integer> VISITOR_DAILY_COINS = SCHEMA.intRange(
            "visitorDailyCoins", 200, 0, 100000, true,
            "The most coins all visitors of one colony leave in one day, paid to the owner through NeroEconomy or left "
                    + "as goods without it. 0 means visitors pay nothing.");

    public static final ConfigValue<Boolean> VISITORS_MOVE_IN = SCHEMA.bool(
            "visitorsMoveIn", true, true,
            "Whether a happy visitor may ask to stay for good. Each Inn also has its own switch.");

    // --- the colony tour (2.0.0) -------------------------------------------------

    public static final ConfigValue<Boolean> TOUR = SCHEMA.bool(
            "tour", true, true,
            "Whether players can be shown around a colony by a guide.");

    public static final ConfigValue<Boolean> TOUR_VISITORS = SCHEMA.bool(
            "tourVisitors", true, true,
            "Whether players who do not belong to a colony can take its tour too. They never see what needs attention. "
                    + "Enemies of the colony can never take it.");

    // --- trade lanes and expeditions (1.10.0) ---------------------------------

    public static final ConfigValue<Boolean> TRADE_LANES = SCHEMA.bool(
            "tradeLanes", true, true,
            "Whether sister colonies trade: Trade Docks load standing orders and carriers take them over. false stops "
                    + "new loads; goods already on their way still arrive.");

    public static final ConfigValue<Integer> TRADE_LANES_PER_COLONY = SCHEMA.intRange(
            "tradeLanesPerColony", 4, 1, 16, true,
            "The most trade lanes one colony may run. A Trade Dock allows 1, 2 or 4 by its level, never more than this.");

    public static final ConfigValue<Integer> CARAVAN_MAX_DISTANCE = SCHEMA.intRange(
            "caravanMaxDistance", 6000, 0, 100000, true,
            "The longest walk of a caravan between two colonies of one world, in blocks. 0 turns caravans off.");

    public static final ConfigValue<Double> CARAVAN_SPEED = SCHEMA.doubleRange(
            "caravanSpeed", 4.0D, 0.5D, 20.0D, true,
            "How fast a caravan walks, in blocks a second. Rain and thunder slow it down.");

    public static final ConfigValue<Boolean> EXPEDITIONS = SCHEMA.bool(
            "expeditions", true, true,
            "Whether a Trade Dock can send Nerans on expeditions. Those already away still come home.");

    public static final ConfigValue<Integer> EXPEDITION_LENGTH_PERCENT = SCHEMA.intRange(
            "expeditionLengthPercent", 100, 5, 1000, true,
            "How long expeditions take: 100 is half a day for foraging, three quarters for prospecting and a day for a "
                    + "survey.");

    public static final ConfigValue<Boolean> NERAN_JOBS = SCHEMA.bool(
            "neranJobs", true, true,
            "Whether buildings with a job (an expedition hall, a watch post, a bandstand and so on) do it. Each kind "
                    + "has its own setting below; this one turns all of them off.");

    public static final ConfigValue<Integer> JOB_MORALE_CAP = SCHEMA.intRange(
            "jobMoraleCap", 8, 0, 50, true,
            "The most morale points all jobs (music, tournaments, trophies) give a colony together.");

    public static final ConfigValue<Boolean> JOB_RELICS = SCHEMA.bool(
            "jobRelics", true, true, "Whether a building with the relics job sends Nerans out to find relics.");

    public static final ConfigValue<Boolean> RELIC_AUTO_TRIPS = SCHEMA.bool(
            "relicAutoTrips", true, true,
            "Whether such a building sends a small party by itself when there is plenty of food. Off means only when "
                    + "the owner or a Chief says so.");

    public static final ConfigValue<Boolean> JOB_WATCH = SCHEMA.bool(
            "jobWatch", true, true, "Whether a building with the watch job warns members before an event.");

    public static final ConfigValue<Boolean> JOB_NOTICES = SCHEMA.bool(
            "jobNotices", true, true, "Whether a building with the notices job asks for a few things each day.");

    public static final ConfigValue<Boolean> JOB_PATTERNS = SCHEMA.bool(
            "jobPatterns", true, true,
            "Whether a building with the patterns job lets colony orders craft what Pattern Cards in storage show.");

    public static final ConfigValue<Boolean> JOB_CHARTS = SCHEMA.bool(
            "jobCharts", true, true, "Whether a building with the charts job draws charts of the colony from paper.");

    public static final ConfigValue<Boolean> JOB_MUSIC = SCHEMA.bool(
            "jobMusic", true, true, "Whether a building with the music job gives concerts.");

    public static final ConfigValue<Boolean> JOB_DELIVERIES = SCHEMA.bool(
            "jobDeliveries", true, true,
            "Whether a building with the deliveries job sends goods to the faction the colony's owner chose.");

    public static final ConfigValue<Boolean> JOB_TROPHIES = SCHEMA.bool(
            "jobTrophies", true, true, "Whether a building with the trophies job lifts morale by the owner's trophies.");

    public static final ConfigValue<Boolean> JOB_GAMES = SCHEMA.bool(
            "jobGames", true, true, "Whether a building with the games job holds tournaments between Nerans.");

    public static final ConfigValue<Boolean> JOB_ROBOTS = SCHEMA.bool(
            "jobRobots", true, true, "Whether a building with the robots job mends damaged robots near it.");

    private NeroColoniesConfig() {
    }

    /**
     * Whether anonymous NeroColonies-only crash reporting is on (default true, opt-out). Read once at
     * bootstrap by {@code NeroColoniesTelemetry.init()}; changes take effect on restart.
     */
    public static boolean isTelemetryEnabled() {
        return TELEMETRY.get();
    }

    /** Divisor applied to cycle intervals when {@code debugFastGrowth} is on. */
    private static final int FAST_GROWTH_DIVISOR = 5;

    /** Multiplier applied to construction throughput when {@code debugFastGrowth} is on. */
    private static final int FAST_GROWTH_BUILD_FACTOR = 4;

    /** The colony cycle interval in ticks, compressed when {@code debugFastGrowth} is on. */
    public static int colonyTickInterval() {
        int interval = Math.max(1, COLONY_TICK_INTERVAL_TICKS.get());
        return DEBUG_FAST_GROWTH.get() ? Math.max(1, interval / FAST_GROWTH_DIVISOR) : interval;
    }

    /** The housing rescan interval in ticks, compressed when {@code debugFastGrowth} is on. */
    public static int housingScanInterval() {
        int interval = Math.max(1, HOUSING_SCAN_INTERVAL_TICKS.get());
        return DEBUG_FAST_GROWTH.get() ? Math.max(1, interval / FAST_GROWTH_DIVISOR) : interval;
    }

    /** Blocks placed per supplied construction cycle, multiplied when {@code debugFastGrowth} is on. */
    public static int constructionBlocksPerCycle() {
        int blocks = Math.max(0, CONSTRUCTION_BLOCKS_PER_CYCLE.get());
        return DEBUG_FAST_GROWTH.get() ? blocks * FAST_GROWTH_BUILD_FACTOR : blocks;
    }

    /** True when the erasure policy is to dissolve owned colonies rather than transfer them. */
    public static boolean erasureDissolves() {
        return "dissolve".equalsIgnoreCase(ERASURE_OWNED_COLONY_POLICY.get());
    }

    /** Whether Miners dig a shaft and branches. Any pattern other than {@code pit} is a shaft. */
    public static boolean shaftMining() {
        String pattern = MINING_PATTERN.get();
        return pattern == null || !"pit".equalsIgnoreCase(pattern.trim());
    }

    /** Shaft depth, clamped to the range the mine plan accepts. */
    public static int miningDepth() {
        return za.co.neroland.nerocolonies.entity.ai.profession.MinePlan.clampDepth(MINING_DEPTH.get());
    }

    /** Registers the schema with Core's ConfigManager. Called once from common init. */
    public static void init() {
        ConfigManager.register(SCHEMA);
    }
}
