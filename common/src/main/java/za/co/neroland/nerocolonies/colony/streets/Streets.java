package za.co.neroland.nerocolonies.colony.streets;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyPaths;
import za.co.neroland.nerocolonies.colony.ColonyProgress;
import za.co.neroland.nerocolonies.colony.ColonyStage;
import za.co.neroland.nerocolonies.colony.ColonyStyles;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.PathWork;
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;
import za.co.neroland.nerocolonies.content.Blueprint;

/**
 * A colony's streets, bridges and trams in the world (since 2.0.0): what the rest of the mod calls. Paths that
 * many Nerans walk become three blocks wide and later get kerbs, lamps and signs; a way that has to cross water, a
 * gap or a steep slope gets a bridge or a stairway. The plans are made here, {@link StreetWork} lays the blocks and
 * {@link Trams} runs the cars. Nothing here ever loads a chunk.
 */
public final class Streets {

    /** Cells of a street turned into their lanes and kerbs per colony cycle. */
    private static final int WIDEN_PER_CYCLE = 8;
    private static final int CHECKS_PER_CYCLE = 64;
    private static final int CROSSING_NODES = 6000;
    /** How much longer than the straight line a walk round has to be before a bridge is thought of. */
    private static final int DETOUR = 24;
    private static final int JOIN = 3;
    /** How much wide street a colony has before its Porters get handcarts. */
    private static final int HANDCART_STREET = 12;
    private static final int PILLAR_EVERY = 5;
    private static final int PILLAR_DEPTH = 12;
    private static final int STAIRWAY_DEPTH = 6;
    private static final int DAY = 24_000;

    /** What is only known while the server runs. */
    private static final class Memory {
        final Footfall steps = new Footfall();
        int cursor;
        boolean retried;
        int signCursor;
    }

    private static final Map<UUID, Memory> MEMORY = new ConcurrentHashMap<>();

    private Streets() {
    }

    // --- life ------------------------------------------------------------------------

    /** Forgets a colony that is gone. Its streets stay in the world as ordinary blocks. */
    public static void forget(MinecraftServer server, UUID colony) {
        ColonyStreets.get(server).remove(colony);
        MEMORY.remove(colony);
        StreetWork.forget(colony);
        Trams.forgetAll(colony);
    }

    public static void retainOnly(MinecraftServer server, Set<UUID> alive) {
        ColonyStreets.get(server).retainOnly(alive);
    }

    public static void clearCaches() {
        MEMORY.clear();
        StreetWork.clearCaches();
        Trams.clearCaches();
        StreetPlanner.clearCaches();
    }

    private static Memory memory(UUID colony) {
        return MEMORY.computeIfAbsent(colony, id -> new Memory());
    }

    /** Whether this colony's Porters push handcarts: it has a wide street and handcarts are on. */
    public static boolean handcarts(MinecraftServer server, UUID colony) {
        ColonyStreets.Account account = NeroColoniesConfig.HANDCARTS_ENABLED.get()
                ? ColonyStreets.get(server).peek(colony) : null;
        return account != null && account.streets(StreetRules.WIDE) >= HANDCART_STREET;
    }

    /** Whether blocks already planned may be laid now; unlike new plans, also while something is under construction. */
    static boolean mayWork(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        return server != null && level.dimension().equals(colony.dimension())
                && !ColonyLife.isSandbox(server, colony.colonyId()) && Construction.workBlocker(colony) == null;
    }

    /** One colony cycle. */
    public static void tick(ServerLevel level, Colony colony) {
        if (!mayWork(level, colony)) {
            return;
        }
        MinecraftServer server = level.getServer();
        UUID id = colony.colonyId();
        ColonyStreets store = ColonyStreets.get(server);
        Memory memory = memory(id);
        memory.steps.day(level.getGameTime(), DAY);
        boolean planning = PathWork.active(level, colony);
        if (planning && !memory.retried && NeroColoniesConfig.BRIDGES_ENABLED.get()) {
            memory.retried = true;
            ColonyPaths.Network network = ColonyPaths.get(server).peek(id);
            if (network != null && network.retryUnreachable()) {
                ColonyPaths.get(server).touch(); // a building nobody could reach may get a bridge
            }
        }
        ColonyStage stage = ColonyProgress.stage(server, colony);
        if (NeroColoniesConfig.STREETS_ENABLED.get() && planning) {
            busy(level, colony, store, memory, stage);
        }
        ColonyStreets.Account account = store.peek(id);
        if (account == null && !Trams.wantsLine(stage)) {
            return;
        }
        account = store.account(id);
        boolean changed = check(level, colony, account, memory);
        if (planning || hasDrawn(account)) {
            changed |= widen(level, colony, account);
        }
        if (planning && NeroColoniesConfig.STREETS_ENABLED.get()) {
            changed |= sign(level, colony, account, memory);
        }
        changed |= Trams.cycle(level, colony, account, stage);
        changed |= StreetWork.cycle(level, colony, account);
        if (changed) {
            store.setDirty();
        }
    }

