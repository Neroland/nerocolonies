package za.co.neroland.nerocolonies.map;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyPermissions.Role;
import za.co.neroland.nerocolonies.colony.Outpost;
import za.co.neroland.nerocolonies.link.ColonyLinkModule;
import za.co.neroland.nerolandcore.map.MapArea;
import za.co.neroland.nerolandcore.map.MapAreaStyle;
import za.co.neroland.nerolandcore.map.MapBounds;
import za.co.neroland.nerolandcore.map.MapCard;
import za.co.neroland.nerolandcore.map.MapFlow;
import za.co.neroland.nerolandcore.map.MapLabel;
import za.co.neroland.nerolandcore.map.MapLayerInfo;
import za.co.neroland.nerolandcore.map.MapLayerProvider;
import za.co.neroland.nerolandcore.map.MapLayerRegistry;
import za.co.neroland.nerolandcore.map.MapLayerSink;
import za.co.neroland.nerolandcore.map.MapLine;
import za.co.neroland.nerolandcore.map.MapMarker;
import za.co.neroland.nerolandcore.map.MapScope;
import za.co.neroland.nerolandcore.map.MapViewer;

/**
 * NeroColonies' map layers, offered to any map mod through Neroland Core's map registry. NeroColonies depends on
 * no map mod; with none installed this provider is never queried.
 *
 * <p>Five {@link MapScope#MEMBERS} layers, all scoped by {@link ColonyMapAccess} (the link module's rule): the
 * viewer's own colonies and the ones they are an Ally or a Chief of.
 * <ul>
 *   <li>{@code colony_border}: the square claim as an area, labelled with the colony's name, and (1.1.0) a beacon
 *       marker whose card shows the link module's {@code summary} section narrowed to that colony (stage, needs,
 *       counts and the viewer's own role; membership only as a count). No actions: every colony action takes
 *       parameters.</li>
 *   <li>{@code colony_buildings}: finished buildings, plus Storage Crates and Colony Depots for the owner and
 *       Chiefs only (Allies never see where the goods are). World map by default.</li>
 *   <li>{@code outposts}: outpost beacons and their claims.</li>
 *   <li>{@code colony_paths} (1.1.0): the paths the colony has laid, merged into idle lines by {@link PathLines}.
 *       Never the cells still waiting to be laid. World map by default.</li>
 *   <li>{@code trade_lanes} (1.10.0): a directed line from the sending colony's beacon to the receiving one's,
 *       flowing while a load is on its way. Drawn only when the viewer may see <b>both</b> colonies on this map: a
 *       member of one end never learns where the other is. World map by default.</li>
 * </ul>
 * No id, label or detail carries a player's name or id: ids are built from colony and outpost ids and block
 * positions, labels from the colony's own name and lang keys.
 */
public final class ColonyMapLayers implements MapLayerProvider {

    private static final Logger LOG = LoggerFactory.getLogger("NeroColonies/Map");

    public static final Identifier BORDER = id("colony_border");
    public static final Identifier BUILDINGS = id("colony_buildings");
    public static final Identifier OUTPOSTS = id("outposts");
    public static final Identifier PATHS = id("colony_paths");

    public static final Identifier TRADE = id("trade_lanes");

    static final Identifier ICON_BORDER = id("colony_border");
    static final Identifier ICON_BUILDING = id("colony_building");
    static final Identifier ICON_STORAGE = id("colony_storage");
    static final Identifier ICON_OUTPOST = id("outpost");

    /** The link section a colony beacon's card shows, and the parameter that narrows it to one colony (1.1.0). */
    static final String CARD_SECTION = ColonyLinkModule.SECTION_SUMMARY;
    static final String CARD_PARAM_COLONY = "colony";

    private static final int SKY = 0xFF56B4E9;
    private static final int SKY_FILL = 0x3356B4E9;
    private static final int SKY_FILL_FAINT = 0x2256B4E9;
    private static final int PATH = 0xFFC8B273;
    private static final int LANE = 0xFFE69F00;

    /** Longest piece of one lane's line, inside {@link MapBounds#MAX_SPAN}; a longer lane is drawn in pieces. */
    static final int LANE_PIECE = 16_000;
    private static final int MAX_LANE_PIECES = 16;

    private static final String KEY_PATTERN = "[a-z0-9_.-]{1,128}";

    private static final List<MapLayerInfo> LAYERS = List.of(
            MapLayerInfo.of(BORDER, "map.layer.nerocolonies.colony_border", ICON_BORDER, MapScope.MEMBERS),
            MapLayerInfo.of(BUILDINGS, "map.layer.nerocolonies.colony_buildings", ICON_BUILDING, MapScope.MEMBERS)
                    .withDefaults(true, false),
            MapLayerInfo.of(OUTPOSTS, "map.layer.nerocolonies.outposts", ICON_OUTPOST, MapScope.MEMBERS),
            MapLayerInfo.of(PATHS, "map.layer.nerocolonies.colony_paths", ICON_BORDER, MapScope.MEMBERS)
                    .withDefaults(true, false),
            MapLayerInfo.of(TRADE, "map.layer.nerocolonies.trade_lanes", ICON_BORDER, MapScope.MEMBERS)
                    .withDefaults(true, false));

