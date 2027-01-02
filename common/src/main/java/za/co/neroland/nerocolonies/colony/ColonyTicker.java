package za.co.neroland.nerocolonies.colony;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;

import za.co.neroland.nerolandcore.event.ThresholdEvents;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.link.ColonyLinkEvents;
import za.co.neroland.nerocolonies.network.ColonySync;
import za.co.neroland.nerocolonies.progression.ColonyGates;

/**
 * The colony tick: one place where a colony's whole cycle happens, and one budget that bounds it.
 *
 * <h2>Where the tick comes from</h2>
 *
 * <p>The colony beacon's block entity drives this, once per game tick. That is deliberate rather
 * than a server-tick event, and it gives three things for free: the tick exists exactly while the
 * beacon's chunk is loaded (which is the catch-up design's whole premise), it needs no per-loader
 * event wiring at all, and a colony whose beacon has been destroyed simply stops without anything
 * having to notice.
 *
 * <h2>Staggering and the budget</h2>
 *
 * <p>A colony's cycle runs every {@code colonyTickIntervalTicks}, offset by its own id's hash, so
 * two hundred colonies never land on the same game tick. On top of that, {@link Budget} caps the
 * total colony work done in any one game tick at {@code colonyTickBudgetMs}: a colony that is due
 * when the budget is spent stays due and runs on a later tick. Deferrals are counted and reported
 * periodically as one line, never per colony — a throttle message that itself spams the log is
 * worse than the throttling it reports.
 *
 * <h2>Order of operations, and why it is this order</h2>
 *
 * <ol>
 *   <li><b>Life support</b> — the colony's physical situation, before anything reacts to it.</li>
 *   <li><b>Food</b> — intake from the beacon's supply slots, then the cycle's consumption.</li>
 *   <li><b>Population</b> — growth is gated on the two above, so it sees this cycle's truth.</li>
 *   <li><b>Jobs</b> — production, budgeted centrally (the seam is here; the work arrives with the
 *       job stations).</li>
 *   <li><b>Morale</b> — last, because it is a reaction to everything above.</li>
 *   <li><b>Threshold events</b> — published only on an actual crossing, scoped to the colony id.</li>
 * </ol>
 *
 * <h2>Privacy (POPIA/GDPR)</h2>
 *
 * <p>The threshold events published here carry a colony id as their scope and <b>never a player</b>.
 * That is not incidental: Core's event bus is a broadcast surface that any mod can subscribe to, and
 * a colony id identifies a place, not a person. Log lines from this class are counts only.
 */
public final class ColonyTicker {