    private static boolean hasDrawn(ColonyStreets.Account account) {
        for (ColonyStreets.Middle middle : account.middles.values()) {
            if (middle.drawn && middle.done < middle.want) {
                return true;
            }
        }
        return false;
    }

    // --- walls ------------------------------------------------------------------------------

    /** The height somebody walks at, per packed column of a street; a wall may stand on any of them. */
    public static Map<Long, Integer> heights(MinecraftServer server, UUID colony) {
        Map<Long, Integer> out = new HashMap<>();
        ColonyPaths.Network network = ColonyPaths.get(server).peek(colony);
        if (network != null) {
            for (Long light : network.lit()) {
                out.put(Paths.pack(BlockPos.getX(light), BlockPos.getZ(light)), BlockPos.getY(light));
            }
        }
        ColonyStreets.Account account = ColonyStreets.get(server).peek(colony);
        if (account != null) {
            out.putAll(account.walk());
            List<Piece> pieces = new ArrayList<>(account.built.values());
            pieces.addAll(account.queue);
            for (Piece piece : pieces) {
                if (piece.part() == StreetPart.LAMP || piece.part() == StreetPart.SIGN) {
                    out.put(piece.column(), piece.at().getY());
                }
            }
        }
        return out;
    }

    /** Packed columns of a street that no wall may stand on: railings, bridge pillars and tram stops. */
    public static Set<Long> keepClear(MinecraftServer server, UUID colony) {
        ColonyStreets.Account account = ColonyStreets.get(server).peek(colony);
        Set<Long> out = new HashSet<>();
        if (account != null) {
            out.addAll(account.taken());
            out.removeAll(heights(server, colony).keySet());
        }
        return out;
    }

    /** Packed columns of everything Nerans and trams go along. */
    public static Set<Long> ways(MinecraftServer server, UUID colony) {
        Set<Long> out = new HashSet<>();
        ColonyPaths.Network network = ColonyPaths.get(server).peek(colony);
        if (network != null) {
            for (Collection<Long> cells : List.of(network.laid(), network.pending())) {
                for (Long cell : cells) {
                    out.add(Paths.pack(BlockPos.getX(cell), BlockPos.getZ(cell)));
                }
            }
        }
        ColonyStreets.Account account = ColonyStreets.get(server).peek(colony);
        if (account != null) {
            out.addAll(account.ways());
        }
        return out;
    }

    /** Lamps, signs and path lights on these columns go back into storage, because a wall is to stand there. */
    public static void makeWay(ServerLevel level, Colony colony, Set<Long> columns) {
        ColonyPaths.Network network = ColonyPaths.get(level.getServer()).peek(colony.colonyId());
        if (network != null) {
            for (Long light : List.copyOf(network.lit())) {
                int x = BlockPos.getX(light);
                int z = BlockPos.getZ(light);
                if (columns.contains(Paths.pack(x, z)) && level.isLoaded(BlockPos.of(light))) {
                    lightAway(level, colony, network, x, BlockPos.getY(light), z);
                    ColonyPaths.get(level.getServer()).touch();
                }
            }
        }
        ColonyStreets store = ColonyStreets.get(level.getServer());
        ColonyStreets.Account account = store.peek(colony.colonyId());
        if (account == null) {
            return;
        }
        List<Piece> pieces = new ArrayList<>(account.built.values());
        pieces.addAll(account.queue);
        for (Piece piece : pieces) {
            if ((piece.part() == StreetPart.LAMP || piece.part() == StreetPart.SIGN)
                    && columns.contains(piece.column())) {
                StreetWork.takeUp(level, colony, account, piece);
                store.setDirty();
            }
        }
    }

    // --- footfall -------------------------------------------------------------------------

    /** A Neran has stepped onto another cell of the colony's paths. */
    public static void step(UUID colony, int x, int z) {
        memory(colony).steps.step(Paths.pack(x, z));
    }