    private final Function<MinecraftServer, ColonyMapSource> sources;

    ColonyMapLayers(Function<MinecraftServer, ColonyMapSource> sources) {
        this.sources = sources;
    }

    /** Registers the provider with Core's map registry. Never throws: a map failure must not stop the mod. */
    public static void register() {
        try {
            MapLayerRegistry.register(new ColonyMapLayers(ColonyMapSource::of));
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("NeroColonies map layers not registered ({})", e.getClass().getSimpleName());
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, path);
    }

    @Override
    public String modId() {
        return NeroColoniesCommon.MOD_ID;
    }

    @Override
    public List<MapLayerInfo> layers() {
        return LAYERS;
    }

    @Override
    public void query(MapViewer viewer, ResourceKey<Level> dimension, MapBounds bounds, MapLayerSink sink) {
        if (viewer == null || dimension == null || bounds == null || sink == null) {
            return;
        }
        ColonyMapSource source = sources.apply(viewer.server());
        if (source == null) {
            return;
        }
        List<Colony> colonies = new ArrayList<>();
        for (Colony colony : ColonyMapAccess.visible(source.memberColonies(viewer.id()), source, source::sandbox,
                viewer.id())) {
            if (dimension.equals(colony.dimension())) {
                colonies.add(colony);
            }
        }
        if (colonies.isEmpty()) {
            return;
        }
        BlockPos from = viewer.position().orElse(new BlockPos(bounds.centreX(), 64, bounds.centreZ()));
        colonies.sort(Comparator.comparingDouble(c -> c.horizontalDistanceSqr(from)));

        for (Colony colony : colonies) {
            if (sink.isFull(BORDER)) {
                break;
            }
            border(colony, sink);
        }
        for (Colony colony : colonies) {
            if (sink.isFull(PATHS)) {
                break;
            }
            paths(colony, source, sink);
        }
        for (Colony colony : colonies) {
            if (sink.isFull(TRADE)) {
                break;
            }
            lanes(colony, colonies, source, sink);
        }
        for (Colony colony : colonies) {
            if (sink.isFull(BUILDINGS)) {
                break;
            }
            buildings(colony, ColonyMapAccess.roleOf(colony, source, viewer.id()), source, from, sink);
        }
        Set<UUID> parents = new HashSet<>();
        colonies.forEach(c -> parents.add(c.colonyId()));
        List<Outpost> outposts = new ArrayList<>();
        for (Outpost outpost : source.outposts()) {
            if (parents.contains(outpost.parentColonyId()) && dimension.equals(outpost.dimension())) {
                outposts.add(outpost);
            }
        }
        outposts.sort(Comparator.comparingDouble(o -> o.horizontalDistanceSqr(from)));
        for (Outpost outpost : outposts) {
            if (sink.isFull(OUTPOSTS)) {
                break;
            }
            String key = outpost.outpostId().toString();
            BlockPos p = outpost.pos();
            int r = outpost.claimRadius();
            sink.marker(MapMarker.builder("outpost/" + key, OUTPOSTS, outpost.dimension(), p)
                    .label(MapLabel.translatable("map.nerocolonies.outpost")).build());
            sink.area(new MapArea.Rect("outpost_claim/" + key, OUTPOSTS, outpost.dimension(),
                    MapAreaStyle.of(SKY_FILL_FAINT, SKY), p.getX() - r, p.getZ() - r, p.getX() + r, p.getZ() + r));
        }
    }

    private static void border(Colony colony, MapLayerSink sink) {
        BlockPos b = colony.beaconPos();
        int r = Math.min(colony.claimRadius(), MapBounds.MAX_SPAN / 2 - 1);
        MapAreaStyle style = MapAreaStyle.of(SKY_FILL, SKY).withLabel(MapLabel.literal(colony.name()));
        sink.area(new MapArea.Rect("colony/" + colony.colonyId(), BORDER, colony.dimension(), style,
                b.getX() - r, b.getZ() - r, b.getX() + r, b.getZ() + r));
        sink.marker(MapMarker.builder("beacon/" + colony.colonyId(), BORDER, colony.dimension(), b)
                .label(MapLabel.literal(colony.name()))
                .card(card(colony.colonyId()))
                .build());
    }

    /**
     * The card on a colony beacon: the link module's {@code summary} section narrowed to this colony by its id,
     * which the viewer already receives. Only ever attached to colonies {@link ColonyMapAccess#visible} allows, and
     * the link module re-checks the same rule as the viewer when the card is opened.
     */
    static MapCard card(UUID colonyId) {
        return MapCard.of(ColonyLinkModule.MODULE_ID, CARD_SECTION).withParam(CARD_PARAM_COLONY, colonyId.toString());
    }

