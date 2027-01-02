package za.co.neroland.nerocolonies.colony.streets;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.block.TramStopBlock;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * Where a colony's tram line runs (since 2.0.0): which stops it has, in which order, and the track between them. A
 * large colony picks its stops itself along its streets; as soon as a player places or takes one away, the stops
 * are theirs and the colony only lays the track.
 */
final class TramLines {

    /** The shortest way between two stops the colony picks itself. */
    private static final int APART = 28;
    private static final int TRIES = 12;
    private static final int ROUTE_NODES = 6000;
    private static final int OVERHANG = 2;

    /** How near a station, a harbour or a spaceport has to be to a stop that serves it. */
    static final int SERVES = 14;

    private static final long AGAIN = 1_000L;
    private static final long AUTO_AGAIN = 2_000L;
    private static final long LOOK_AGAIN = 1_200L;

    /** What a tram line may connect to: blocks of other mods, by tag, each with a block entity. */
    enum Link {
        TRAIN_STATION("train_stations"),
        HARBOUR("harbours"),
        SPACEPORT("spaceports");

        final TagKey<Block> tag;

        Link(String path) {
            this.tag = TagKey.create(Registries.BLOCK,
                    Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "tram_connections/" + path));
        }

        String key() {
            return "message.nerocolonies.tram.near." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** A connection found: its kind and one of its blocks. */
    record Found(Link link, BlockPos pos) {
    }

    /** A place for a stop: where its block stands, and the way it faces. */
    record Spot(BlockPos pos, int turn) {
    }

    private static final class Memory {
        boolean broken;
        long lineNext;
        long autoNext;
        long lookNext;
        boolean noWay;
        List<Found> links = List.of();
    }

    private static final Map<UUID, Memory> MEMORY = new ConcurrentHashMap<>();

    private TramLines() {
    }

    static void forget(UUID colony) {
        MEMORY.remove(colony);
    }

    static void clearCaches() {
        MEMORY.clear();
    }

    private static Memory memory(UUID colony) {
        return MEMORY.computeIfAbsent(colony, id -> new Memory());
    }

    /** A block of the line cannot stand where it was planned: look for another way. */
    static void broken(UUID colony) {
        memory(colony).broken = true;
    }

    /** Tries again at once, after a player changed something. */
    static void again(UUID colony) {
        memory(colony).lineNext = 0L;
    }

    /** Whether the last look for a way between the stops found none. */
    static boolean noWay(UUID colony) {
        Memory memory = MEMORY.get(colony);
        return memory != null && memory.noWay;
    }

    static List<Found> links(UUID colony) {
        Memory memory = MEMORY.get(colony);
        return memory == null ? List.of() : memory.links;
    }

    /** One colony cycle; returns whether the account changed. */
    static boolean cycle(ServerLevel level, Colony colony, ColonyStreets.Account account, ColonyStage stage) {
        Memory memory = memory(colony.colonyId());
        long now = level.getGameTime();
        boolean changed = gone(level, account);
        if (now >= memory.lookNext || memory.lookNext > now + LOOK_AGAIN) {
            memory.lookNext = now + LOOK_AGAIN;
            memory.links = look(level, colony);
        }
        if (account.stops.size() < 2 && !account.line.isEmpty()) {
            relay(level, colony, account, List.of());
            changed = true;
        }
        if (account.stops.isEmpty() && account.line.isEmpty() && !account.ownLine && Trams.wantsLine(stage)
                && (now >= memory.autoNext || memory.autoNext > now + AUTO_AGAIN)) {
            memory.autoNext = now + AUTO_AGAIN;
            changed |= pick(level, colony, account, memory);
        }
        if (account.stops.size() >= 2 && (memory.broken || !covers(account))
                && (now >= memory.lineNext || memory.lineNext > now + AGAIN)) {
            memory.lineNext = now + AGAIN;
            memory.broken = false;
            List<Spot> spots = new ArrayList<>();
            for (Long stop : account.stops) {
                spots.add(new Spot(BlockPos.of(stop), facing(level, account, stop)));
            }
            StreetGround ground = ground(level, colony);
            List<TramRules.Rail> rails = layout(ground, colony, spots);
            if (rails.isEmpty()) {
                memory.noWay = !ground.missingChunk();
            } else {
                memory.noWay = false;
                relay(level, colony, account, rails);
                changed = true;
            }
        }
        return changed;
    }

    private static StreetGround ground(ServerLevel level, Colony colony) {
        return new StreetGround(level, colony, null, Integer.MIN_VALUE / 2, 0);
    }

    /** Lets go of stops somebody took away. From then on the stops are the players' business. */
    private static boolean gone(ServerLevel level, ColonyStreets.Account account) {
        boolean changed = false;
        for (Long stop : List.copyOf(account.stops)) {
            BlockPos pos = BlockPos.of(stop);
            if (!level.isLoaded(pos) || level.getBlockState(pos).getBlock() instanceof TramStopBlock
                    || account.queue.stream().anyMatch(piece -> piece.pos() == stop)) {
                continue;
            }
            account.stops.remove(stop);
            account.built.remove(stop);
            account.ownLine = true;
            account.touch();
            changed = true;
        }
        return changed;
    }

    // --- the line ---------------------------------------------------------------------------

    static int facing(ServerLevel level, ColonyStreets.Account account, long stop) {
        Piece piece = account.at(stop);
        if (piece != null && piece.part() == StreetPart.STOP) {
            return piece.turn() & 3;
        }
        BlockState state = level.isLoaded(BlockPos.of(stop)) ? level.getBlockState(BlockPos.of(stop)) : null;
        return state != null && state.getBlock() instanceof TramStopBlock
                ? state.getValue(TramStopBlock.FACING).get2DDataValue() : Turn.SOUTH;
    }

    static List<TramRules.Rail> rails(ColonyStreets.Account account) {
        List<TramRules.Rail> out = new ArrayList<>(account.line.size());
        for (Piece piece : account.line) {
            BlockPos pos = piece.at();
            out.add(new TramRules.Rail(pos.getX(), pos.getY(), pos.getZ(), TrackShape.byNumber(piece.turn())));
        }
        return out;
    }

    /** Where on the line a stop lies, or -1: the track runs one or two blocks in front of it. */
    static int indexOf(ColonyStreets.Account account, long stop) {
        Piece own = account.at(stop);
        if (own == null) {
            return -1;
        }
        int turn = own.turn() & 3;
        BlockPos pos = own.at();
        for (int far = 2; far >= 1; far--) {
            long column = Paths.pack(pos.getX() + Turn.dx(turn) * far, pos.getZ() + Turn.dz(turn) * far);
            for (int i = 0; i < account.line.size(); i++) {
                if (account.line.get(i).column() == column && !account.line.get(i).climbs()) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static boolean covers(ColonyStreets.Account account) {
        int last = -1;
        for (Long stop : account.stops) {
            int index = indexOf(account, stop);
            if (index <= last) {
                return false;
            }
            last = index;
        }
        return true;
    }

    /** The track through all stops in their order, or an empty list when there is no way. */
    static List<TramRules.Rail> layout(StreetGround ground, Colony colony, List<Spot> stops) {
        TramRules.Ground flat = ground.forTram();
        Set<Long> used = new HashSet<>();
        for (Spot stop : stops) {
            used.add(Paths.pack(stop.pos().getX(), stop.pos().getZ()));
        }
        int radius = colony.claimRadius();
        int minX = colony.beaconPos().getX() - radius;
        int minZ = colony.beaconPos().getZ() - radius;
        int maxX = minX + 2 * radius;
        int maxZ = minZ + 2 * radius;
        List<TramRules.Cell> way = new ArrayList<>();
        int came = Turn.FLAT;
        int[] from = null;
        for (Spot stop : stops) {
            int[] to = target(flat, stop);
            if (from != null) {
                used.remove(Paths.pack(from[0], from[1]));
                List<TramRules.Cell> leg = TramRules.route(flat, from[0], from[1], to[0], to[1], came, used, minX, minZ,
                        maxX, maxZ, ROUTE_NODES);
                if (leg.size() < 2) {
                    return List.of();
                }
                TramRules.Cell before = leg.get(leg.size() - 2);
                TramRules.Cell end = leg.get(leg.size() - 1);
                came = Turn.between(before.x(), before.z(), end.x(), end.z());
                way.addAll(way.isEmpty() ? leg : leg.subList(1, leg.size()));
                for (TramRules.Cell cell : leg) {
                    used.add(Paths.pack(cell.x(), cell.z()));
                }
            }
            from = to;
        }
        if (way.size() < 2 || way.size() > ColonyStreets.MAX_LINE - 2 * OVERHANG) {
            return List.of();
        }
        // A little track beyond the last stops, so that the whole car stands on it.
        for (int end = 0; end < 2; end++) {
            for (int n = 0; n < OVERHANG; n++) {
                TramRules.Cell last = way.get(end == 0 ? way.size() - 1 : 0);
                TramRules.Cell before = way.get(end == 0 ? way.size() - 2 : 1);
                int turn = Turn.between(before.x(), before.z(), last.x(), last.z());
                int x = last.x() + Turn.dx(turn);
                int z = last.z() + Turn.dz(turn);
                if (x < minX || x > maxX || z < minZ || z > maxZ || used.contains(Paths.pack(x, z))
                        || flat.heightAt(x, z) != last.height()) {
                    break;
                }
                used.add(Paths.pack(x, z));
                way.add(end == 0 ? way.size() : 0, new TramRules.Cell(x, z, last.height()));
            }
        }
        return TramRules.lay(way);
    }

    /** The column the track has in front of a stop: the middle of the street when there is a lane between. */
    private static int[] target(TramRules.Ground ground, Spot stop) {
        int x = stop.pos().getX();
        int z = stop.pos().getZ();
        int dx = Turn.dx(stop.turn());
        int dz = Turn.dz(stop.turn());
        boolean lane = ground.isWay(x + dx, z + dz) && ground.isWay(x + 2 * dx, z + 2 * dz)
                && ground.heightAt(x + 2 * dx, z + 2 * dz) != Paths.UNUSABLE;
        int far = lane ? 2 : 1;
        return new int[] {x + far * dx, z + far * dz};
    }

    /** Makes this the line: queues its track, and turns track no longer needed into plain paving. */
    static void relay(ServerLevel level, Colony colony, ColonyStreets.Account account, List<TramRules.Rail> rails) {
        Trams.forget(colony.colonyId());
        List<Piece> line = new ArrayList<>(rails.size());
        Set<Long> places = new HashSet<>();
        Set<Long> columns = new HashSet<>();
        for (TramRules.Rail rail : rails) {
            Piece piece = new Piece(StreetPart.TRACK, BlockPos.asLong(rail.x(), rail.y(), rail.z()),
                    rail.shape().ordinal());
            line.add(piece);
            places.add(piece.pos());
            columns.add(piece.column());
        }
        List<Piece> paving = new ArrayList<>();
        for (Piece old : account.line) {
            if (places.contains(old.pos())) {
                continue;
            }
            account.queue.removeIf(waiting -> waiting.pos() == old.pos() && waiting.part() == StreetPart.TRACK);
            Piece standing = account.built.get(old.pos());
            if (standing != null && standing.part() == StreetPart.TRACK) {
                TrackShape shape = TrackShape.byNumber(old.turn());
                paving.add(new Piece(StreetPart.DECK, old.pos(), shape.ramp() ? shape.to() : Turn.FLAT, Piece.STONE));
            }
        }
        // Stairs, lamps and signs that would stand in the way of the car go back into storage.
        for (Collection<Piece> pieces : List.of(List.copyOf(account.built.values()), List.copyOf(account.queue))) {
            for (Piece piece : pieces) {
                boolean inTheWay = piece.part() == StreetPart.STEP || piece.part().blocks();
                if (inTheWay && columns.contains(piece.column()) && !places.contains(piece.pos())) {
                    StreetWork.takeUp(level, colony, account, piece);
                }
            }
        }
        account.line = List.copyOf(line);
        account.addAll(paving);
        account.addAll(line);
    }

    // --- stops of the colony's own ---------------------------------------------------------------

    /** Picks two or three stops far apart on the streets, and one at every connection to another mod. */
    private static boolean pick(ServerLevel level, Colony colony, ColonyStreets.Account account, Memory memory) {
        List<BlockPos> middles = new ArrayList<>();
        for (ColonyStreets.Middle middle : account.middles.values()) {
            BlockPos pos = BlockPos.of(middle.pos);
            if (middle.done >= StreetRules.WIDE) {
                if (!level.isLoaded(pos)) {
                    return false; // wait until the whole street can be seen
                }
                middles.add(pos);
            }
        }
        if (middles.size() < APART) {
            return false;
        }
        StreetGround ground = ground(level, colony);
        BlockPos beacon = colony.beaconPos();
        middles.sort(Comparator.comparingInt(pos -> far(pos, beacon)));
        Spot hub = first(ground, account, middles);
        if (hub == null) {
            return false;
        }
        List<BlockPos> away = new ArrayList<>(middles);
        away.sort(Comparator.comparingInt((BlockPos pos) -> far(pos, hub.pos())).reversed());
        List<Spot> stops = List.of();
        int tries = 0;
        for (BlockPos pos : away) {
            if (far(pos, hub.pos()) < APART || tries >= TRIES) {
                break;
            }
            Spot end = spotAt(ground, account, pos);
            if (end == null) {
                continue;
            }
            tries++;
            if (!layout(ground, colony, List.of(hub, end)).isEmpty()) {
                stops = List.of(hub, end);
                break;
            }
        }
        if (stops.isEmpty()) {
            return false;
        }
        Spot one = stops.get(1);
        tries = 0;
        for (BlockPos pos : away) {
            if (far(pos, hub.pos()) < APART || tries >= TRIES / 2) {
                break;
            }
            Spot other = far(pos, one.pos()) >= APART ? spotAt(ground, account, pos) : null;
            if (other == null) {
                continue;
            }
            tries++;
            List<Spot> three = List.of(other, hub, one);
            if (!layout(ground, colony, three).isEmpty()) {
                stops = three;
                break;
            }
        }
        for (Found found : memory.links) {
            stops = connect(ground, colony, account, stops, found, middles);
        }
        for (Spot stop : stops) {
            account.add(new Piece(StreetPart.STOP, stop.pos().asLong(), stop.turn()));
            account.stops.add(stop.pos().asLong());
        }
        account.touch();
        return true;
    }

    /** The same stops with one more near a connection, or unchanged when that does not work out. */
    private static List<Spot> connect(StreetGround ground, Colony colony, ColonyStreets.Account account, List<Spot> stops,
            Found found, List<BlockPos> middles) {
        for (Spot stop : stops) {
            if (far(stop.pos(), found.pos()) <= SERVES) {
                return stops;
            }
        }
        List<BlockPos> near = new ArrayList<>(middles);
        near.removeIf(pos -> far(pos, found.pos()) > SERVES);
        near.sort(Comparator.comparingInt(pos -> far(pos, found.pos())));
        Spot spot = first(ground, account, near);
        if (spot == null) {
            return stops;
        }
        List<Spot> more = new ArrayList<>(stops);
        more.add(TramRules.insertAt(columns(stops), spot.pos().getX(), spot.pos().getZ()), spot);
        return layout(ground, colony, more).isEmpty() ? stops : more;
    }

    private static List<int[]> columns(List<Spot> stops) {
        List<int[]> out = new ArrayList<>();
        for (Spot stop : stops) {
            out.add(new int[] {stop.pos().getX(), stop.pos().getZ()});
        }
        return out;
    }

    static int far(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getZ() - b.getZ());
    }

    @Nullable
    private static Spot first(StreetGround ground, ColonyStreets.Account account, List<BlockPos> cells) {
        for (int i = 0; i < Math.min(cells.size(), 64); i++) {
            Spot spot = spotAt(ground, account, cells.get(i));
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    /** A free place for a stop beside a street cell, looking at it over the lane, or null. */
    @Nullable
    static Spot spotAt(StreetGround ground, ColonyStreets.Account account, BlockPos cell) {
        int x = cell.getX();
        int z = cell.getZ();
        int height = ground.heightAt(x, z);
        if (height == Paths.UNUSABLE || !ground.isPath(x, z) || account.stairs().contains(Paths.pack(x, z))) {
            return null;
        }
        for (int turn = 0; turn < 4; turn++) {
            int dx = Turn.dx(turn);
            int dz = Turn.dz(turn);
            int far = ground.isPath(x + dx, z + dz) ? 2 : 1;
            int sx = x + far * dx;
            int sz = z + far * dz;
            if (far == 1 && ground.isPath(x - dx, z - dz) || ground.isPath(sx, sz) || ground.heightAt(sx, sz) != height
                    || far == 2 && ground.heightAt(x + dx, z + dz) != height) {
                continue; // with one lane only on the far side the stop would look over the street at it
            }
            BlockPos pos = new BlockPos(sx, height, sz);
            if (ground.colony.contains(pos) && account.at(pos.asLong()) == null
                    && WorkSiteWork.mayTake(ground.level, pos) && WorkSiteWork.mayTake(ground.level, pos.above())) {
                return new Spot(pos, Turn.opposite(turn));
            }
        }
        return null;
    }

    // --- other mods ------------------------------------------------------------------------------------

    /** Stations, harbours and spaceports in the loaded part of the claim, one of each kind: the one nearest the beacon. */
    private static List<Found> look(ServerLevel level, Colony colony) {
        if (!NeroColoniesConfig.TRAMS_ENABLED.get()) {
            return List.of();
        }
        BlockPos beacon = colony.beaconPos();
        int radius = colony.claimRadius();
        Map<Link, BlockPos> best = new HashMap<>();
        for (int cx = beacon.getX() - radius >> 4; cx <= beacon.getX() + radius >> 4; cx++) {
            for (int cz = beacon.getZ() - radius >> 4; cz <= beacon.getZ() + radius >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    BlockState state = entity.getBlockState();
                    for (Link link : Link.values()) {
                        BlockPos pos = entity.getBlockPos();
                        if (state.is(link.tag) && colony.contains(pos)
                                && (!best.containsKey(link) || far(pos, beacon) < far(best.get(link), beacon))) {
                            best.put(link, pos.immutable());
                        }
                    }
                }
            }
        }
        List<Found> out = new ArrayList<>();
        for (Link link : Link.values()) {
            if (best.containsKey(link)) {
                out.add(new Found(link, best.get(link)));
            }
        }
        return List.copyOf(out);
    }
}