    /** Steps counted lately on a column, lanes counted to their own middle. */
    static int steps(UUID colony, int x, int z) {
        Memory memory = MEMORY.get(colony);
        return memory == null ? 0 : memory.steps.at(Paths.pack(x, z));
    }

    /** Makes streets of the paths that have become busy. */
    private static void busy(ServerLevel level, Colony colony, ColonyStreets store, Memory memory, ColonyStage stage) {
        int allowed = StreetRules.allowed(stage);
        int busy = NeroColoniesConfig.BUSY_PATH_STEPS.get();
        if (allowed <= 0 || memory.steps.all().isEmpty()) {
            return;
        }
        ColonyStreets.Account account = store.peek(colony.colonyId());
        Set<Long> lanes = account == null ? Set.of() : account.lanes;
        Map<Long, Integer> totals = new HashMap<>();
        for (Map.Entry<Long, Integer> entry : memory.steps.all().entrySet()) {
            long column = entry.getKey();
            if (!lanes.contains(column)) {
                totals.merge(column, entry.getValue(), Integer::sum);
                continue;
            }
            // Somebody in a lane walks on the street beside it.
            for (int[] side : StreetRules.lanes()) {
                long beside = Paths.pack(Paths.unpackX(column) + side[0], Paths.unpackZ(column) + side[1]);
                if (account.middles.containsKey(beside)) {
                    totals.merge(beside, entry.getValue(), Integer::sum);
                    break;
                }
            }
        }
        Map<Long, Integer> wanted = new HashMap<>();
        for (Map.Entry<Long, Integer> entry : totals.entrySet()) {
            int level2 = Math.min(allowed, StreetRules.earned(entry.getValue(), busy));
            if (level2 > 0) {
                wanted.put(entry.getKey(), level2);
            }
        }
        if (wanted.isEmpty()) {
            return;
        }
        ColonyPaths.Network network = ColonyPaths.get(level.getServer()).peek(colony.colonyId());
        if (network == null) {
            return;
        }
        Map<Long, Long> cells = new HashMap<>();
        for (Long cell : network.laid()) {
            cells.put(Paths.pack(BlockPos.getX(cell), BlockPos.getZ(cell)), cell);
        }
        if (account != null) {
            for (Long way : account.ways()) {
                cells.putIfAbsent(way, BlockPos.asLong(Paths.unpackX(way), account.walk().getOrDefault(way, 1) - 1,
                        Paths.unpackZ(way)));
            }
        }
        // The few quiet cells between busy ones come along, so that a street has no gaps.
        for (Map.Entry<Long, Integer> entry : List.copyOf(wanted.entrySet())) {
            Deque<long[]> next = new ArrayDeque<>();
            next.add(new long[] {entry.getKey(), 0});
            Set<Long> seen = new HashSet<>(Set.of(entry.getKey()));
            while (!next.isEmpty()) {
                long[] at = next.poll();
                for (int turn = 0; turn < 4; turn++) {
                    long beside = Paths.pack(Paths.unpackX(at[0]) + Turn.dx(turn), Paths.unpackZ(at[0]) + Turn.dz(turn));
                    if (!cells.containsKey(beside) || lanes.contains(beside) || !seen.add(beside)) {
                        continue;
                    }
                    wanted.merge(beside, entry.getValue(), Math::max);
                    if (at[1] + 1 < JOIN) {
                        next.add(new long[] {beside, at[1] + 1});
                    }
                }
            }
        }
        boolean changed = false;
        for (Map.Entry<Long, Integer> entry : wanted.entrySet()) {
            Long cell = cells.get(entry.getKey());
            if (cell == null) {
                continue;
            }
            if (account == null) {
                account = store.account(colony.colonyId());
            }
            changed |= want(account, cell, entry.getValue(), false);
        }
        if (changed) {
            account.touch();
            store.setDirty();
        }
    }

    static boolean want(ColonyStreets.Account account, long cell, int level, boolean drawn) {
        long column = Paths.pack(BlockPos.getX(cell), BlockPos.getZ(cell));
        ColonyStreets.Middle middle = account.middles.get(column);
        if (middle == null) {
            if (account.middles.size() >= ColonyStreets.MAX_MIDDLES) {
                return false;
            }
            account.middles.put(column, new ColonyStreets.Middle(cell, level, 0, drawn));
            account.lanes.remove(column);
            return true;
        }
        boolean changed = middle.want < level || drawn && !middle.drawn;
        middle.want = Math.max(middle.want, level);
        middle.drawn |= drawn;
        return changed;
    }

    // --- widening --------------------------------------------------------------------------