    /** Core threshold channel: the colony's stored rations. */
    public static final Identifier CHANNEL_FOOD_STOCK =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "food_stock");

    /** Core threshold channel: whether life support is holding (1) or failed (0). */
    public static final Identifier CHANNEL_OXYGEN =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "oxygen");

    /** Core threshold channel: the colony's morale, 0..100. */
    public static final Identifier CHANNEL_MORALE =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "morale");

    /**
     * Core threshold channel: how many structures the colony has built for itself. Fired on each
     * completion, with the new total as the value — a NeroQuests objective can key off
     * "the colony has built its third structure" with no coupling to this mod at all.
     */
    public static final Identifier CHANNEL_STRUCTURES =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "structures");

    /**
     * Core threshold channel: the colony's population. Fired when the roster crosses one of
     * {@link #POPULATION_RUNGS} in either direction, with the new population as the value and the
     * rung as the threshold. A "world log" quest can key off "a colony passed twenty-five Nerans".
     */
    public static final Identifier CHANNEL_POPULATION =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "population");

    /** The population sizes worth a crossing on {@link #CHANNEL_POPULATION}. */
    static final long[] POPULATION_RUNGS = {10L, 25L, 50L};

    /** Morale level whose crossing is worth publishing — the work-stop threshold is the interesting one. */
    private static final long MORALE_THRESHOLD_FALLBACK = 20L;

    /** Ticks between throttle reports. Long on purpose: this is a diagnostic, not an alarm. */
    private static final long THROTTLE_REPORT_INTERVAL = 6_000L;

    private ColonyTicker() {
    }

    // --- per-colony state ---------------------------------------------------

    /**
     * One colony's ticking state. Owned by its beacon's block entity, so it lives exactly as long as
     * the beacon is loaded and never needs saving — a reloaded beacon catches up from
     * {@code Colony.lastTick} instead, which is the persisted truth.
     */
    public static final class State {

        private final HousingScan.State housing = new HousingScan.State();

        private final Construction.State construction = new Construction.State();

        private boolean caughtUp;
        private boolean due;

        private boolean lastLifeSupportOk = true;
        private boolean lastStarving;
        private boolean lastWorkStopped;
        private int lastPopulation = -1;
        private LifeSupport.State lastLifeState = LifeSupport.State.OK;
        private boolean lastExportsFull;

        /** The construction loop's state, for the beacon to expose to its GUI. */
        public Construction.State construction() {
            return this.construction;
        }

        /** The housing sweep state, for the beacon to expose to its GUI. */
        public HousingScan.State housing() {
            return this.housing;
        }

        /** Forces a fresh catch-up, housing cycle and site search (used when the claim changes). */
        public void invalidate() {
            this.caughtUp = false;
            this.housing.restart();
            this.construction.restart();
        }
    }

    // --- the tick -----------------------------------------------------------

    /**
     * Advances one colony by one game tick. Almost every call does the housing sweep's countdown and
     * nothing else.
     *
     * @param supply the beacon's food supply slots
     * @return the colony record, updated if anything happened this tick
     */
    public static Colony tick(ServerLevel level, Colony colony, State state, Container supply) {
        za.co.neroland.nerocolonies.colony.machines.MachineLabels.tick(level, colony);
        za.co.neroland.nerocolonies.colony.duty.Duties.everyTick(level, colony);
        // Until the first sweep after a load closes, the colony is what its saved record says it
        // is. Without this seed every cycle before the sweep finished saw zero housing and shed
        // every Neran above the founder floor on each chunk reload.
        state.housing.seed(colony.housingCapacity());

        // The housing sweep runs on its own cadence. Its block-reading slices share the colony tick
        // budget; a slice the budget cannot afford stays due and runs on the next tick with room.
        long now = level.getGameTime();
        if (!state.housing.sliceDue()) {
            HousingScan.tick(level, colony, state.housing);
        } else if (Budget.claim(now)) {
            long sliceStarted = System.nanoTime();
            HousingScan.tick(level, colony, state.housing);
            Budget.spend(System.nanoTime() - sliceStarted);
        }

        if (!state.caughtUp) {
            state.caughtUp = true;
            Colony rejoined = ColonyCatchUp.apply(level, colony, state.housing.comfortRatio(),
                    state.housing.capacity());
            // Catch-up is a resumption, not a change: seeding the "last seen" values from it means a
            // colony that reloads already starving does not announce that it has just started.
            remember(level, state, rejoined);
            return rejoined;
        }

        long gameTime = level.getGameTime();
        int interval = NeroColoniesConfig.colonyTickInterval();
        // Stagger by the colony's own id, so N colonies never share a game tick.
        long offset = Math.floorMod(colony.colonyId().hashCode(), interval);
        if (Math.floorMod(gameTime, interval) == offset) {
            state.due = true;
        }
        if (!state.due) {
            return colony;
        }
        if (!Budget.claim(gameTime)) {
            return colony; // still due; it will run as soon as a tick has room
        }
        state.due = false;

        long started = System.nanoTime();
        Colony updated = runCycle(level, colony, state, supply);
        Budget.spend(System.nanoTime() - started);
        return updated;
    }

    /** One colony cycle. See the class notes for why the steps are in this order. */
    private static Colony runCycle(ServerLevel level, Colony colony, State state, Container supply) {
        // Pick up a /reload cheaply: the common case is one reference comparison.
        ColonyDefinitions.refreshIfReloaded(level.getServer());

        // 0. Once per content load (first cycle after start, first after a /reload): forget buildings whose
        //    blueprint is gone, typically a removed mod's buildings (1.0.0). Cheap otherwise: one map lookup.
        try {
            if (ColonyOrphans.sweep(level, colony)) {
                state.housing.requestRescan();
            }
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Forgetting removed buildings failed this cycle; the colony tick continued.", e);
        }

        int interval = NeroColoniesConfig.colonyTickInterval();
        Colony updated = colony;

        // 1. Life support.
        updated = LifeSupport.tick(level, updated, interval);

        // 2. Food: what arrived, then what was eaten. The supply slots first, then whatever colony
        //    storage holds, up to a comfortable buffer.
        updated = FoodSupply.intake(supply, updated);
        updated = FoodSupply.intakeFromStorage(level.getServer(), updated);
        updated = FoodSupply.consume(updated, 1, 1.0D);

        // 3. Births first, once the colony is Growing and has food and a bed to spare: a child gets
        //    first call on a free bed.
        ColonyStage stage = ColonyProgress.stage(level.getServer(), updated);
        Colony beforeBirth = updated;
        updated = Population.breed(level, updated, stage, state.housing.capacity(), state.housing.committed());

        // 3b. Then the roster: departures if housing was lost, homes, and (when no child was born
        //     this cycle and a newcomer is due) one arrival.
        boolean arrivals = updated == beforeBirth && Population.arrivalDue(level, stage);
        updated = Population.tick(level, updated, state.housing.capacity(), state.housing.homes(),
                state.housing.committed(), arrivals);
        if (state.housing.committed() && updated.housingCapacity() != state.housing.capacity()) {
            updated = updated.withHousingCapacity(state.housing.capacity());
        }

        // 3c. Trades and workplaces, before the job board so stations can claim their tradespeople.
        if (state.housing.committed()) {
            Professions.assign(level, updated);
        }

        // 4. Jobs. Job stations run their recipes on the COLONY tick so throughput is budgeted in one
        //    place rather than per block entity.
        updated = tickJobs(level, updated, interval);

        // 4b. Autonomous construction, after jobs so builders are drawn from the colonists production
        //     did not need. This is the loop that makes a colony build itself: founders arrive with
        //     the beacon, they put up housing, the housing brings more colonists.
        tickConstruction(level, state, updated);

        // 4b-wonder. Wonders (1.0.0): announce a newly completed phase, spread a terraform overlay a little.
        //           Never loads a chunk; a failure never stops the cycle.
        try {
            Wonders.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony wonder upkeep failed this cycle; the colony tick continued.", e);
        }

        // 4b'. Paths, while nothing is under construction: route one building to the beacon, and lay
        //      the cells no Builder laid. Like construction, a world failure never stops the cycle.
        try {
            PathWork.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony path work failed this cycle; the colony tick continued.", e);
        }

        // 4b''. Self-maintenance (1.0.0): survey the buildings for damage, check laid paths and lights.
        //       Nerans do the repairs; the cycle only finds them. Never in the gallery sandbox.
        try {
            ColonyRepairs.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony repair survey failed this cycle; the colony tick continued.", e);
        }

        // 4b-tags. Tagged machines (2.0.0): a tag whose machine was broken or changed goes.
        try {
            za.co.neroland.nerocolonies.colony.machines.TaggedMachines.upkeep(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Tagged machine upkeep failed this cycle; the colony tick continued.", e);
        }

        // 4b'''. Machine tending (1.0.0): the cycle's fallback for tended machines no Engineer has tended
        //        within the window. Only loaded chunks, never loads one; a failure never stops the cycle.
        try {
            MachineTending.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony machine tending failed this cycle; the colony tick continued.", e);
        }

        // 4b''''. Colony power (1.0.0): share the power sources' energy with the colony's own energy-taking
        //         blocks and its oxygen generators. Loaded chunks only; it only adds power and gates nothing.
        try {
            ColonyPower.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony power sharing failed this cycle; the colony tick continued.", e);
        }

        // 4b-sale. Export sales (1.0.0): a colony with a finished selling building sells part of its export
        //          buffer every few cycles, through the beacon's own sale. Never in the sandbox.
        try {
            ExportAutoSale.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony export sale failed this cycle; the colony tick continued.", e);
        }

        // 4b-iii. Trade lanes and expeditions (1.10.0): take in what arrived, load and send what is ordered.
        try {
            za.co.neroland.nerocolonies.colony.trade.TradeCycle.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony trade failed this cycle; the colony tick continued.", e);
        }

        // 4b-iv. Orders (2.0.0): plan them again from what is in stock, and do what no Neran got to.
        try {
            za.co.neroland.nerocolonies.colony.orders.OrderCycle.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony orders failed this cycle; the colony tick continued.", e);
        }

        // 4b-v. Jobs of buildings (2.0.0): do what no Neran got to.
        try {
            za.co.neroland.nerocolonies.colony.duty.Duties.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] The colony's jobs failed this cycle; the colony tick continued.", e);
        }

        // 4b-vi. Streets, bridges and trams (2.0.0): what wants widening, and the blocks no Neran laid.
        try {
            za.co.neroland.nerocolonies.colony.streets.Streets.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony streets failed this cycle; the colony tick continued.", e);
        }

        // 4b-vii. The Deep Mine (2.0.0): dig what no Miner got to.
        try {
            za.co.neroland.nerocolonies.colony.mine.MineCycle.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] The Deep Mine failed this cycle; the colony tick continued.", e);
        }

        // 4b-viii. The School (2.0.0): who is called to class, who learns beside whom, who is a master now.
        try {
            za.co.neroland.nerocolonies.colony.school.SchoolCycle.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] The School failed this cycle; the colony tick continued.", e);
        }

        // 4b-ix. Walls and gates (2.0.0): repairs, gates where a way is cut off, and the blocks no Neran laid.
        try {
            za.co.neroland.nerocolonies.colony.walls.Walls.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony walls failed this cycle; the colony tick continued.", e);
        }

        // 4b-x. Visitors (2.0.0): who comes, what they did while nobody looked, who goes home.
        try {
            za.co.neroland.nerocolonies.colony.visitors.VisitorCycle.tick(level, updated);
        } catch (RuntimeException e) {
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] The Inn failed this cycle; the colony tick continued.", e);
        }

        // 4c. The colony tick's half of every trade: gathered goods, tools, meals, the cache, guardians.
        updated = Professions.produce(level, updated);

        // 4d. Growth stage, which only ever goes up.
        ColonyProgress.tick(level, updated);
        ColonyLinkEvents.needsCheck(level, updated);

        // 5. Morale, reacting to everything above.
        updated = Morale.apply(level, updated, state.housing.comfortRatio(), state.housing.capacity(), 1);

        // 5b. NeroColonies' own soft progression gate, written for other mods to read. Never read
        //     here, and never a requirement for anything.
        ColonyGates.tick(level, updated);

        // 6. Threshold events and companion-client events, on crossings only. The two "first time
        //    it was fine" record gates for the owner sit with them: same signals, personal audience.
        publishCrossings(state, updated);
        recordFirsts(level, updated);
        publishLinkEvents(level, state, updated);
        remember(level, state, updated);

        return updated.withLastTick(level.getGameTime());
    }

    /**
     * Job-station production.
     *
     * <p>Stations register themselves with {@link JobBoard} and the board runs them all from here, so
     * a colony's whole production cost is inside the one budget rather than spread across N
     * block-entity tickers.
     *
     * <p>Work stopping is checked twice on purpose. Here it is the <b>fast exit</b>: a demoralised
     * colony does no production work at all, not even the bookkeeping. Inside {@link JobBoard} it is
     * checked again when allocating job slots, so a station's own state still updates to say why it
     * is idle — a player who opens a station wants to be told "morale is too low", not left looking
     * at a silent machine.
     */
    private static Colony tickJobs(ServerLevel level, Colony colony, int elapsedTicks) {
        if (Morale.workStopped(colony)) {
            // Work stops. Colonists idle; nothing is destroyed and nobody is removed.
            return JobBoard.tick(level, colony, 0);
        }
        return JobBoard.tick(level, colony, elapsedTicks);
    }

    /**
     * Advances the colony's own building work and reacts to a finished structure.
     *
     * <p>Construction changes no colony field, so nothing is returned: what a new structure changes
     * is the <em>world</em>, and the housing sweep is what turns that into capacity. Restarting the
     * sweep here is why a finished habitat raises capacity within a few seconds rather than at the
     * next scheduled rescan ten minutes later — which is the difference between the loop feeling
     * alive and feeling broken.
     */
    private static void tickConstruction(ServerLevel level, State state, Colony colony) {
        Identifier completed;
        try {
            completed = Construction.tick(level, colony, state.construction);
        } catch (RuntimeException e) {
            // Placement touches the world; a failure there must not take the colony tick with it.
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] Colony construction failed this cycle; the colony tick continued.",
                    e);
            return;
        }
        if (completed == null) {
            return;
        }
        // A new structure is new geometry: rescan now (or right after the sweep under way) rather
        // than at the next scheduled sweep.
        state.housing.requestRescan();
        ColonyBuildings.invalidate(colony.colonyId());
        publishStructure(level, colony, completed);
    }

    /** Threshold crossing plus one owner-scoped companion event for a completed structure. */
    private static void publishStructure(ServerLevel level, Colony colony, Identifier blueprint) {
        int built = Construction.structuresBuilt(level.getServer(), colony.colonyId());
        if (NeroColoniesConfig.THRESHOLD_EVENTS_ENABLED.get()) {
            try {
                ThresholdEvents.fire(NeroColoniesCommon.MOD_ID, new ThresholdEvents.ThresholdCrossing(
                        CHANNEL_STRUCTURES, colony.colonyId().toString(), built, 0L, true));
            } catch (RuntimeException | LinkageError e) {
                NeroColoniesCommon.LOGGER.warn(
                        "[NeroColonies] A threshold-event subscriber failed; the colony tick continued.",
                        e);
            }
        }
        ColonyLinkEvents.structureCompleted(colony, blueprint, built);
        if (level.getServer() != null) {
            // The beacon's Colony tab names the structure being built, and that name comes from the
            // per-player snapshot rather than a 16-bit data slot. Push a fresh one so a player
            // watching the screen sees the next structure's name, not the finished one's.
            ColonySync.refresh(level.getServer(), colony.colonyId());
        }
    }

    // --- threshold events ---------------------------------------------------

    /**
     * Publishes a Core threshold crossing for each of the three colony signals that changed state.
     * Crossings only — a colony that has been starving for an hour publishes nothing further, which
     * is what makes these usable as NeroQuests objective triggers.
     */
    private static void publishCrossings(State state, Colony colony) {
        if (!NeroColoniesConfig.THRESHOLD_EVENTS_ENABLED.get()) {
            return;
        }
        String scope = colony.colonyId().toString(); // a place, never a person
        try {
            boolean starving = FoodSupply.starving(colony);
            if (starving != state.lastStarving) {
                ThresholdEvents.fire(NeroColoniesCommon.MOD_ID, new ThresholdEvents.ThresholdCrossing(
                        CHANNEL_FOOD_STOCK, scope, colony.foodStock(), 0L, !starving));
            }
            if (colony.lifeSupportOk() != state.lastLifeSupportOk) {
                ThresholdEvents.fire(NeroColoniesCommon.MOD_ID, new ThresholdEvents.ThresholdCrossing(
                        CHANNEL_OXYGEN, scope, colony.lifeSupportOk() ? 1L : 0L, 1L,
                        colony.lifeSupportOk()));
            }
            boolean stopped = Morale.workStopped(colony);
            if (stopped != state.lastWorkStopped) {
                long threshold = Math.round(NeroColoniesConfig.MORALE_WORK_STOP_THRESHOLD.get());
                ThresholdEvents.fire(NeroColoniesCommon.MOD_ID, new ThresholdEvents.ThresholdCrossing(
                        CHANNEL_MORALE, scope, Math.round(colony.morale()),
                        threshold == 0 ? MORALE_THRESHOLD_FALLBACK : threshold, !stopped));
            }
            int population = colony.population();
            if (state.lastPopulation >= 0 && population != state.lastPopulation) {
                for (long rung : POPULATION_RUNGS) {
                    boolean was = state.lastPopulation >= rung;
                    boolean now = population >= rung;
                    if (was != now) {
                        ThresholdEvents.fire(NeroColoniesCommon.MOD_ID, new ThresholdEvents.ThresholdCrossing(
                                CHANNEL_POPULATION, scope, population, rung, now));
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            // A subscriber that throws must not take the colony tick with it.
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] A threshold-event subscriber failed; the colony tick continued.", e);
        }
    }

    /**
     * The owner's "first time it was fine" record gates: life support holding, food in store with
     * nobody starving, and the population reaching 25 and 50. Written once each (the {@code isOpen} check inside {@code record} makes
     * the usual cycle one lookup per gate), online or offline, never for the gallery sandbox.
     */
    private static void recordFirsts(ServerLevel level, Colony colony) {
        if (!colony.hasOwner() || level.getServer() == null) {
            return;
        }
        if (colony.lifeSupportOk()) {
            ColonyGates.recordForOwner(level.getServer(), colony, ColonyGates.LIFE_SUPPORT_ONLINE);
        }
        if (colony.foodStock() > 0 && !FoodSupply.starving(colony)) {
            ColonyGates.recordForOwner(level.getServer(), colony, ColonyGates.FOOD_SECURE);
        }
        if (colony.population() >= ColonyGates.POPULATION_25_SIZE) {
            ColonyGates.recordForOwner(level.getServer(), colony, ColonyGates.POPULATION_25);
        }
        if (colony.population() >= ColonyGates.POPULATION_50_SIZE) {
            ColonyGates.recordForOwner(level.getServer(), colony, ColonyGates.POPULATION_50);
        }
    }

    /**
     * Publishes the same four crossings to a companion client, owner-scoped.
     *
     * <p>Separate from {@link #publishCrossings} on purpose: Core's threshold bus and the NeroLink
     * bridge are different audiences with different switches ({@code thresholdEventsEnabled} versus
     * {@code linkModuleEnabled}) and different privacy rules — a threshold crossing is scoped to a
     * colony id and read by any mod, while a link event goes to one person's sessions and may
     * therefore say rather more.
     */
    private static void publishLinkEvents(ServerLevel level, State state, Colony colony) {
        try {
            LifeSupport.State lifeState = LifeSupport.stateOf(colony);
            if (lifeState != state.lastLifeState) {
                ColonyLinkEvents.lifeSupportChanged(level, colony, lifeState);
            }
            boolean starving = FoodSupply.starving(colony);
            if (starving != state.lastStarving) {
                ColonyLinkEvents.foodChanged(level, colony, starving);
            }
            boolean stopped = Morale.workStopped(colony);
            if (stopped != state.lastWorkStopped) {
                ColonyLinkEvents.workStopChanged(level, colony, stopped);
            }
            boolean full = exportsFull(level, colony);
            if (full != state.lastExportsFull) {
                ColonyLinkEvents.exportBufferChanged(level, colony, full);
            }
        } catch (RuntimeException | LinkageError e) {
            // A companion bridge that throws must not take the colony tick with it.
            NeroColoniesCommon.LOGGER.warn(
                    "[NeroColonies] A NeroLink publisher failed; the colony tick continued.", e);
        }
    }

    private static boolean exportsFull(ServerLevel level, Colony colony) {
        return level.getServer() != null && ExportBuffer.isFull(level.getServer(), colony.colonyId());
    }

    private static void remember(ServerLevel level, State state, Colony colony) {
        state.lastLifeSupportOk = colony.lifeSupportOk();
        state.lastStarving = FoodSupply.starving(colony);
        state.lastWorkStopped = Morale.workStopped(colony);
        state.lastPopulation = colony.population();
        state.lastLifeState = LifeSupport.stateOf(colony);
        state.lastExportsFull = exportsFull(level, colony);
    }

    // --- the per-game-tick budget -------------------------------------------

    /**
     * The server-wide colony-processing budget for one game tick.
     *
     * <p>Static because the budget is a property of the <em>server tick</em>, not of any one colony:
     * the whole point is that a hundred colonies coming due together cannot between them blow the
     * tick. Server-thread only, like everything else in this package, so nothing here is
     * synchronised.
     */
    private static final class Budget {

        private static long tick = Long.MIN_VALUE;
        private static long spentNanos;
        private static long deferrals;
        private static long lastReportTick;

        private Budget() {
        }

        /** Whether a colony may run its cycle on this game tick. Counts a deferral when it may not. */
        static boolean claim(long gameTime) {
            if (gameTime != tick) {
                tick = gameTime;
                spentNanos = 0L;
                report(gameTime);
            }
            long budgetNanos = NeroColoniesConfig.COLONY_TICK_BUDGET_MS.get() * 1_000_000L;
            if (spentNanos >= budgetNanos) {
                deferrals++;
                return false;
            }
            return true;
        }

        static void spend(long nanos) {
            spentNanos += Math.max(0L, nanos);
        }

        /** One aggregate line, at most every {@value #THROTTLE_REPORT_INTERVAL} ticks. */
        private static void report(long gameTime) {
            if (deferrals <= 0 || gameTime - lastReportTick < THROTTLE_REPORT_INTERVAL) {
                return;
            }
            lastReportTick = gameTime;
            NeroColoniesCommon.LOGGER.debug(
                    "[NeroColonies] Colony processing deferred {} time(s) since the last report "
                            + "(colonyTickBudgetMs = {}). Colonies still ticked, just later.",
                    deferrals, NeroColoniesConfig.COLONY_TICK_BUDGET_MS.get());
            deferrals = 0L;
        }
    }
}
