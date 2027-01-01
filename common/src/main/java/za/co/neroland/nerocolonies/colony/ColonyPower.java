package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.energy.NeroEnergyStorage;
import za.co.neroland.nerolandcore.platform.EnergyLookup;

import za.co.neroland.nerocolonies.block.entity.OxygenGeneratorBlockEntity;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachine;
import za.co.neroland.nerocolonies.colony.machines.TaggedMachines;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.content.ColonyDefinitions;
import za.co.neroland.nerocolonies.content.PowerRules;
import za.co.neroland.nerocolonies.content.TendingDefinition;
import za.co.neroland.nerocolonies.content.TendingRules;

/**
 * <b>Colony power sharing</b>, the world side (since 1.0.0): which cells of a colony's finished buildings are
 * power sources and which take energy, the guard every access goes through, and the once-a-cycle share. The
 * arithmetic, the fair split and simulate-then-commit are in {@link PowerRules}.
 *
 * <h2>Sources</h2>
 *
 * <p>Every cell a finished building's own blueprint placed with a block that building's tending file marks as a
 * power source ({@link TendingDefinition.Power}).
 *
 * <h2>Consumers</h2>
 *
 * <ul>
 *   <li>Every cell of the colony's <em>other</em> finished buildings (those whose tending file shares no power)
 *       whose blueprint block keeps a block entity, at most {@link PowerRules#MAX_CONSUMERS}, when that block takes
 *       energy through one of its faces right now. This covers tended machines and planetary life-support
 *       buildings alike.</li>
 *   <li>The colony's oxygen generators, which file themselves with {@link LifeSupport} whether or not they run.
 *       They are the one kind of block a player places that sharing touches, because the colony already relies on
 *       them for life support.</li>
 * </ul>
 *
 * <h2>The guard</h2>
 *
 * <p>Every access checks again: this colony's building (or tracked generator), the colony's dimension, a loaded
 * chunk (checked before the block is read: sharing never loads a chunk), inside the claim, still the expected
 * block, and Neroland Core energy on a face ({@link EnergyLookup}, which also adapts standard Forge Energy on
 * NeoForge and Forge). Energy goes in and out only through faces the block offers. Never in the gallery sandbox.
 *
 * <h2>Memory</h2>
 *
 * <p>Nothing is saved. A cache of the cells (rebuilt with the building list) and, per source, what it shared last
 * cycle and how many consumers that reached, for {@code /nerocolonies colony info}. Session memory, nothing
 * player-shaped, cleared when the colony is forgotten and when the server stops. Sharing only adds energy: it never
 * gates life support or anything else.
 */
public final class ColonyPower {

    /** One power source: where it is, its rule, and the building it belongs to. */
    public record Source(BlockPos pos, TendingDefinition.Machine rule, ColonyConstruction.Structure structure) {
    }

    /** One consumer cell of a building: where it is and the block its blueprint placed there. */
    public record Consumer(BlockPos pos, Identifier block) {
    }

    /** What a source did last cycle, for the colony info command: its block, never its position. */
    public record Report(Identifier block, long shared, int consumers, boolean empty) {
    }

    private record Cached(List<ColonyBuildings.Placed> source, List<Source> sources, List<Consumer> consumers) {
    }

    private static final Map<UUID, Cached> CELLS = new HashMap<>();
    private static final Map<UUID, List<Report>> LAST = new HashMap<>();

    /** A fixed face order, so the face a block is reached through is the same every time. */
    private static final Direction[] FACES = {Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH,
            Direction.WEST, Direction.EAST};

    private ColonyPower() {
    }

    // --- finding cells --------------------------------------------------------------------

    private static Cached cells(ServerLevel level, Colony colony) {
        List<ColonyBuildings.Placed> placed = ColonyBuildings.placed(level, colony);
        Cached cached = CELLS.get(colony.colonyId());
        if (cached != null && cached.source() == placed) {
            return cached;
        }
        List<Source> sources = new ArrayList<>();
        List<Consumer> consumers = new ArrayList<>();
        for (ColonyBuildings.Placed building : placed) {
            ColonyConstruction.Structure structure = building.structure();
            Blueprint look = building.blueprint();
            TendingDefinition file = ColonyDefinitions.tendingFor(structure.blueprint()).orElse(null);
            if (file != null && TendingRules.sharesPower(file)) {
                for (TendingDefinition.Machine rule : file.machines()) {
                    if (!rule.powerSource()) {
                        continue;
                    }
                    for (BlockPos cell : look.cellsOf(rule.block())) {
                        sources.add(new Source(structure.origin().offset(look.rotate(cell, structure.rotation())),
                                rule, structure));
                    }
                }
                continue; // a power building is never a consumer: power houses do not feed each other
            }
            for (BlockPos cell : look.buildOrder()) {
                if (consumers.size() >= PowerRules.MAX_CONSUMERS) {
                    break;
                }
                BlockState state = look.stateAt(cell.getX(), cell.getY(), cell.getZ());
                if (state == null || !(state.getBlock() instanceof EntityBlock)) {
                    continue;
                }
                consumers.add(new Consumer(structure.origin().offset(look.rotate(cell, structure.rotation())),
                        BuiltInRegistries.BLOCK.getKey(state.getBlock())));
            }
        }
        Cached fresh = new Cached(placed, List.copyOf(sources), List.copyOf(consumers));
        CELLS.put(colony.colonyId(), fresh);
        return fresh;
    }