    private static boolean widen(ServerLevel level, Colony colony, ColonyStreets.Account account) {
        List<ColonyStreets.Middle> due = new ArrayList<>();
        for (ColonyStreets.Middle middle : account.middles.values()) {
            if (middle.done < middle.want && (middle.drawn || NeroColoniesConfig.STREETS_ENABLED.get())
                    && level.isLoaded(BlockPos.of(middle.pos))) {
                due.add(middle);
            }
        }
        if (due.isEmpty() || account.queue.size() > ColonyStreets.MAX_QUEUE / 2) {
            return false;
        }
        BlockPos beacon = colony.beaconPos();
        due.sort(Comparator.comparingDouble(middle -> BlockPos.of(middle.pos).distSqr(beacon)));
        MinecraftServer server = level.getServer();
        ColonyPaths paths = ColonyPaths.get(server);
        ColonyPaths.Network network = paths.network(colony.colonyId());
        StreetGround ground = new StreetGround(level, colony, null, Integer.MIN_VALUE / 2, 0);
        boolean changed = false;
        int done = 0;
        for (ColonyStreets.Middle middle : due) {
            if (done++ >= WIDEN_PER_CYCLE || network.pendingRoom() < 16) {
                break;
            }
            int x = BlockPos.getX(middle.pos);
            int z = BlockPos.getZ(middle.pos);
            int height = ground.heightAt(x, z);
            if (height == Paths.UNUSABLE || !ground.isPath(x, z)) {
                if (!ground.missingChunk()) {
                    account.middles.remove(middle.column()); // nothing to walk on here any more
                    account.touch();
                    changed = true;
                }
                continue;
            }
            if (middle.want >= StreetRules.WIDE && middle.done < StreetRules.WIDE) {
                lanes(level, colony, account, network, ground, x, z, height);
            }
            if (middle.want >= StreetRules.STREET) {
                edge(level, colony, account, network, ground, x, z, height);
            }
            middle.done = middle.want;
            account.touch();
            changed = true;
        }
        if (changed) {
            paths.touch();
        }
        return changed;
    }

    /** The eight blocks around a street's middle become path as well; beside a stair they become stairs. */
    private static void lanes(ServerLevel level, Colony colony, ColonyStreets.Account account,
            ColonyPaths.Network network, StreetGround ground, int x, int z, int height) {
        if (bridge(account, x, z)) {
            return; // a bridge is as wide as it was built
        }
        Piece step = stairAt(account, x, height - 1, z);
        for (int[] side : StreetRules.lanes()) {
            int lx = x + side[0];
            int lz = z + side[1];
            int beside = ground.heightAt(lx, lz);
            if (beside == Paths.UNUSABLE || ground.isPath(lx, lz)) {
                continue;
            }
            long column = Paths.pack(lx, lz);
            if (step != null) {
                boolean across = side[0] * Turn.dx(step.turn()) + side[1] * Turn.dz(step.turn()) == 0;
                int up = ground.heightAt(lx + Turn.dx(step.turn()), lz + Turn.dz(step.turn()));
                if (across && beside == height - 1 && up == height) {
                    account.add(new Piece(StreetPart.STEP, BlockPos.asLong(lx, beside, lz), step.turn()));
                    network.addPending(BlockPos.asLong(lx, beside - 1, lz));
                    account.lanes.add(column);
                    continue;
                }
            }
            if (Math.abs(beside - height) > 1) {
                continue;
            }
            lightAway(level, colony, network, lx, beside, lz);
            for (Piece piece : account.taken().contains(column) ? List.copyOf(account.built.values())
                    : List.<Piece>of()) {
                // A lamp or a sign of the street as it was stands in the way of the wider one.
                if (piece.column() == column && piece.part().blocks()) {
                    StreetWork.takeUp(level, colony, account, piece);
                }
            }
            if (network.addPending(BlockPos.asLong(lx, beside - 1, lz)) && account.lanes.size() < 8192) {
                account.lanes.add(column);
            }
        }
    }

    private static boolean bridge(ColonyStreets.Account account, int x, int z) {
        Integer walk = account.walk().get(Paths.pack(x, z));
        Piece piece = walk == null ? null : account.at(BlockPos.asLong(x, walk - 1, z));
        return piece != null && piece.part() == StreetPart.DECK;
    }

    @Nullable
    private static Piece stairAt(ColonyStreets.Account account, int x, int y, int z) {
        Piece piece = account.at(BlockPos.asLong(x, y, z));
        return piece != null && piece.part() == StreetPart.STEP ? piece : null;
    }

