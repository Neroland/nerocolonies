package za.co.neroland.nerocolonies.colony.walls;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.ColonyLife;
import za.co.neroland.nerocolonies.colony.ColonyStorageBlocks;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.colony.WorkSiteWork;
import za.co.neroland.nerocolonies.colony.streets.Turn;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * A colony's walls from cycle to cycle (since 2.0.0): laying what waits, putting back what was broken, and making a
 * gate wherever a wall would cut the colony off from something of its own. {@link WallDesk} is where players change
 * them; {@link WallRules} and {@link WallLayout} hold the sums.
 */
public final class Walls {

    private static final int CHECKED = 64;
    private static final int LOOK_AGAIN = 20;
    private static final int ROUNDS = 4;
    private static final int MOST_GATES = 24;
    /** A gate this close along the wall is near enough to walk to. */
    private static final int NEAR_GATE = 12;

    private static final class Memory {
        List<WallPiece> checking = List.of();
        int at;
        int cycles;
        int gatesAt = -1;
    }

    private static final Map<UUID, Memory> MEMORY = new ConcurrentHashMap<>();

    private Walls() {
    }

    // --- life and death ------------------------------------------------------------------------

    public static void forget(MinecraftServer server, UUID colony) {
        ColonyWalls.get(server).remove(colony);
        MEMORY.remove(colony);
        WallWork.forget(colony);
        Alarm.forget(colony);
    }

    public static void retainOnly(MinecraftServer server, Set<UUID> alive) {
        ColonyWalls.get(server).retainOnly(alive);
    }

    public static void clearCaches() {
        MEMORY.clear();
        WallWork.clearCaches();
        Gates.clearCaches();
        Alarm.clearCaches();
        WallPlanner.clearCaches();
    }

    /** Whether this colony works on its walls now. */
    static boolean mayWork(ServerLevel level, Colony colony) {
        MinecraftServer server = level.getServer();
        return server != null && NeroColoniesConfig.WALLS_ENABLED.get()
                && level.dimension().equals(colony.dimension())
                && !ColonyLife.isSandbox(server, colony.colonyId()) && Construction.workBlocker(colony) == null;
    }

    /** One colony cycle. */
    public static void tick(ServerLevel level, Colony colony) {
        if (!mayWork(level, colony)) {
            return;
        }
        ColonyWalls store = ColonyWalls.get(level.getServer());
        ColonyWalls.Account account = store.peek(colony.colonyId());
        if (account == null || account.walls.isEmpty() && account.built.isEmpty()) {
            return;
        }
        Memory memory = MEMORY.computeIfAbsent(colony.colonyId(), id -> new Memory());
        memory.cycles++;
        boolean changed = NeroColoniesConfig.SELF_REPAIR_ENABLED.get() && check(level, colony, account, memory);
        boolean again = memory.cycles % LOOK_AGAIN == 0;
        if (again && !account.refused.isEmpty()) {
            account.refused.clear();
            account.requeue();
        }
        if (memory.gatesAt != account.revision() || again) {
            changed |= openCutOff(level.getServer(), colony, account);
            memory.gatesAt = account.revision();
        }
        changed |= WallWork.cycle(level, colony, account);
        if (changed) {
            store.setDirty();
        }
    }

