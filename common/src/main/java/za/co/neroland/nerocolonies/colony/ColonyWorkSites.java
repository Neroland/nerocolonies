package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.data.LenientCodecs;
import za.co.neroland.nerolandcore.data.SavedDataRecovery;

/**
 * The colony's <b>work sites</b> as a side store (the {@link Colony} record takes no more fields): the
 * quarries, fields and animal pens that belong to its buildings, so they survive a restart, are shared by everyone who
 * works at the building, and keep other construction and the paths off their ground. See
 * {@link WorkSites} for the geometry and {@link WorkSiteWork} for the world rules.
 *
 * <p>A site records its kind, the building it belongs to (that building's corner, as a packed
 * {@code BlockPos}), its reserve (the ground set aside, with Y the ground block it was sited on), the level
 * in use, the quarry's dig cursor, how far the fence and lights are done, whether the quarry is dug
 * out, and for a pen that has just grown, the smallest level whose old ring is still standing (a pen lays
 * its wider ring before it takes the old one back, so no animal gets out).
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Every position here is ground inside the colony's
 * own claim that the colony itself works.
 */
public final class ColonyWorkSites extends SavedData {

    public static final String NAME = NeroColoniesCommon.MOD_ID + ":work_sites";

    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "work_sites");

    public static final SavedDataType<ColonyWorkSites> TYPE =
            SavedDataCompat.type(ID, ColonyWorkSites::new, codec());

    /** Most work sites one colony may have. */
    public static final int MAX_SITES = 64;

    private final Map<UUID, List<Site>> byColony = new LinkedHashMap<>();

    public ColonyWorkSites() {
    }

    public static ColonyWorkSites get(MinecraftServer server) {
        return SavedDataRecovery.get(server.overworld(), TYPE, ColonyWorkSites::new, NAME);
    }

    /** The colony's sites (a live list; mutate through {@link #add} and {@link #remove}), created on first use. */
    public List<Site> sites(UUID colonyId) {
        return this.byColony.computeIfAbsent(colonyId, key -> new ArrayList<>());
    }

    /** The colony's sites if it has any, without creating the list. */
    @Nullable
    public List<Site> peek(@Nullable UUID colonyId) {
        return colonyId == null ? null : this.byColony.get(colonyId);
    }

    /** Adds a site if the colony has room for one; returns whether it was added. */
    public boolean add(UUID colonyId, Site site) {
        List<Site> list = sites(colonyId);
        if (list.size() >= MAX_SITES) {
            return false;
        }
        list.add(site);
        setDirty();
        return true;
    }

    /** Removes a site; returns whether it was there. The ground stays as it is in the world. */
    public boolean remove(UUID colonyId, Site site) {
        List<Site> list = this.byColony.get(colonyId);
        if (list == null || !list.remove(site)) {
            return false;
        }
        if (list.isEmpty()) {
            this.byColony.remove(colonyId);
        }
        setDirty();
        return true;
    }

    public void forget(UUID colonyId) {
        if (this.byColony.remove(colonyId) != null) {
            setDirty();
        }
    }

    public int retainOnly(Set<UUID> liveColonies) {
        int before = this.byColony.size();
        this.byColony.keySet().removeIf(id -> !liveColonies.contains(id));
        int dropped = before - this.byColony.size();
        if (dropped > 0) {
            setDirty();
        }
        return dropped;
    }

    public void touch() {
        setDirty();
    }

    // --- one site --------------------------------------------------------------

    /** One work site. Mutable; every change goes through {@link WorkSiteWork} or the behaviours, then {@link #touch}. */
    public static final class Site {

        private final String kind;
        private long owner;
        private final ColonyConstruction.PlotRect reserve;
        private int level;
        private int cursor;
        private int dressed;
        private boolean exhausted;
        private int retiring;

        public Site(String kind, long owner, ColonyConstruction.PlotRect reserve, int level) {
            this.kind = kind;
            this.owner = owner;
            this.reserve = reserve;
            this.level = WorkSites.clampLevel(level);
        }

        public String kind() {
            return this.kind;
        }

        /** The owning building's corner, packed. */
        public long owner() {
            return this.owner;
        }

        /** Re-points the site at its building's corner (an upgrade can move it inside its plot). */
        public void setOwner(long owner) {
            this.owner = owner;
        }

        /** The ground set aside: its minimum corner (Y the ground block) and its size. */
        public ColonyConstruction.PlotRect reserve() {
            return this.reserve;
        }

        /** The level in use, 1 to {@link WorkSites#MAX_LEVEL}. */
        public int level() {
            return this.level;
        }

        /** The highest level this site's reserve has room for. */
        public int maxLevel() {
            return WorkSites.maxLevelFor(this.kind, Math.min(this.reserve.sizeX(), this.reserve.sizeZ()));
        }

        /** Side of the active area at the current level. */
        public int activeSide() {
            return WorkSites.side(this.kind, this.level);
        }

        /** Offset of the active area's corner from the reserve's corner (the same on X and Z). */
        public int activeOffset() {
            return WorkSites.offset(Math.min(this.reserve.sizeX(), this.reserve.sizeZ()), activeSide());
        }

        /** Quarry dig progress: an index into the dig order of the current level. */
        public int cursor() {
            return this.cursor;
        }

        public void setCursor(int cursor) {
            this.cursor = Math.max(0, cursor);
        }

        /** Fence and light progress: an index into the dressing order of the current level. */
        public int dressed() {
            return this.dressed;
        }

        public void setDressed(int dressed) {
            this.dressed = Math.max(0, dressed);
        }

        /** Whether the quarry is dug out at its biggest allowed level. */
        public boolean exhausted() {
            return this.exhausted;
        }

        public void setExhausted(boolean exhausted) {
            this.exhausted = exhausted;
        }

        /**
         * Pens only: the smallest level whose ring is still standing inside the current one, waiting to be
         * taken back once the current ring is whole; 0 when there is none.
         */
        public int retiring() {
            return this.retiring;
        }

        public void setRetiring(int retiring) {
            this.retiring = retiring <= 0 ? 0 : Math.min(retiring, Math.max(0, this.level - 1));
        }

        /**
         * Moves the site to the level its building is at now, capped by its reserve. It never shrinks. On a
         * rise the dig cursor restarts at 0 for the bigger order (cells already dug are skipped cheaply, as
         * they are no longer diggable), the dressing restarts for the wider ring, and a dug-out quarry has
         * fresh ground again.
         *
         * @return whether the level rose
         */
        public boolean raiseTo(int ownerLevel) {
            int next = WorkSites.nextLevel(this.level, ownerLevel, maxLevel());
            if (next <= this.level) {
                return false;
            }
            if (WorkSites.gated(this.kind) && this.retiring == 0) {
                this.retiring = this.level; // the old ring stays until the wider one is whole
            }
            this.level = next;
            this.cursor = 0;
            this.dressed = 0;
            this.exhausted = false;
            return true;
        }

        /** This site as a saved row. Package-private for the codec test. */
        SiteRow toRow() {
            return new SiteRow(this.kind, this.owner, this.reserve, this.level, this.cursor, this.dressed,
                    this.exhausted, this.retiring);
        }

        /** A site from a saved row, with every number brought into range. Package-private for the test. */
        static Site fromRow(SiteRow row) {
            Site site = new Site(row.kind(), row.owner(), row.reserve(), row.level());
            site.level = Math.min(site.level, site.maxLevel());
            site.cursor = Math.max(0, row.cursor());
            site.dressed = Math.max(0, row.dressed());
            site.exhausted = row.exhausted();
            site.setRetiring(row.retiring());
            return site;
        }
    }

    // --- persistence -----------------------------------------------------------

    /** One site as saved. Package-private for the codec test. */
    record SiteRow(String kind, long owner, ColonyConstruction.PlotRect reserve, int level, int cursor, int dressed,
            boolean exhausted, int retiring) {

        /** A row without a retiring ring (every quarry and field, and a pen that is not growing). */
        SiteRow(String kind, long owner, ColonyConstruction.PlotRect reserve, int level, int cursor, int dressed,
                boolean exhausted) {
            this(kind, owner, reserve, level, cursor, dressed, exhausted, 0);
        }

        static final Codec<SiteRow> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("kind").forGetter(SiteRow::kind),
                Codec.LONG.fieldOf("owner").forGetter(SiteRow::owner),
                ColonyConstruction.PlotRect.CODEC.fieldOf("reserve").forGetter(SiteRow::reserve),
                Codec.INT.optionalFieldOf("level", 1).forGetter(SiteRow::level),
                Codec.INT.optionalFieldOf("cursor", 0).forGetter(SiteRow::cursor),
                Codec.INT.optionalFieldOf("dressed", 0).forGetter(SiteRow::dressed),
                Codec.BOOL.optionalFieldOf("exhausted", false).forGetter(SiteRow::exhausted),
                Codec.INT.optionalFieldOf("retiring", 0).forGetter(SiteRow::retiring)
        ).apply(instance, SiteRow::new));
    }

    /** One colony's sites as saved. Package-private for the codec test. */
    record Row(UUID colony, List<SiteRow> sites) {

        static final Codec<Row> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Colony.UUID_CODEC.fieldOf("colony").forGetter(Row::colony),
                LenientCodecs.list(SiteRow.CODEC, "work site").optionalFieldOf("sites", List.of())
                        .forGetter(Row::sites)
        ).apply(instance, Row::new));

        /** A colony's sites as a saved row. */
        static Row of(UUID colonyId, List<Site> sites) {
            List<SiteRow> out = new ArrayList<>(sites.size());
            for (Site site : sites) {
                out.add(site.toRow());
            }
            return new Row(colonyId, out);
        }

        /**
         * The colony's sites from this row: unknown kinds are kept as they are (a later version's kind
         * survives a round trip), duplicates (same kind and owner) are dropped, and the list is capped.
         */
        List<Site> toSites() {
            List<Site> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (SiteRow siteRow : this.sites) {
                if (siteRow == null || out.size() >= MAX_SITES || !seen.add(siteRow.kind() + "@" + siteRow.owner())) {
                    continue;
                }
                out.add(Site.fromRow(siteRow));
            }
            return out;
        }
    }

    private static Codec<ColonyWorkSites> codec() {
        return RecordCodecBuilder.create(instance -> instance.group(
                LenientCodecs.list(Row.CODEC, "colony work sites").optionalFieldOf("colonies", List.of())
                        .forGetter(ColonyWorkSites::rows)
        ).apply(instance, ColonyWorkSites::fromRows));
    }

    private List<Row> rows() {
        List<Row> out = new ArrayList<>(this.byColony.size());
        this.byColony.forEach((id, sites) -> {
            if (!sites.isEmpty()) {
                out.add(Row.of(id, sites));
            }
        });
        return out;
    }

    private static ColonyWorkSites fromRows(List<Row> rows) {
        ColonyWorkSites store = new ColonyWorkSites();
        for (Row row : rows) {
            List<Site> sites = row.toSites();
            if (!sites.isEmpty()) {
                store.byColony.put(row.colony(), sites);
            }
        }
        return store;
    }
}