    /** A path light on a cell the street needs goes back to storage; the street gets lamps of its own. */
    private static void lightAway(ServerLevel level, Colony colony, ColonyPaths.Network network, int x, int y, int z) {
        BlockPos spot = new BlockPos(x, y, z);
        if (!network.lit().contains(spot.asLong())) {
            return;
        }
        for (BlockPos pos : List.of(spot.above(), spot)) {
            net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
            if (za.co.neroland.nerocolonies.colony.WorkSiteWork.isLight(state)
                    || state.getBlock() instanceof net.minecraft.world.level.block.FenceBlock) {
                Construction.breakToStorage(level, colony, pos, state);
            }
        }
        network.lit().remove(Long.valueOf(spot.asLong()));
    }

    /** Kerbs beside a street, and a lamp on one where it is dark. */
    private static void edge(ServerLevel level, Colony colony, ColonyStreets.Account account,
            ColonyPaths.Network network, StreetGround ground, int x, int z, int height) {
        if (bridge(account, x, z) || stairAt(account, x, height - 1, z) != null) {
            return;
        }
        Set<Long> middles = account.middleColumns();
        List<int[]> lamps = new ArrayList<>();
        for (Long light : network.lit()) {
            lamps.add(new int[] {BlockPos.getX(light), BlockPos.getZ(light)});
        }
        for (Piece piece : account.queue) {
            if (piece.part() == StreetPart.LAMP) {
                lamps.add(new int[] {piece.at().getX(), piece.at().getZ()});
            }
        }
        for (int[] side : StreetRules.kerbs()) {
            int kx = x + side[0];
            int kz = z + side[1];
            int beside = ground.heightAt(kx, kz);
            if (beside == Paths.UNUSABLE || Math.abs(beside - height) > 1 || account.taken().contains(Paths.pack(kx, kz))
                    || !StreetRules.kerb(middles, ground.paths(), kx, kz)) {
                continue;
            }
            account.add(new Piece(StreetPart.KERB, BlockPos.asLong(kx, beside - 1, kz), Turn.FLAT));
            boolean straight = side[0] == 0 || side[1] == 0;
            if (straight && beside == height && StreetRules.lamp(lamps, kx, kz)
                    && level.getBlockState(new BlockPos(kx, beside, kz)).getCollisionShape(level,
                            new BlockPos(kx, beside, kz)).isEmpty()) {
                account.add(new Piece(StreetPart.LAMP, BlockPos.asLong(kx, beside, kz), Turn.FLAT));
                lamps.add(new int[] {kx, kz});
            }
        }
    }

    // --- signs --------------------------------------------------------------------------------

    /** One sign per cycle: where the way to a building leaves a street, on a kerb beside the corner. */
    private static boolean sign(ServerLevel level, Colony colony, ColonyStreets.Account account, Memory memory) {
        ColonyConstruction.Plan plan = ColonyConstruction.get(level.getServer()).peek(colony.colonyId());
        if (plan == null || account.streets(StreetRules.STREET) == 0) {
            return false;
        }
        boolean changed = false;
        Set<Long> standing = new HashSet<>();
        for (ColonyConstruction.Structure structure : plan.structures()) {
            standing.add(structure.origin().asLong());
        }
        Set<Long> named = new HashSet<>();
        for (Piece piece : List.copyOf(account.built.values())) {
            if (piece.part() == StreetPart.SIGN) {
                if (standing.contains(piece.about())) {
                    named.add(piece.about());
                } else {
                    StreetWork.takeUp(level, colony, account, piece); // that building is gone, or has moved
                    changed = true;
                }
            }
        }
        for (Piece piece : account.queue) {
            if (piece.part() == StreetPart.SIGN) {
                return changed;
            }
        }
        List<ColonyConstruction.Structure> all = plan.structures();
        for (int n = 0; n < Math.min(4, all.size()); n++) {
            ColonyConstruction.Structure structure = all.get(Math.floorMod(memory.signCursor++, all.size()));
            long origin = structure.origin().asLong();
            if (named.contains(origin)) {
                continue;
            }
            Blueprint look = ColonyStyles.look(level.getServer(), structure.blueprint(), structure.styleOrNull());
            if (look == null) {
                continue;
            }
            Piece found = signFor(level, account, PathWork.startOf(structure, look), origin);
            if (found != null) {
                account.add(found);
                return true;
            }
        }
        return changed;
    }