    /** Looks at some standing blocks: a missing one is laid again, one a player replaced is left alone. */
    private static boolean check(ServerLevel level, Colony colony, ColonyWalls.Account account, Memory memory) {
        if (memory.at >= memory.checking.size()) {
            memory.checking = List.copyOf(account.built.values());
            memory.at = 0;
        }
        boolean changed = false;
        for (int step = 0; step < CHECKED && memory.at < memory.checking.size(); step++) {
            WallPiece piece = memory.checking.get(memory.at++);
            BlockPos pos = piece.at();
            if (!piece.equals(account.built.get(piece.pos())) || !level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (WallWork.matches(level.getServer(), colony.colonyId(), state, piece)) {
                continue;
            }
            account.lost(piece.pos(), WallWork.mayClear(level, pos));
            changed = true;
        }
        return changed;
    }

    // --- gates the colony makes by itself ----------------------------------------------------------

    static WallRules.Box claim(Colony colony) {
        int r = colony.claimRadius();
        return new WallRules.Box(colony.beaconPos().getX() - r, colony.beaconPos().getZ() - r,
                colony.beaconPos().getX() + r, colony.beaconPos().getZ() + r);
    }

    /** Everything a colony has built or works at, as boxes of columns. */
    static List<WallRules.Box> buildings(MinecraftServer server, Colony colony) {
        List<WallRules.Box> out = new ArrayList<>();
        for (ColonyConstruction.PlotRect area : Construction.groundAreas(server, colony.colonyId())) {
            BlockPos at = area.origin();
            out.add(new WallRules.Box(at.getX(), at.getZ(), at.getX() + area.sizeX() - 1,
                    at.getZ() + area.sizeZ() - 1));
        }
        for (ColonyStorageBlocks.Box box : ColonyStorageBlocks.get(server).boxes(colony.colonyId())) {
            if (box.dimension().equals(colony.dimension()) && colony.contains(box.pos())) {
                out.add(new WallRules.Box(box.pos().getX(), box.pos().getZ(), box.pos().getX(), box.pos().getZ()));
            }
        }
        return out;
    }

    /** Makes a gate for every building and store that a wall cuts off from the beacon. */
    static boolean openCutOff(MinecraftServer server, Colony colony, ColonyWalls.Account account) {
        if (account.walls.isEmpty()) {
            return false;
        }
        WallRules.Box claim = claim(colony);
        List<WallRules.Box> places = buildings(server, colony);
        boolean changed = false;
        for (int round = 0; round < ROUNDS; round++) {
            int x = colony.beaconPos().getX();
            int z = colony.beaconPos().getZ();
            List<WallRules.Box> cut = WallRules.cutOff(claim, account.blocked(), x, z, places);
            if (cut.isEmpty()) {
                return changed;
            }
            Set<Long> reached = WallRules.reach(claim, account.blocked(), x, z);
            WallRules.Box place = cut.get(0);
            if (!gateBetween(account, reached, (place.minX() + place.maxX()) / 2,
                    (place.minZ() + place.maxZ()) / 2)) {
                return changed;
            }
            changed = true;
        }
        return changed;
    }

    /** Puts a gate where the reached side meets the other one, as close to a place as it goes. */
    private static boolean gateBetween(ColonyWalls.Account account, Set<Long> reached, int x, int z) {
        Wall best = null;
        int at = -1;
        int least = Integer.MAX_VALUE;
        for (Wall wall : account.walls()) {
            List<Wall.Cell> cells = wall.cells();
            List<Integer> gates = gateIndices(wall, cells);
            for (int i = 0; i < cells.size(); i++) {
                Wall.Cell cell = cells.get(i);
                int far = Math.abs(cell.x() - x) + Math.abs(cell.z() - z);
                boolean in = reached.contains(cell.column(0, 1)) || reached.contains(cell.column(0, 2));
                boolean out = reached.contains(cell.column(0, -1)) || reached.contains(cell.column(0, -2));
                if (far < least && in != out && WallRules.gateFits(cells, wall.ring(), wall.ground(), gates, i)) {
                    least = far;
                    at = i;
                    best = wall;
                }
            }
        }
        return best != null && addGate(account, best, at);
    }

    static List<Integer> gateIndices(Wall wall, List<Wall.Cell> cells) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            if (wall.gates().contains(cells.get(i).column(0, 0))) {
                out.add(i);
            }
        }
        return out;
    }

    static boolean addGate(ColonyWalls.Account account, Wall wall, int index) {
        if (wall.gates().size() >= MOST_GATES) {
            return false;
        }
        List<Long> gates = new ArrayList<>(wall.gates());
        gates.add(wall.cells().get(index).column(0, 0));
        account.walls.put(wall.id(), wall.withGates(gates));
        account.replan();
        return true;
    }

    /**
     * A Neran could not get somewhere. When a wall stands on the straight way there and has no gate near, it gets one.
     */
    public static void routeNeeded(ServerLevel level, Colony colony, BlockPos from, BlockPos to) {
        if (!mayWork(level, colony)) {
            return;
        }
        ColonyWalls store = ColonyWalls.get(level.getServer());
        ColonyWalls.Account account = store.peek(colony.colonyId());
        if (account == null) {
            return;
        }
        for (Wall wall : account.walls()) {
            List<Wall.Cell> cells = wall.cells();
            int at = crossing(wall, cells, from.getX(), from.getZ(), to.getX(), to.getZ());
            if (at < 0) {
                continue;
            }
            List<Integer> gates = gateIndices(wall, cells);
            int size = cells.size();
            boolean near = gates.stream().anyMatch(gate -> {
                int apart = Math.abs(gate - at);
                return (wall.ring() ? Math.min(apart, size - apart) : apart) <= NEAR_GATE;
            });
            int spot = near ? -1 : WallRules.gateNear(cells, wall.ring(), wall.ground(), gates, at, 8);
            if (spot >= 0 && addGate(account, wall, spot)) {
                store.setDirty();
                return;
            }
        }
    }

    /** Where the straight way between two columns first crosses a standing stretch of the wall, or -1. */
    static int crossing(Wall wall, List<Wall.Cell> cells, double fromX, double fromZ, double toX, double toZ) {
        Map<Long, Integer> line = new HashMap<>();
        for (int i = 0; i < cells.size(); i++) {
            if (wall.ground().containsKey(cells.get(i).column(0, 0))) {
                line.put(cells.get(i).column(0, 0), i);
            }
        }
        int steps = (int) Math.ceil(Math.max(Math.abs(toX - fromX), Math.abs(toZ - fromZ)) * 2.0D);
        for (int step = 0; step <= steps; step++) {
            double part = steps == 0 ? 0.0D : (double) step / steps;
            Integer hit = line.get(Paths.pack((int) Math.floor(fromX + (toX - fromX) * part),
                    (int) Math.floor(fromZ + (toZ - fromZ) * part)));
            if (hit != null) {
                return hit;
            }
        }
        return -1;
    }

    /**
     * The points a cart passes on its way from one place to another so that it goes through gates and not over a wall:
     * one before and one behind every gate. Empty when no wall is in the way or a wall has no gate.
     */
    public static List<Vec3> via(MinecraftServer server, Colony colony, Vec3 from, Vec3 to) {
        ColonyWalls.Account account = ColonyWalls.get(server).peek(colony.colonyId());
        List<Vec3> out = new ArrayList<>();
        if (account == null) {
            return out;
        }
        Vec3 at = from;
        Set<Integer> passed = new HashSet<>();
        for (int round = 0; round < 4; round++) {
            Wall next = null;
            List<Wall.Cell> cells = List.of();
            double nearest = Double.MAX_VALUE;
            for (Wall wall : account.walls()) {
                List<Wall.Cell> line = wall.cells();
                int hit = passed.contains(wall.id()) ? -1 : crossing(wall, line, at.x, at.z, to.x, to.z);
                if (hit >= 0) {
                    double far = square(line.get(hit).x() - at.x, line.get(hit).z() - at.z);
                    if (far < nearest) {
                        nearest = far;
                        next = wall;
                        cells = line;
                    }
                }
            }
            if (next == null) {
                return out;
            }
            passed.add(next.id());
            Vec3[] best = null;
            double least = Double.MAX_VALUE;
            for (int gate : gateIndices(next, cells)) {
                Wall.Cell cell = cells.get(gate);
                double x = cell.x() + 0.5D;
                double z = cell.z() + 0.5D;
                double y = next.ground().getOrDefault(cell.column(0, 0), (int) at.y);
                int side = (at.x - x) * Turn.dx(cell.inner()) + (at.z - z) * Turn.dz(cell.inner()) > 0.0D ? 1 : -1;
                Vec3 before = new Vec3(x + Turn.dx(cell.inner()) * 4 * side, y, z + Turn.dz(cell.inner()) * 4 * side);
                Vec3 behind = new Vec3(x - Turn.dx(cell.inner()) * 4 * side, y, z - Turn.dz(cell.inner()) * 4 * side);
                double far = Math.sqrt(square(before.x - at.x, before.z - at.z))
                        + Math.sqrt(square(to.x - behind.x, to.z - behind.z));
                if (crossing(next, cells, at.x, at.z, before.x, before.z) >= 0
                        || crossing(next, cells, behind.x, behind.z, to.x, to.z) >= 0) {
                    far += 10_000.0D;
                }
                if (far < least) {
                    least = far;
                    best = new Vec3[] {before, behind};
                }
            }
            if (best == null || least >= 10_000.0D) {
                return out;
            }
            out.add(best[0]);
            out.add(best[1]);
            at = best[1];
        }
        return out;
    }

    private static double square(double x, double z) {
        return x * x + z * z;
    }

    // --- what others ask -------------------------------------------------------------------------

    /** The walls of a colony as the ground rules see them, or null when it has none. */
    @org.jetbrains.annotations.Nullable
    public static ColonyWalls.Account of(MinecraftServer server, UUID colony) {
        ColonyWalls.Account account = ColonyWalls.get(server).peek(colony);
        return account == null || account.walls.isEmpty() && account.built.isEmpty() ? null : account;
    }

    /** Whether a wall stands or is to stand on any column of a rectangle. */
    public static boolean overlaps(MinecraftServer server, UUID colony, int x, int z, int sizeX, int sizeZ) {
        ColonyWalls.Account account = of(server, colony);
        if (account == null) {
            return false;
        }
        for (int dx = 0; dx < sizeX; dx++) {
            for (int dz = 0; dz < sizeZ; dz++) {
                if (account.uses(Paths.pack(x + dx, z + dz))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a block is part of a standing wall, so nobody fells or digs it. */
    public static boolean standsIn(MinecraftServer server, UUID colony, BlockPos pos) {
        ColonyWalls.Account account = ColonyWalls.get(server).peek(colony);
        return account != null && account.built.containsKey(pos.asLong());
    }

    /** Whether somebody can walk through a place: it may be cleared, or a gate fills it. */
    public static boolean free(ServerLevel level, BlockPos pos) {
        return WorkSiteWork.mayTake(level, pos) || Gates.is(level.getBlockState(pos));
    }

    /** Every column a wall's blocks stand on, for taking lamps and signs out of the way. */
    static Set<Long> columns(Wall wall) {
        Set<Long> out = new LinkedHashSet<>();
        for (Long pos : WallLayout.of(wall).pieces.keySet()) {
            out.add(Paths.pack(BlockPos.getX(pos), BlockPos.getZ(pos)));
        }
        return out;
    }
}