    private static void paths(Colony colony, ColonyMapSource source, MapLayerSink sink) {
        List<Long> laid = source.laidPaths(colony.colonyId());
        if (laid == null || laid.size() < 2) {
            return;
        }
        int n = Math.min(laid.size(), PathLines.MAX_CELLS);
        int[] xz = new int[n * 2];
        for (int i = 0; i < n; i++) {
            long packed = laid.get(i);
            xz[i * 2] = BlockPos.getX(packed);
            xz[i * 2 + 1] = BlockPos.getZ(packed);
        }
        int index = 0;
        for (int[] points : PathLines.polylines(xz, PathLines.MAX_LINES_PER_COLONY, PathLines.MAX_POINTS_PER_COLONY)) {
            if (sink.isFull(PATHS)) {
                return;
            }
            sink.line(new MapLine("path/" + colony.colonyId() + "/" + index++, PATHS, colony.dimension(), points,
                    false, MapFlow.IDLE, null, PATH, List.of()));
        }
    }

    /**
     * The lanes one colony sends along, to the colonies in {@code visible} only: that list is what this viewer may
     * see in this dimension, so a lane to any other colony is left out whole.
     */
    private static void lanes(Colony colony, List<Colony> visible, ColonyMapSource source, MapLayerSink sink) {
        for (ColonyMapSource.TradeRun run : source.tradeRuns(colony.colonyId())) {
            Colony other = null;
            for (Colony candidate : visible) {
                if (candidate.colonyId().equals(run.to()) && !candidate.colonyId().equals(colony.colonyId())) {
                    other = candidate;
                }
            }
            if (other == null) {
                continue;
            }
            BlockPos a = colony.beaconPos();
            BlockPos b = other.beaconPos();
            int pieces = pieces(a, b);
            if (pieces > MAX_LANE_PIECES) {
                continue;
            }
            for (int i = 0; i < pieces; i++) {
                if (sink.isFull(TRADE)) {
                    return;
                }
                MapLine.Builder line = MapLine.builder("lane/" + run.id() + "/" + colony.colonyId() + "/" + i, TRADE,
                                colony.dimension())
                        .point(along(a.getX(), b.getX(), i, pieces), along(a.getZ(), b.getZ(), i, pieces))
                        .point(along(a.getX(), b.getX(), i + 1, pieces), along(a.getZ(), b.getZ(), i + 1, pieces))
                        .directed(true)
                        .flow(run.items() > 0 ? MapFlow.FLOWING : run.blocked() ? MapFlow.STALLED : MapFlow.IDLE)
                        .label(MapLabel.translatable("map.nerocolonies.trade_lane", colony.name(), other.name()))
                        .argb(LANE);
                if (run.items() > 0) {
                    line.detail(MapLabel.translatable("map.nerocolonies.trade_lane.items",
                            Integer.toString(run.items())));
                }
                sink.line(line.build());
            }
        }
    }

    private static int pieces(BlockPos a, BlockPos b) {
        long span = Math.max(Math.abs((long) a.getX() - b.getX()), Math.abs((long) a.getZ() - b.getZ()));
        return (int) Math.max(1L, (span + LANE_PIECE - 1) / LANE_PIECE);
    }

    private static int along(int from, int to, int step, int steps) {
        return (int) (from + ((long) to - from) * step / steps);
    }

    private static void buildings(Colony colony, Role role, ColonyMapSource source, BlockPos from,
            MapLayerSink sink) {
        List<ColonyMapSource.Building> buildings = new ArrayList<>(source.buildings(colony));
        buildings.sort(Comparator.comparingDouble(bd -> bd.centre().distSqr(from)));
        for (ColonyMapSource.Building building : buildings) {
            if (sink.isFull(BUILDINGS)) {
                return;
            }
            BlockPos c = building.centre();
            sink.marker(MapMarker.builder("building/" + pos(c), BUILDINGS, colony.dimension(), c)
                    .label(MapLabel.translatable(nameKey(building.nameKey()))).build());
        }
        if (!ColonyMapAccess.seesStorage(role)) {
            return;
        }
        for (ColonyMapSource.Storage box : source.storage(colony.colonyId())) {
            if (sink.isFull(BUILDINGS)) {
                return;
            }
            if (!colony.dimension().equals(box.dimension())) {
                continue;
            }
            sink.marker(MapMarker.builder("storage/" + pos(box.pos()), BUILDINGS, box.dimension(), box.pos())
                    .icon(ICON_STORAGE)
                    .label(MapLabel.translatable(box.crate() ? "map.nerocolonies.storage_crate"
                            : "map.nerocolonies.depot"))
                    .build());
        }
    }

    private static String pos(BlockPos p) {
        return p.getX() + "_" + p.getY() + "_" + p.getZ();
    }

    /** The blueprint's display-name key if it is a valid lang key, else a generic one (a pack may name it oddly). */
    static String nameKey(String key) {
        return key != null && key.matches(KEY_PATTERN) ? key : "map.nerocolonies.building";
    }
}