    /** Follows the paths from a building's door to the first street, and picks a kerb there. */
    @Nullable
    private static Piece signFor(ServerLevel level, ColonyStreets.Account account, BlockPos door, long origin) {
        ColonyPaths.Network network = ColonyPaths.get(level.getServer()).peek(account.colony());
        if (network == null) {
            return null;
        }
        Set<Long> paths = new HashSet<>(account.ways());
        for (Long cell : network.laid()) {
            paths.add(Paths.pack(BlockPos.getX(cell), BlockPos.getZ(cell)));
        }
        Deque<Long> next = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        next.add(Paths.pack(door.getX(), door.getZ()));
        seen.add(next.peek());
        while (!next.isEmpty() && seen.size() < 600) {
            long at = next.poll();
            ColonyStreets.Middle middle = account.middles.get(at);
            if (middle != null && middle.done >= StreetRules.STREET) {
                return signAt(level, account, Paths.unpackX(at), Paths.unpackZ(at), origin);
            }
            for (int turn = 0; turn < 4; turn++) {
                long beside = Paths.pack(Paths.unpackX(at) + Turn.dx(turn), Paths.unpackZ(at) + Turn.dz(turn));
                if (paths.contains(beside) && seen.add(beside)) {
                    next.add(beside);
                }
            }
        }
        return null;
    }

    @Nullable
    private static Piece signAt(ServerLevel level, ColonyStreets.Account account, int x, int z, long origin) {
        Piece best = null;
        int bestFar = Integer.MAX_VALUE;
        Set<Long> posts = new HashSet<>();
        for (Piece piece : account.built.values()) {
            if (piece.part() == StreetPart.SIGN) {
                for (int ox = -1; ox <= 1; ox++) { // one sign does not hide the next
                    for (int oz = -1; oz <= 1; oz++) {
                        posts.add(Paths.pack(piece.at().getX() + ox, piece.at().getZ() + oz));
                    }
                }
            } else if (piece.part().blocks()) {
                posts.add(piece.column());
            }
        }
        for (Piece piece : account.built.values()) {
            if (piece.part() != StreetPart.KERB) {
                continue;
            }
            int dx = piece.at().getX() - x;
            int dz = piece.at().getZ() - z;
            int far = Math.max(Math.abs(dx), Math.abs(dz));
            BlockPos over = piece.at().above();
            if (far < 2 || far > 5 || far >= bestFar || posts.contains(piece.column()) || account.at(over.asLong()) != null
                    || !level.isLoaded(over)
                    || !za.co.neroland.nerocolonies.colony.WorkSiteWork.mayTake(level, over)) {
                continue;
            }
            bestFar = far;
            // The boards stand across the street, so that both ways along it can read them.
            int facing = along(account, x, z);
            best = new Piece(StreetPart.SIGN, over.asLong(), facing, origin);
        }
        return best;
    }

    /** The way a street runs at one of its middles. */
    private static int along(ColonyStreets.Account account, int x, int z) {
        boolean eastWest = account.middles.containsKey(Paths.pack(x + 1, z))
                || account.middles.containsKey(Paths.pack(x - 1, z));
        return eastWest ? Turn.EAST : Turn.SOUTH;
    }

    // --- repairs ----------------------------------------------------------------------------------

    /** Looks over some of the standing blocks: one dug up is laid again, one built over is let go. */
    private static boolean check(ServerLevel level, Colony colony, ColonyStreets.Account account, Memory memory) {
        if (account.built.isEmpty()) {
            return false;
        }
        List<Piece> all = new ArrayList<>(account.built.values());
        boolean changed = false;
        for (int n = 0; n < Math.min(CHECKS_PER_CYCLE, all.size()); n++) {
            Piece piece = all.get(Math.floorMod(memory.cursor++, all.size()));
            BlockPos pos = piece.at();
            if (!level.isLoaded(pos) || StreetWork.stands(level, piece)) {
                continue;
            }
            account.built.remove(piece.pos());
            account.touch();
            changed = true;
            if (piece.part() == StreetPart.STOP) {
                continue; // a stop somebody took away is meant to be gone (Trams notices)
            }
            if (StreetWork.gone(level, piece) && colony.contains(pos)) {
                account.add(piece);
            }
        }
        return changed;
    }

    // --- ways over water, gaps and slopes ------------------------------------------------------------

