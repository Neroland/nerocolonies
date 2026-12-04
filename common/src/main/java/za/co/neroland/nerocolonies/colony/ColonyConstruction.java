package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.content.Blueprint;
import za.co.neroland.nerocolonies.data.LenientCodecs;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;

/**
 * The durable half of colony construction: what each colony is building, where, how far along, what
 * it has finished, and what its owner or Chiefs have asked for.
 *
 * <p>A side store because {@link Colony} is at the sixteen-field codec ceiling. Keyed by colony id
 * and nothing else.
 *
 * <ul>
 *   <li><b>The active build</b> — blueprint, minimum corner, rotation, cursor, credit, supplied,
 *       and whether it is an upgrade of a standing structure.</li>
 *   <li><b>Structures</b> — every finished building: blueprint, corner, rotation, level. This is
 *       what makes upgrades, land-clearing protection, building anchors (where Nerans eat, meet and
 *       work) and the link module's building list possible. A building whose later levels are
 *       bigger also carries its <b>plot</b>, the ground set aside for them.</li>
 *   <li><b>Plans</b> — buildings placed by hand with the Colony Planner. They jump the autonomous
 *       queue, oldest first.</li>
 * </ul>
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. A plan does not record who placed it.
 */
public final class ColonyConstruction extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":construction";

    public static final Identifier ID =
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "construction");

    public static final SavedDataType<ColonyConstruction> TYPE =
            SavedDataCompat.type(ID, ColonyConstruction::new, codec());

    /** Hard cap on finished structures remembered per colony (a bound on stored data). */
    public static final int MAX_STRUCTURES = 512;

    /** Hard cap on queued hand-placed plans per colony. */
    public static final int MAX_PLANS = 16;

    private final Map<UUID, Plan> byColony = new LinkedHashMap<>();

    public ColonyConstruction() {
    }

    public static ColonyConstruction get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), TYPE, ColonyConstruction::new, NAME);
    }

    // --- access -------------------------------------------------------------

    /** The colony's plan, created on first use. */
    public Plan plan(UUID colonyId) {
        return this.byColony.computeIfAbsent(colonyId, key -> new Plan());
    }

    /** The colony's plan if it has one, without creating it. */
    @Nullable
    public Plan peek(@Nullable UUID colonyId) {
        return colonyId == null ? null : this.byColony.get(colonyId);
    }

    public void forget(UUID colonyId) {
        if (this.byColony.remove(colonyId) != null) {
            this.setDirty();
        }
    }

    public int size() {
        return this.byColony.size();
    }

    /** Drops plans for colonies not in {@code liveColonies}. */
    public int retainOnly(Set<UUID> liveColonies) {
        int before = this.byColony.size();
        this.byColony.keySet().removeIf(id -> !liveColonies.contains(id));
        int dropped = before - this.byColony.size();
        if (dropped > 0) {
            this.setDirty();
        }
        return dropped;
    }

    public void touch() {
        this.setDirty();
    }

    // --- records ------------------------------------------------------------

    /**
     * A rectangle of ground in world axes (already turned): its minimum corner and its size on X and Z.
     * The corner's Y is the base of the building it belongs to.
     */
    public record PlotRect(BlockPos origin, int sizeX, int sizeZ) {

        static final Codec<PlotRect> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BlockPos.CODEC.fieldOf("origin").forGetter(PlotRect::origin),
                Codec.INT.fieldOf("size_x").forGetter(PlotRect::sizeX),
                Codec.INT.fieldOf("size_z").forGetter(PlotRect::sizeZ)
        ).apply(instance, PlotRect::new));

        public PlotRect {
            origin = origin.immutable();
            sizeX = Math.max(1, sizeX);
            sizeZ = Math.max(1, sizeZ);
        }

        /** Whether the column at {@code (x, z)} lies inside the rectangle widened by {@code margin}. */
        public boolean containsColumn(int x, int z, int margin) {
            return x >= this.origin.getX() - margin && x < this.origin.getX() + this.sizeX + margin
                    && z >= this.origin.getZ() - margin && z < this.origin.getZ() + this.sizeZ + margin;
        }
    }

    /**
     * A finished building. {@code style} is the building style it was built in (absent for the standard
     * look), so the colony keeps reading the layout that is actually standing after its style changes.
     * {@code plot} is the ground set aside for its bigger levels (absent when it has none, and in saves
     * from before plots existed).
     */
    public record Structure(Identifier blueprint, BlockPos origin, Rotation rotation, int level,
            Optional<Identifier> style, Optional<PlotRect> plot) {

        static final Codec<Structure> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("blueprint").forGetter(Structure::blueprint),
                BlockPos.CODEC.fieldOf("origin").forGetter(Structure::origin),
                Rotation.CODEC.optionalFieldOf("rotation", Rotation.NONE).forGetter(Structure::rotation),
                Codec.INT.optionalFieldOf("level", 1).forGetter(Structure::level),
                Identifier.CODEC.optionalFieldOf("style").forGetter(Structure::style),
                PlotRect.CODEC.optionalFieldOf("plot").forGetter(Structure::plot)
        ).apply(instance, Structure::new));

        public Structure {
            origin = origin.immutable();
            rotation = rotation == null ? Rotation.NONE : rotation;
            level = Math.max(1, level);
            style = style == null ? Optional.empty() : style;
            plot = plot == null ? Optional.empty() : plot;
        }

        /** A building with no plot. */
        public Structure(Identifier blueprint, BlockPos origin, Rotation rotation, int level,
                Optional<Identifier> style) {
            this(blueprint, origin, rotation, level, style, Optional.empty());
        }

        /** A building in the standard look. */
        public Structure(Identifier blueprint, BlockPos origin, Rotation rotation, int level) {
            this(blueprint, origin, rotation, level, Optional.empty(), Optional.empty());
        }

        /** The style id, or {@code null} for the standard look. */
        @Nullable
        public Identifier styleOrNull() {
            return this.style.orElse(null);
        }

        /** The plot, or {@code null} when the building has none. */
        @Nullable
        public PlotRect plotOrNull() {
            return this.plot.orElse(null);
        }

        /** The same building with {@code newPlot} set aside for it. */
        public Structure withPlot(@Nullable PlotRect newPlot) {
            return new Structure(this.blueprint, this.origin, this.rotation, this.level, this.style,
                    Optional.ofNullable(newPlot));
        }

        /**
         * The ground the building occupies for spacing: its plot when it has one, otherwise the
         * {@code width × depth} (already turned) footprint at its corner.
         */
        public PlotRect area(int width, int depth) {
            return this.plot.orElseGet(() -> new PlotRect(this.origin, width, depth));
        }
    }

    /** A building placed by hand, waiting its turn. */
    public record Planned(Identifier blueprint, BlockPos origin, Rotation rotation) {

        static final Codec<Planned> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("blueprint").forGetter(Planned::blueprint),
                BlockPos.CODEC.fieldOf("origin").forGetter(Planned::origin),
                Rotation.CODEC.optionalFieldOf("rotation", Rotation.NONE).forGetter(Planned::rotation)
        ).apply(instance, Planned::new));

        public Planned {
            origin = origin.immutable();
            rotation = rotation == null ? Rotation.NONE : rotation;
        }
    }

    // --- one colony's plan --------------------------------------------------

    public static final class Plan {

        private final Map<Identifier, Integer> built = new LinkedHashMap<>();
        private final List<Structure> structures = new ArrayList<>();
        private final List<Planned> queue = new ArrayList<>();

        @Nullable
        private Identifier active;

        @Nullable
        private BlockPos origin;

        private Rotation rotation = Rotation.NONE;

        /** The style the active build is being built in, or null for the standard look. */
        @Nullable
        private Identifier activeStyle;

        /** The plot the active build stands in, or null when it has none. */
        @Nullable
        private PlotRect activePlot;
        private int cursor;
        private int total;
        private double credit;
        private boolean supplied;

        /** Index into {@link #structures} of the building being upgraded, or -1. */
        private int upgrading = -1;

        public int builtCount(Identifier blueprint) {
            return this.built.getOrDefault(blueprint, 0);
        }

        /**
         * How many of this building stand, counting the ones since upgraded to a later level of its chain
         * (an upgrade replaces the building's record, so the first level's own count drops). This is what a
         * blueprint's {@code max} is measured against.
         */
        public int builtCountWithUpgrades(Blueprint blueprint, Map<Identifier, Blueprint> all) {
            int count = builtCount(blueprint.id());
            Set<Identifier> seen = new HashSet<>();
            seen.add(blueprint.id());
            Identifier next = blueprint.upgradeTo().orElse(null);
            for (int levels = 1; next != null && levels < Plots.MAX_CHAIN && seen.add(next); levels++) {
                count += builtCount(next);
                Blueprint upgraded = all.get(next);
                next = upgraded == null ? null : upgraded.upgradeTo().orElse(null);
            }
            return count;
        }

        public int totalBuilt() {
            int sum = 0;
            for (int count : this.built.values()) {
                sum += count;
            }
            return sum;
        }

        @Nullable
        public Identifier active() {
            return this.active;
        }

        @Nullable
        public BlockPos origin() {
            return this.origin;
        }

        /** The style the active build is being built in, or {@code null} for the standard look. */
        @Nullable
        public Identifier activeStyle() {
            return this.activeStyle;
        }

        public Rotation rotation() {
            return this.rotation;
        }

        /** The plot the active build stands in, or {@code null} when it has none. */
        @Nullable
        public PlotRect activePlot() {
            return this.activePlot;
        }

        public int cursor() {
            return this.cursor;
        }

        public int total() {
            return this.total;
        }

        public double credit() {
            return this.credit;
        }

        public boolean supplied() {
            return this.supplied;
        }

        /** Whether the active build replaces a standing structure (an upgrade). */
        public boolean isUpgrade() {
            return this.upgrading >= 0;
        }

        /** The structure being upgraded, or null. */
        @Nullable
        public Structure upgradeTarget() {
            return this.upgrading >= 0 && this.upgrading < this.structures.size()
                    ? this.structures.get(this.upgrading) : null;
        }

        public int progressPercent() {
            if (this.active == null || this.total <= 0) {
                return 0;
            }
            return (int) Math.clamp(this.cursor * 100L / this.total, 0L, 100L);
        }

        /** Every finished structure, oldest first. */
        public List<Structure> structures() {
            return List.copyOf(this.structures);
        }

        /** Hand-placed plans waiting their turn, oldest first. */
        public List<Planned> queue() {
            return List.copyOf(this.queue);
        }

        // --- mutation (construction and planner only) -----------------------

        void begin(Identifier blueprint, @Nullable Identifier style, BlockPos corner, Rotation turn, int cells,
                @Nullable PlotRect plot) {
            this.active = blueprint;
            this.activeStyle = style;
            this.activePlot = plot;
            this.origin = corner.immutable();
            this.rotation = turn == null ? Rotation.NONE : turn;
            this.cursor = 0;
            this.total = Math.max(0, cells);
            this.supplied = false;
            this.upgrading = -1;
        }

        /**
         * Starts upgrading structure {@code structureIndex} to {@code blueprint}, whose minimum corner is
         * {@code corner} (the same corner for a same-size level; inside the plot for a bigger one). The
         * building keeps its style, facing and plot.
         */
        void beginUpgrade(int structureIndex, Identifier blueprint, BlockPos corner, int cells) {
            Structure target = this.structures.get(structureIndex);
            // An upgrade keeps the building's own style, whatever the colony builds in now.
            begin(blueprint, target.styleOrNull(), corner, target.rotation(), cells, target.plotOrNull());
            this.upgrading = structureIndex;
        }

        /** Sets aside a plot for a standing structure (one built before its bigger levels existed). */
        void setPlot(int structureIndex, PlotRect plot) {
            if (structureIndex >= 0 && structureIndex < this.structures.size()) {
                this.structures.set(structureIndex, this.structures.get(structureIndex).withPlot(plot));
            }
        }

        /**
         * Records the active build as finished. An upgrade replaces its structure's entry (same
         * corner, next level); a new build appends one.
         */
        void complete(int level) {
            if (this.active != null && this.origin != null) {
                this.built.merge(this.active, 1, Integer::sum);
                Structure done = new Structure(this.active, this.origin, this.rotation, level,
                        Optional.ofNullable(this.activeStyle), Optional.ofNullable(this.activePlot));
                if (this.upgrading >= 0 && this.upgrading < this.structures.size()) {
                    Structure old = this.structures.get(this.upgrading);
                    this.built.computeIfPresent(old.blueprint(), (k, v) -> v > 1 ? v - 1 : null);
                    this.structures.set(this.upgrading, done);
                } else if (this.structures.size() < MAX_STRUCTURES) {
                    this.structures.add(done);
                }
            }
            abandon();
        }

        void abandon() {
            this.active = null;
            this.activeStyle = null;
            this.activePlot = null;
            this.origin = null;
            this.rotation = Rotation.NONE;
            this.cursor = 0;
            this.total = 0;
            this.supplied = false;
            this.upgrading = -1;
        }

        void advanceCursor(int cells) {
            this.cursor = Math.clamp(this.cursor + cells, 0, Math.max(0, this.total));
        }

        void addCredit(double blocks, double cap) {
            this.credit = Math.clamp(this.credit + Math.max(0.0D, blocks), 0.0D, Math.max(0.0D, cap));
        }

        void spendCredit(double blocks) {
            this.credit = Math.max(0.0D, this.credit - Math.max(0.0D, blocks));
        }

        void markSupplied() {
            this.supplied = true;
        }

        /** Adds a hand-placed plan. Returns false when the queue is full. */
        public boolean enqueue(Planned planned) {
            if (this.queue.size() >= MAX_PLANS) {
                return false;
            }
            this.queue.add(planned);
            return true;
        }

        /** Removes and returns the oldest plan, or null. */
        @Nullable
        Planned pollPlanned() {
            return this.queue.isEmpty() ? null : this.queue.remove(0);
        }

        /** Removes a plan by index; returns whether one was removed. */
        public boolean cancelPlanned(int index) {
            if (index < 0 || index >= this.queue.size()) {
                return false;
            }
            this.queue.remove(index);
            return true;
        }

        /** Registers a structure built outside the build loop (the gallery, a migration). */
        public void recordStructure(Structure structure) {
            if (this.structures.size() < MAX_STRUCTURES) {
                this.structures.add(structure);
                this.built.merge(structure.blueprint(), 1, Integer::sum);
            }
        }

        /**
         * Forgets every record naming an orphaned blueprint (since 0.18.0; see {@link OrphanRules}): its
         * finished buildings (and their tally), its build under way, its hand-placed plans. Blocks in the world
         * are not touched. Idempotent.
         *
         * @return the verdict applied, or {@code null} when nothing changed
         */
        @Nullable
        OrphanRules.Verdict forgetOrphans(java.util.function.Predicate<Identifier> orphan) {
            List<Identifier> structureIds = new ArrayList<>(this.structures.size());
            for (Structure structure : this.structures) {
                structureIds.add(structure.blueprint());
            }
            List<Identifier> queuedIds = new ArrayList<>(this.queue.size());
            for (Planned planned : this.queue) {
                queuedIds.add(planned.blueprint());
            }
            OrphanRules.Verdict verdict = OrphanRules.plan(structureIds, this.active, this.upgrading, queuedIds,
                    this.built.keySet(), orphan);
            if (!verdict.changes(this.structures.size(), this.queue.size())) {
                return null;
            }
            List<Structure> keptStructures = new ArrayList<>(verdict.keepStructures().size());
            for (int index : verdict.keepStructures()) {
                keptStructures.add(this.structures.get(index));
            }
            List<Planned> keptQueue = new ArrayList<>(verdict.keepQueued().size());
            for (int index : verdict.keepQueued()) {
                keptQueue.add(this.queue.get(index));
            }
            this.structures.clear();
            this.structures.addAll(keptStructures);
            this.queue.clear();
            this.queue.addAll(keptQueue);
            this.built.keySet().removeIf(orphan);
            if (verdict.abandonActive()) {
                abandon();
            } else if (this.active != null) {
                this.upgrading = verdict.upgrading();
            }
            return verdict;
        }

        boolean isEmpty() {
            return this.active == null && this.built.isEmpty() && this.credit <= 0.0D
                    && this.structures.isEmpty() && this.queue.isEmpty();
        }
    }

    // --- persistence --------------------------------------------------------

    record Tally(Identifier blueprint, int count) {

        static final Codec<Tally> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("blueprint").forGetter(Tally::blueprint),
                Codec.INT.optionalFieldOf("count", 0).forGetter(Tally::count)
        ).apply(instance, Tally::new));
    }

    /** One colony's plan as saved. Fourteen fields; DFU allows sixteen in one group. */
    record Row(UUID colony, List<Tally> built, Optional<Identifier> active,
            Optional<BlockPos> origin, int cursor, int total, double credit, boolean supplied,
            Rotation rotation, int upgrading, List<Structure> structures, List<Planned> queue,
            Optional<Identifier> activeStyle, Optional<PlotRect> activePlot) {

        static final Codec<Row> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Row::colony),
                LenientCodecs.list(Tally.CODEC, "build tally").optionalFieldOf("built", List.of())
                        .forGetter(Row::built),
                Identifier.CODEC.optionalFieldOf("active").forGetter(Row::active),
                BlockPos.CODEC.optionalFieldOf("origin").forGetter(Row::origin),
                Codec.INT.optionalFieldOf("cursor", 0).forGetter(Row::cursor),
                Codec.INT.optionalFieldOf("total", 0).forGetter(Row::total),
                Codec.DOUBLE.optionalFieldOf("credit", 0.0D).forGetter(Row::credit),
                Codec.BOOL.optionalFieldOf("supplied", false).forGetter(Row::supplied),
                Rotation.CODEC.optionalFieldOf("rotation", Rotation.NONE).forGetter(Row::rotation),
                Codec.INT.optionalFieldOf("upgrading", -1).forGetter(Row::upgrading),
                LenientCodecs.list(Structure.CODEC, "structure").optionalFieldOf("structures", List.of())
                        .forGetter(Row::structures),
                LenientCodecs.list(Planned.CODEC, "planned build").optionalFieldOf("queue", List.of())
                        .forGetter(Row::queue),
                Identifier.CODEC.optionalFieldOf("active_style").forGetter(Row::activeStyle),
                PlotRect.CODEC.optionalFieldOf("active_plot").forGetter(Row::activePlot)
        ).apply(instance, Row::new));
    }

    private static Codec<ColonyConstruction> codec() {
        return RecordCodecBuilder.create(instance -> instance.group(
                LenientCodecs.list(Row.CODEC, "build plan").optionalFieldOf("plans", List.of())
                        .forGetter(ColonyConstruction::rows)
        ).apply(instance, ColonyConstruction::fromRows));
    }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>(this.byColony.size());
        this.byColony.forEach((colony, plan) -> {
            if (plan.isEmpty()) {
                return;
            }
            List<Tally> tallies = new ArrayList<>(plan.built.size());
            plan.built.forEach((blueprint, count) -> tallies.add(new Tally(blueprint, count)));
            out.add(new Row(colony, tallies, Optional.ofNullable(plan.active),
                    Optional.ofNullable(plan.origin), plan.cursor, plan.total, plan.credit,
                    plan.supplied, plan.rotation, plan.upgrading, List.copyOf(plan.structures),
                    List.copyOf(plan.queue), Optional.ofNullable(plan.activeStyle),
                    Optional.ofNullable(plan.activePlot)));
        });
        return out;
    }

    private static ColonyConstruction fromRows(List<Row> rows) {
        ColonyConstruction index = new ColonyConstruction();
        for (Row row : rows) {
            Plan plan = index.plan(row.colony());
            for (Tally tally : row.built()) {
                if (tally.count() > 0) {
                    plan.built.merge(tally.blueprint(), tally.count(), Integer::sum);
                }
            }
            for (Structure structure : row.structures()) {
                if (plan.structures.size() < MAX_STRUCTURES) {
                    plan.structures.add(structure);
                }
            }
            for (Planned planned : row.queue()) {
                if (plan.queue.size() < MAX_PLANS) {
                    plan.queue.add(planned);
                }
            }
            // A row that names an active blueprint but no origin (a hand-edited file, or a partial
            // decode) is treated as idle rather than as a build with nowhere to put itself.
            if (row.active().isPresent() && row.origin().isPresent() && row.total() > 0) {
                plan.active = row.active().get();
                plan.activeStyle = row.activeStyle().orElse(null);
                plan.activePlot = row.activePlot().orElse(null);
                plan.origin = row.origin().get().immutable();
                plan.rotation = row.rotation();
                plan.total = row.total();
                plan.cursor = Math.clamp(row.cursor(), 0, row.total());
                plan.supplied = row.supplied();
                plan.upgrading = row.upgrading() < plan.structures.size() ? row.upgrading() : -1;
            }
            plan.credit = Math.max(0.0D, row.credit());
        }
        return index;
    }
}