    /** Every power source of the colony's finished buildings. Cached with the building list. */
    public static List<Source> sourcesOf(ServerLevel level, Colony colony) {
        if (!ColonyDefinitions.anyTending()) {
            return List.of();
        }
        return cells(level, colony).sources();
    }

    // --- the guard ------------------------------------------------------------------------

    /** Whether the block at a loaded position is {@code expected}. */
    private static boolean blockIs(ServerLevel level, BlockPos pos, Identifier expected) {
        return expected.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()));
    }

    /**
     * The energy view of a block through the first face (in a fixed order) that passes {@code wanted}, else the
     * first face that has a view at all, else null. The caller has already checked the chunk is loaded.
     */
    @Nullable
    private static NeroEnergyStorage view(ServerLevel level, BlockPos pos, boolean extract) {
        NeroEnergyStorage any = null;
        for (Direction face : FACES) {
            NeroEnergyStorage found = EnergyLookup.INSTANCE.find(level, pos, face);
            if (found == null) {
                continue;
            }
            if (extract ? found.extract(1L, true) > 0 : found.insert(1L, true) > 0) {
                return found;
            }
            if (any == null) {
                any = found;
            }
        }
        return any;
    }

    /**
     * The guard for a cell this colony's building placed: its energy view when every check passes, else null.
     * Never loads a chunk: the loaded check comes before anything reads the block.
     */
    @Nullable
    static NeroEnergyStorage resolve(ServerLevel level, Colony colony, BlockPos pos, Identifier expected,
            boolean extract) {
        boolean sameDimension = level.dimension().equals(colony.dimension());
        boolean loaded = sameDimension && level.isLoaded(pos);
        boolean inClaim = loaded && colony.contains(pos);
        boolean isExpected = inClaim && blockIs(level, pos, expected);
        NeroEnergyStorage found = isExpected ? view(level, pos, extract) : null;
        return PowerRules.access(true, sameDimension, loaded, inClaim, isExpected, found != null)
                == PowerRules.Access.OK ? found : null;
    }

    /** Whether a loaded block takes or gives energy at all (since 1.14.0): what makes it worth a Machine Tag. */
    public static boolean hasEnergy(ServerLevel level, BlockPos pos) {
        return view(level, pos, false) != null;
    }

    /** The guard for a generator the colony tracks for life support. */
    @Nullable
    private static NeroEnergyStorage resolveGenerator(ServerLevel level, Colony colony, BlockPos pos) {
        boolean sameDimension = level.dimension().equals(colony.dimension());
        boolean loaded = sameDimension && level.isLoaded(pos);
        boolean inClaim = loaded && colony.contains(pos);
        boolean isGenerator = inClaim && level.getBlockEntity(pos) instanceof OxygenGeneratorBlockEntity generator
                && !generator.isRemoved();
        NeroEnergyStorage found = isGenerator ? view(level, pos, false) : null;
        return PowerRules.access(true, sameDimension, loaded, inClaim, isGenerator, found != null)
                == PowerRules.Access.OK ? found : null;
    }

    // --- the cycle ------------------------------------------------------------------------

    /**
     * The colony cycle's share: draws from every reachable power source up to its share, gives the energy to every
     * reachable consumer that wants it, within the server's cap. Unloaded chunks are skipped, never loaded. Never
     * in the gallery sandbox, and nothing at all with sharing off.
     */
    public static void tick(ServerLevel level, Colony colony) {
        UUID colonyId = colony.colonyId();
        MinecraftServer server = level.getServer();
        if (!NeroColoniesConfig.COLONY_POWER_SHARING.get() || ColonyLife.isSandbox(server, colonyId)) {
            LAST.remove(colonyId);
            return;
        }
        List<Source> sources = sourcesOf(level, colony);
        if (sources.isEmpty()) {
            LAST.remove(colonyId);
            return;
        }
        List<Source> reached = new ArrayList<>();
        List<NeroEnergyStorage> sourceViews = new ArrayList<>();
        List<Report> reports = new ArrayList<>();
        Set<Long> taken = new HashSet<>();
        for (Source source : sources) {
            NeroEnergyStorage found = resolve(level, colony, source.pos(), source.rule().block(), true);
            if (found != null && taken.add(source.pos().asLong())) {
                reached.add(source);
                sourceViews.add(found);
            }
        }
        List<NeroEnergyStorage> consumerViews = new ArrayList<>();
        for (Consumer consumer : cells(level, colony).consumers()) {
            if (!taken.add(consumer.pos().asLong())) {
                continue;
            }
            NeroEnergyStorage found = resolve(level, colony, consumer.pos(), consumer.block(), false);
            if (found != null) {
                consumerViews.add(found);
            }
        }
        for (TaggedMachine tag : TaggedMachines.active(server, colonyId)) {
            if (consumerViews.size() >= PowerRules.MAX_CONSUMERS) {
                break;
            }
            if (!tag.power() || !taken.add(tag.pos().asLong())) {
                continue;
            }
            NeroEnergyStorage found = resolve(level, colony, tag.pos(), tag.block(), false);
            if (found != null) {
                consumerViews.add(found);
            }
        }
        for (BlockPos generator : LifeSupport.generatorsSighted(colonyId, level.getGameTime())) {
            if (consumerViews.size() >= PowerRules.MAX_CONSUMERS) {
                break;
            }
            if (!taken.add(generator.asLong())) {
                continue;
            }
            NeroEnergyStorage found = resolveGenerator(level, colony, generator);
            if (found != null) {
                consumerViews.add(found);
            }
        }
        long[] shares = new long[reached.size()];
        for (int i = 0; i < shares.length; i++) {
            shares[i] = reached.get(i).rule().share();
        }
        PowerRules.Outcome outcome = PowerRules.share(sourceViews, shares, consumerViews,
                Math.max(0L, NeroColoniesConfig.COLONY_POWER_PER_CYCLE.get()));
        int consumers = outcome.consumersReached();
        for (int i = 0; i < reached.size(); i++) {
            Source source = reached.get(i);
            long shared = outcome.perSource()[i];
            boolean empty = sourceViews.get(i).getAmount() <= 0;
            reports.add(new Report(source.rule().block(), shared, shared > 0 ? consumers : 0, empty));
        }
        LAST.put(colonyId, List.copyOf(reports));
        if (outcome.stranded() > 0) {
            // Counts only: no position, no colony name, nothing player-shaped.
            za.co.neroland.nerocolonies.NeroColoniesCommon.LOGGER.debug(
                    "[NeroColonies] Colony power sharing could not return {} energy to its sources this cycle.",
                    outcome.stranded());
        }
    }

    /** How much energy the colony's power sources could give right now (since 1.13.0, for orders). */
    public static long available(ServerLevel level, Colony colony) {
        long sum = 0L;
        for (Source source : sourcesOf(level, colony)) {
            NeroEnergyStorage view = resolve(level, colony, source.pos(), source.rule().block(), true);
            sum += view == null ? 0L : Math.max(0L, view.extract(view.getAmount(), true));
        }
        return sum;
    }

    /** Draws {@code amount} of energy from the colony's power sources, all of it or none (since 1.13.0). */
    public static boolean draw(ServerLevel level, Colony colony, long amount) {
        if (available(level, colony) < amount) {
            return false;
        }
        long left = amount;
        for (Source source : sourcesOf(level, colony)) {
            NeroEnergyStorage view = left <= 0L ? null
                    : resolve(level, colony, source.pos(), source.rule().block(), true);
            left -= view == null ? 0L : view.extract(left, false);
        }
        return true;
    }

    /** What each reachable power source shared last cycle (empty before the first cycle or with none). */
    public static List<Report> lastCycle(UUID colonyId) {
        List<Report> reports = LAST.get(colonyId);
        return reports == null ? List.of() : reports;
    }

    // --- lifecycle ------------------------------------------------------------------------

    /** Forgets a colony's power memory (the colony was dissolved or forgotten). */
    public static void forget(UUID colonyId) {
        CELLS.remove(colonyId);
        LAST.remove(colonyId);
        LifeSupport.forgetSightings(colonyId);
    }

    /** Clears all power memory. Called when the server stops. */
    public static void clearCaches() {
        CELLS.clear();
        LAST.clear();
    }
}