    /**
     * Called with a building's route before it is laid: where there is none, or only a long way round, a way with
     * a bridge or a stairway is planned instead.
     *
     * @return whether such a way is planned now
     */
    public static boolean planCrossing(ServerLevel level, Colony colony, ColonyPaths.Network network,
            PathWork.LevelGround base, List<Paths.Column> route, BlockPos start) {
        if (!NeroColoniesConfig.BRIDGES_ENABLED.get()) {
            return false;
        }
        BlockPos beacon = colony.beaconPos();
        int straight = Math.abs(start.getX() - beacon.getX()) + Math.abs(start.getZ() - beacon.getZ());
        if (!route.isEmpty() && route.size() <= 2 * straight + DETOUR) {
            return false;
        }
        StreetGround ground = new StreetGround(level, colony, base, start.getX(), start.getZ());
        List<Crossings.Cell> way = search(colony, ground, start, beacon, Paths.GOAL_RADIUS);
        if (way.isEmpty() || route.isEmpty() && ground.missingChunk()) {
            return false;
        }
        if (way.stream().noneMatch(Crossings.Cell::bridge)) {
            return false;
        }
        if (!route.isEmpty()) {
            List<Crossings.Cell> round = new ArrayList<>();
            for (Paths.Column column : route) {
                round.add(new Crossings.Cell(column.x(), column.z(), base.heightAt(column.x(), column.z()), false,
                        Turn.FLAT, Turn.FLAT));
            }
            if (Crossings.cost(way, ground) >= Crossings.cost(round, ground)) {
                return false;
            }
        }
        return layWay(level, colony, network, ground, way);
    }

    /** The height at which a way with bridges and stairways comes to the beacon, or {@link Paths#UNUSABLE} without one. */
    public static int crossingEnd(ServerLevel level, Colony colony, PathWork.LevelGround base, BlockPos start) {
        if (!NeroColoniesConfig.BRIDGES_ENABLED.get()) {
            return Paths.UNUSABLE;
        }
        List<Crossings.Cell> way = search(colony, new StreetGround(level, colony, base, start.getX(), start.getZ()), start,
                colony.beaconPos(), Paths.GOAL_RADIUS);
        return way.isEmpty() ? Paths.UNUSABLE : way.get(way.size() - 1).walk();
    }

    static List<Crossings.Cell> search(Colony colony, StreetGround ground, BlockPos from, BlockPos to, int reach) {
        BlockPos beacon = colony.beaconPos();
        int radius = colony.claimRadius();
        int span = NeroColoniesConfig.BRIDGES_ENABLED.get() ? NeroColoniesConfig.MAX_BRIDGE_LENGTH.get() : 0;
        return Crossings.route(ground, from.getX(), from.getZ(), to.getX(), to.getZ(), reach, beacon.getX() - radius,
                beacon.getZ() - radius, beacon.getX() + radius, beacon.getZ() + radius, span, CROSSING_NODES);
    }

    /** Puts stairs where a footpath just planned goes up by a block. */
    public static void planSteps(ServerLevel level, Colony colony, PathWork.LevelGround base,
            List<Paths.Column> route) {
        if (!NeroColoniesConfig.BRIDGES_ENABLED.get()) {
            return;
        }
        List<Crossings.Cell> way = new ArrayList<>();
        for (Paths.Column column : route) {
            way.add(new Crossings.Cell(column.x(), column.z(), base.heightAt(column.x(), column.z()), false, Turn.FLAT,
                    Turn.FLAT));
        }
        ColonyStreets store = ColonyStreets.get(level.getServer());
        ColonyStreets.Account known = store.peek(colony.colonyId());
        List<Piece> steps = steps(way, known == null ? Set.of() : known.taken());
        if (!steps.isEmpty()) {
            store.account(colony.colonyId()).addAll(steps);
            store.setDirty();
        }
    }

    /** A stair in every ground column of a way from which it goes on one block higher. */
    static List<Piece> steps(List<Crossings.Cell> way, Set<Long> taken) {
        List<Piece> out = new ArrayList<>();
        for (int i = 0; i < way.size(); i++) {
            Crossings.Cell cell = way.get(i);
            if (cell.bridge() || cell.walk() == Paths.UNUSABLE || taken.contains(Paths.pack(cell.x(), cell.z()))) {
                continue;
            }
            Crossings.Cell before = i > 0 ? way.get(i - 1) : null;
            Crossings.Cell after = i + 1 < way.size() ? way.get(i + 1) : null;
            boolean back = before != null && !before.bridge() && before.walk() == cell.walk() + 1;
            boolean on = after != null && !after.bridge() && after.walk() == cell.walk() + 1;
            if (back == on) {
                continue; // level, or the bottom of a dip with no room for two stairs
            }
            Crossings.Cell up = on ? after : before;
            out.add(new Piece(StreetPart.STEP, BlockPos.asLong(cell.x(), cell.walk(), cell.z()),
                    Turn.between(cell.x(), cell.z(), up.x(), up.z())));
        }
        return out;
    }

