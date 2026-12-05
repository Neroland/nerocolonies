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
 *   <li><b>The builds under way</b> — for each: blueprint, minimum corner, rotation, cursor, credit,
 *       supplied, and whether it is an upgrade of a standing structure. Since 1.0.3 a colony with Builders
 *       may have several (see {@link ConcurrentBuilds}); the oldest is saved in the row as before, the others
 *       in {@code extra_builds}.</li>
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

        /**
         * The builds under way, oldest first (since 1.0.3 a colony with more Builders works more than one
         * site at once, see {@link ConcurrentBuilds}). The first is the <em>primary</em> build: the one the
         * single-build accessors below read, and the one saved in the legacy fields, so a save with one build
         * loads unchanged.
         */
        private final List<Build> builds = new ArrayList<>();

        /**
         * One build under way: blueprint, minimum corner, rotation, style, plot, cursor, credit, supplied,
         * and the structure it upgrades.
         */
        public final class Build {

            private final Identifier active;
            private final BlockPos origin;
            private final Rotation rotation;
            /** The style the build is being built in, or null for the standard look. */
            @Nullable
            private final Identifier activeStyle;
            /** The plot the build stands in, or null when it has none. */
            @Nullable
            private final PlotRect activePlot;
            private final int total;
            private int cursor;
            private double credit;
            private boolean supplied;
            /** Index into {@link #structures} of the building being upgraded, or -1. */
            private int upgrading;

            Build(Identifier active, @Nullable Identifier style, BlockPos origin, Rotation rotation, int total,
                    @Nullable PlotRect plot, int upgrading) {
                this.active = active;
                this.activeStyle = style;
                this.origin = origin.immutable();
                this.rotation = rotation == null ? Rotation.NONE : rotation;
                this.total = Math.max(0, total);
                this.activePlot = plot;
                this.upgrading = upgrading;
            }

            public Identifier active() {
                return this.active;
            }

            public BlockPos origin() {
                return this.origin;
            }

            public Rotation rotation() {
                return this.rotation;
            }

            @Nullable
            public Identifier activeStyle() {
                return this.activeStyle;
            }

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

            /** Whether this build replaces a standing structure (an upgrade). */
            public boolean isUpgrade() {
                return this.upgrading >= 0;
            }

            /** The index of the structure this build upgrades, or -1. */
            public int upgradingIndex() {
                return this.upgrading;
            }

            /** The structure being upgraded, or null. */
            @Nullable
            public Structure upgradeTarget() {
                return this.upgrading >= 0 && this.upgrading < Plan.this.structures.size()
                        ? Plan.this.structures.get(this.upgrading) : null;
            }

            /** Whether the build has been started: at least one of its cells has been worked. */
            public boolean started() {
                return ConcurrentBuilds.started(this.cursor, this.total);
            }

            public int progressPercent() {
                if (this.total <= 0) {
                    return 0;
                }
                return (int) Math.clamp(this.cursor * 100L / this.total, 0L, 100L);
            }

            /** Whether this build is still under way (not finished or abandoned). */
            public boolean live() {
                return Plan.this.builds.contains(this);
            }

            void advanceCursor(int cells) {
                this.cursor = Math.clamp(this.cursor + cells, 0, this.total);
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

            /**
             * Records this build as finished. An upgrade replaces its structure's entry (same corner, next
             * level); a new build appends one. Either way it leaves the builds under way.
             */
            void complete(int level) {
                Plan.this.built.merge(this.active, 1, Integer::sum);
                Structure done = new Structure(this.active, this.origin, this.rotation, level,
                        Optional.ofNullable(this.activeStyle), Optional.ofNullable(this.activePlot));
                if (this.upgrading >= 0 && this.upgrading < Plan.this.structures.size()) {
                    Structure old = Plan.this.structures.get(this.upgrading);
                    Plan.this.built.computeIfPresent(old.blueprint(), (k, v) -> v > 1 ? v - 1 : null);
                    Plan.this.structures.set(this.upgrading, done);
                } else if (Plan.this.structures.size() < MAX_STRUCTURES) {
                    Plan.this.structures.add(done);
                }
                abandon();
            }

            /** Drops this build; what stands, stays. */
            void abandon() {
                Plan.this.builds.remove(this);
            }
        }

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

        /** New buildings (not upgrades) of {@code blueprint} under way right now. */
        public int newBuildsOf(Identifier blueprint) {
            int count = 0;
            for (Build build : this.builds) {
                if (!build.isUpgrade() && build.active.equals(blueprint)) {
                    count++;
                }
            }
            return count;
        }

        /** New buildings (not upgrades) under way right now. */
        public int newBuilds() {
            int count = 0;
            for (Build build : this.builds) {
                if (!build.isUpgrade()) {
                    count++;
                }
            }
            return count;
        }

        /** Whether some build under way upgrades the structure at {@code structureIndex}. */
        public boolean upgrading(int structureIndex) {
            for (Build build : this.builds) {
                if (build.upgrading == structureIndex) {
                    return true;
                }
            }
            return false;
        }

        public int totalBuilt() {
            int sum = 0;
            for (int count : this.built.values()) {
                sum += count;
            }
            return sum;
        }

        /** Every build under way, oldest (primary) first. */
        public List<Build> builds() {
            return List.copyOf(this.builds);
        }

        /** The primary build (the oldest under way), or null when nothing is being built. */
        @Nullable
        public Build primary() {
            return this.builds.isEmpty() ? null : this.builds.get(0);
        }

        // The single-build view: the primary build, as before 1.0.3.

        @Nullable
        public Identifier active() {
            Build build = primary();
            return build == null ? null : build.active;
        }

        @Nullable
        public BlockPos origin() {
            Build build = primary();
            return build == null ? null : build.origin;
        }

        /** The style the primary build is being built in, or {@code null} for the standard look. */
        @Nullable
        public Identifier activeStyle() {
            Build build = primary();
            return build == null ? null : build.activeStyle;
        }

        public Rotation rotation() {
            Build build = primary();
            return build == null ? Rotation.NONE : build.rotation;
        }

        /** The plot the primary build stands in, or {@code null} when it has none. */
        @Nullable
        public PlotRect activePlot() {
            Build build = primary();
            return build == null ? null : build.activePlot;
        }

        public int cursor() {
            Build build = primary();
            return build == null ? 0 : build.cursor;
        }

        public int total() {
            Build build = primary();
            return build == null ? 0 : build.total;
        }

        public double credit() {
            Build build = primary();
            return build == null ? 0.0D : build.credit;
        }

        public boolean supplied() {
            Build build = primary();
            return build != null && build.supplied;
        }

        /** Whether the primary build replaces a standing structure (an upgrade). */
        public boolean isUpgrade() {
            Build build = primary();
            return build != null && build.isUpgrade();
        }

        /** The structure the primary build upgrades, or null. */
        @Nullable
        public Structure upgradeTarget() {
            Build build = primary();
            return build == null ? null : build.upgradeTarget();
        }

        public int progressPercent() {
            Build build = primary();
            return build == null ? 0 : build.progressPercent();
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

        /** Starts a new building alongside any already under way, and returns its build. */
        Build begin(Identifier blueprint, @Nullable Identifier style, BlockPos corner, Rotation turn, int cells,
                @Nullable PlotRect plot) {
            Build build = new Build(blueprint, style, corner, turn, cells, plot, -1);
            this.builds.add(build);
            return build;
        }

        /**
         * Starts upgrading structure {@code structureIndex} to {@code blueprint}, whose minimum corner is
         * {@code corner} (the same corner for a same-size level; inside the plot for a bigger one). The
         * building keeps its style, facing and plot.
         */
        Build beginUpgrade(int structureIndex, Identifier blueprint, BlockPos corner, int cells) {
            Structure target = this.structures.get(structureIndex);
            // An upgrade keeps the building's own style, whatever the colony builds in now.
            Build build = new Build(blueprint, target.styleOrNull(), corner, target.rotation(), cells,
                    target.plotOrNull(), structureIndex);
            this.builds.add(build);
            return build;
        }

        /** Sets aside a plot for a standing structure (one built before its bigger levels existed). */
        void setPlot(int structureIndex, PlotRect plot) {
            if (structureIndex >= 0 && structureIndex < this.structures.size()) {
                this.structures.set(structureIndex, this.structures.get(structureIndex).withPlot(plot));
            }
        }

        /** Records the primary build as finished (see {@link Build#complete}). */
        void complete(int level) {
            Build build = primary();
            if (build != null) {
                build.complete(level);
            }
        }

        /** Drops the primary build. */
        void abandon() {
            Build build = primary();
            if (build != null) {
                build.abandon();
            }
        }

        /** Drops every build under way. */
        void abandonAll() {
            this.builds.clear();
        }

        void advanceCursor(int cells) {
            Build build = primary();
            if (build != null) {
                build.advanceCursor(cells);
            }
        }

        void addCredit(double blocks, double cap) {
            Build build = primary();
            if (build != null) {
                build.addCredit(blocks, cap);
            }
        }

        void spendCredit(double blocks) {
            Build build = primary();
            if (build != null) {
                build.spendCredit(blocks);
            }
        }

        void markSupplied() {
            Build build = primary();
            if (build != null) {
                build.markSupplied();
            }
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
         * Forgets every record naming an orphaned blueprint (since 1.0.0; see {@link OrphanRules}): its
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
            Build primary = primary();
            OrphanRules.Verdict verdict = OrphanRules.plan(structureIds, primary == null ? null : primary.active,
                    primary == null ? -1 : primary.upgrading, queuedIds, this.built.keySet(), orphan);
            // Every other build under way gets the same verdict over the same structures (since 1.0.3).
            List<OrphanRules.Verdict> others = new ArrayList<>();
            java.util.TreeMap<String, Identifier> names = new java.util.TreeMap<>();
            for (Identifier id : verdict.orphans()) {
                names.put(id.toString(), id);
            }
            boolean othersChange = false;
            for (int i = 1; i < this.builds.size(); i++) {
                Build build = this.builds.get(i);
                OrphanRules.Verdict fate = OrphanRules.plan(structureIds, build.active, build.upgrading, List.of(),
                        List.of(), orphan);
                others.add(fate);
                othersChange |= fate.abandonActive();
                for (Identifier id : fate.orphans()) {
                    names.put(id.toString(), id);
                }
            }
            if (!verdict.changes(this.structures.size(), this.queue.size()) && !othersChange) {
                return null;
            }
            verdict = new OrphanRules.Verdict(verdict.keepStructures(), verdict.abandonActive(), verdict.upgrading(),
                    verdict.keepQueued(), List.copyOf(names.values()));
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
            List<Build> dropped = new ArrayList<>();
            if (primary != null) {
                if (verdict.abandonActive()) {
                    dropped.add(primary);
                } else {
                    primary.upgrading = verdict.upgrading();
                }
            }
            for (int i = 0; i < others.size(); i++) {
                Build build = this.builds.get(i + 1);
                OrphanRules.Verdict fate = others.get(i);
                if (fate.abandonActive()) {
                    dropped.add(build);
                } else {
                    build.upgrading = fate.upgrading();
                }
            }
            this.builds.removeAll(dropped);
            return verdict;
        }

        boolean isEmpty() {
            return this.builds.isEmpty() && this.built.isEmpty() && this.structures.isEmpty()
                    && this.queue.isEmpty();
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

    /**
     * A build under way past a colony's primary one (since 1.0.3), saved beside the plans so a row keeps
     * its shape: a save from before has none, and an older version reading a newer save just drops them.
     */
    record ExtraBuild(UUID colony, Identifier active, BlockPos origin, Rotation rotation, int cursor, int total,
            double credit, boolean supplied, int upgrading, Optional<Identifier> activeStyle,
            Optional<PlotRect> activePlot) {

        static final Codec<ExtraBuild> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(ExtraBuild::colony),
                Identifier.CODEC.fieldOf("active").forGetter(ExtraBuild::active),
                BlockPos.CODEC.fieldOf("origin").forGetter(ExtraBuild::origin),
                Rotation.CODEC.optionalFieldOf("rotation", Rotation.NONE).forGetter(ExtraBuild::rotation),
                Codec.INT.optionalFieldOf("cursor", 0).forGetter(ExtraBuild::cursor),
                Codec.INT.optionalFieldOf("total", 0).forGetter(ExtraBuild::total),
                Codec.DOUBLE.optionalFieldOf("credit", 0.0D).forGetter(ExtraBuild::credit),
                Codec.BOOL.optionalFieldOf("supplied", false).forGetter(ExtraBuild::supplied),
                Codec.INT.optionalFieldOf("upgrading", -1).forGetter(ExtraBuild::upgrading),
                Identifier.CODEC.optionalFieldOf("active_style").forGetter(ExtraBuild::activeStyle),
                PlotRect.CODEC.optionalFieldOf("active_plot").forGetter(ExtraBuild::activePlot)
        ).apply(instance, ExtraBuild::new));
    }

    /** The saved form: one row per colony (its primary build in the row) and every further build. */
    record Saved(List<Row> plans, List<ExtraBuild> extraBuilds) {
    }

    private static Codec<ColonyConstruction> codec() {
        return RecordCodecBuilder.<Saved>create(instance -> instance.group(
                LenientCodecs.list(Row.CODEC, "build plan").optionalFieldOf("plans", List.of())
                        .forGetter(Saved::plans),
                LenientCodecs.list(ExtraBuild.CODEC, "extra build").optionalFieldOf("extra_builds", List.of())
                        .forGetter(Saved::extraBuilds)
        ).apply(instance, Saved::new)).xmap(saved -> fromRows(saved.plans(), saved.extraBuilds()),
                index -> new Saved(index.rows(), index.extraBuilds()));
    }

    List<Row> rows() {
        List<Row> out = new ArrayList<>(this.byColony.size());
        this.byColony.forEach((colony, plan) -> {
            if (plan.isEmpty()) {
                return;
            }
            List<Tally> tallies = new ArrayList<>(plan.built.size());
            plan.built.forEach((blueprint, count) -> tallies.add(new Tally(blueprint, count)));
            Plan.Build primary = plan.primary();
            out.add(new Row(colony, tallies,
                    primary == null ? Optional.empty() : Optional.of(primary.active()),
                    primary == null ? Optional.empty() : Optional.of(primary.origin()),
                    primary == null ? 0 : primary.cursor(), primary == null ? 0 : primary.total(),
                    primary == null ? 0.0D : primary.credit(), primary != null && primary.supplied(),
                    primary == null ? Rotation.NONE : primary.rotation(),
                    primary == null ? -1 : primary.upgradingIndex(), List.copyOf(plan.structures),
                    List.copyOf(plan.queue),
                    primary == null ? Optional.empty() : Optional.ofNullable(primary.activeStyle()),
                    primary == null ? Optional.empty() : Optional.ofNullable(primary.activePlot())));
        });
        return out;
    }

    List<ExtraBuild> extraBuilds() {
        List<ExtraBuild> out = new ArrayList<>();
        this.byColony.forEach((colony, plan) -> {
            List<Plan.Build> builds = plan.builds;
            for (int i = 1; i < builds.size(); i++) {
                Plan.Build build = builds.get(i);
                out.add(new ExtraBuild(colony, build.active(), build.origin(), build.rotation(), build.cursor(),
                        build.total(), build.credit(), build.supplied(), build.upgradingIndex(),
                        Optional.ofNullable(build.activeStyle()), Optional.ofNullable(build.activePlot())));
            }
        });
        return out;
    }

    static ColonyConstruction fromRows(List<Row> rows) {
        return fromRows(rows, List.of());
    }

    static ColonyConstruction fromRows(List<Row> rows, List<ExtraBuild> extras) {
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
                restore(plan, row.active().get(), row.activeStyle().orElse(null), row.origin().get(),
                        row.rotation(), row.total(), row.cursor(), row.credit(), row.supplied(),
                        row.activePlot().orElse(null), row.upgrading());
            }
        }
        for (ExtraBuild extra : extras) {
            Plan plan = index.peek(extra.colony());
            if (plan == null || extra.total() <= 0 || plan.builds.size() >= ConcurrentBuilds.MAX_SITES) {
                continue; // a build with no colony row, or past the hard cap, is dropped
            }
            restore(plan, extra.active(), extra.activeStyle().orElse(null), extra.origin(), extra.rotation(),
                    extra.total(), extra.cursor(), extra.credit(), extra.supplied(), extra.activePlot().orElse(null),
                    extra.upgrading());
        }
        return index;
    }

    private static void restore(Plan plan, Identifier active, @Nullable Identifier style, BlockPos origin,
            Rotation rotation, int total, int cursor, double credit, boolean supplied, @Nullable PlotRect plot,
            int upgrading) {
        int target = upgrading >= 0 && upgrading < plan.structures.size() && !plan.upgrading(upgrading)
                ? upgrading : -1;
        Plan.Build build = plan.new Build(active, style, origin, rotation, total, plot, target);
        build.advanceCursor(cursor);
        build.addCredit(credit, Math.max(0.0D, credit));
        if (supplied) {
            build.markSupplied();
        }
        plan.builds.add(build);
    }
}