    /** Queues a whole way: path on the ground, stairs, and the bridges and stairways on it. */
    static boolean layWay(ServerLevel level, Colony colony, ColonyPaths.Network network, StreetGround ground,
            List<Crossings.Cell> way) {
        ColonyStreets store = ColonyStreets.get(level.getServer());
        ColonyStreets.Account account = store.account(colony.colonyId());
        List<Long> cells = new ArrayList<>();
        for (Crossings.Cell cell : way) {
            if (!cell.bridge() && !ground.isPath(cell.x(), cell.z())) {
                cells.add(BlockPos.asLong(cell.x(), cell.walk() - 1, cell.z()));
            }
        }
        List<Piece> pieces = new ArrayList<>(steps(way, account.taken()));
        for (int i = 0; i < way.size(); i++) {
            if (!way.get(i).bridge()) {
                continue;
            }
            int end = i;
            while (end + 1 < way.size() && way.get(end + 1).bridge() && way.get(end + 1).along() == way.get(i).along()) {
                end++;
            }
            pieces.addAll(span(ground, way.subList(i, end + 1)));
            i = end;
        }
        if (cells.size() > network.pendingRoom() || account.queue.size() + pieces.size() > ColonyStreets.MAX_QUEUE) {
            return false;
        }
        // The way starts at a building and ends at the beacon; the Nerans come from the beacon.
        java.util.Collections.reverse(pieces);
        cells.forEach(network::addPending);
        account.addAll(pieces);
        ColonyPaths.get(level.getServer()).touch();
        store.setDirty();
        return true;
    }

    /** The blocks of one bridge or stairway. */
    private static List<Piece> span(StreetGround ground, List<Crossings.Cell> cells) {
        boolean water = false;
        int depth = 0;
        for (Crossings.Cell cell : cells) {
            water |= ground.water(cell.x(), cell.z());
            depth = Math.max(depth, cell.walk() - 1 - ground.lowest(cell.x(), cell.z()));
        }
        boolean climbs = cells.get(0).walk() != cells.get(cells.size() - 1).walk();
        boolean stairway = !water && climbs && depth <= STAIRWAY_DEPTH;
        boolean wide = !stairway && cells.size() > 3;
        int left = (cells.get(0).along() + 1) & 3;
        List<Piece> out = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            Crossings.Cell cell = cells.get(i);
            int y = cell.walk() - 1;
            out.add(new Piece(StreetPart.DECK, BlockPos.asLong(cell.x(), y, cell.z()), cell.turn(),
                    stairway ? Piece.STONE : 0L));
            if (stairway) {
                for (int fill = y - 1; fill >= ground.lowest(cell.x(), cell.z()); fill--) {
                    out.add(new Piece(StreetPart.FILL, BlockPos.asLong(cell.x(), fill, cell.z()), Turn.FLAT));
                }
                continue;
            }
            boolean pillar = cells.size() > PILLAR_EVERY && i % PILLAR_EVERY == PILLAR_EVERY / 2;
            if (!wide) {
                continue;
            }
            for (int turn : new int[] {left, Turn.opposite(left)}) {
                int x = cell.x() + Turn.dx(turn);
                int z = cell.z() + Turn.dz(turn);
                int lowest = ground.lowest(x, z);
                if (lowest == Paths.UNUSABLE || lowest > y) {
                    continue;
                }
                out.add(new Piece(StreetPart.DECK, BlockPos.asLong(x, y, z), cell.turn()));
                if (cell.turn() == Turn.FLAT) {
                    out.add(new Piece(StreetPart.RAIL, BlockPos.asLong(x, y + 1, z), Turn.FLAT));
                }
                if (pillar) {
                    pillar(ground, out, x, y - 1, z);
                }
            }
        }
        return out;
    }

    private static void pillar(StreetGround ground, List<Piece> out, int x, int top, int z) {
        List<Piece> logs = new ArrayList<>();
        for (int y = top; top - y < PILLAR_DEPTH; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            net.minecraft.world.level.block.state.BlockState state = ground.level.getBlockState(pos);
            if (!state.canBeReplaced() || state.hasBlockEntity()) {
                out.addAll(logs);
                return;
            }
            logs.add(new Piece(StreetPart.PILLAR, pos.asLong(), Turn.FLAT));
        }
    }
}
