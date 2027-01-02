package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

/**
 * The long way round (since 2.0.0). A Neran looks for its way only close by, so it stops at the foot of a cliff although
 * a stairway leads up a little further on. Then it is told the way over the colony's own ground, paths, stairways and
 * bridges, as a few places to walk to one after the other.
 *
 * <p>Reads loaded chunks only and keeps nothing but the time of the last search: all Nerans of a server together get one
 * search in {@value #SEARCH_INTERVAL} ticks.
 */
public final class LongWay {

    /** Ticks between two searches, for the whole server. */
    private static final int SEARCH_INTERVAL = 10;

    /** Columns a search may look at. */
    private static final int NODES = 8_000;

    /** Columns between two places of a way; near enough for a Neran to see the way there by itself. */
    static final int STRIDE = 5;

    /** How far the ground at the end of a way may lie above or below the place asked for. */
    private static final int END_HEIGHT = 3;

    private static long lastSearch = Long.MIN_VALUE;

    private LongWay() {
    }

    /** Drops what is held in memory (server start and stop). */
    public static void clearCaches() {
        lastSearch = Long.MIN_VALUE;
    }

    /**
     * The places to walk to, the last one beside {@code to} or at the door of the building it is in.
     *
     * @return the way, empty when there is none, or {@code null} when it is not this Neran's turn to ask
     */
    @Nullable
    public static List<BlockPos> find(ServerLevel level, BlockPos from, BlockPos to) {
        long now = level.getServer().getTickCount();
        if (lastSearch != Long.MIN_VALUE && now >= lastSearch && now - lastSearch < SEARCH_INTERVAL) {
            return null;
        }
        Colony colony = ColonyState.get(level.getServer()).colonyAt(level.dimension(), from);
        if (colony == null || !colony.contains(to)) {
            return List.of();
        }
        lastSearch = now;
        BlockPos start = door(level.getServer(), colony, from);
        BlockPos end = door(level.getServer(), colony, to);
        List<ColonyConstruction.PlotRect> areas = Construction.buildingAreas(level.getServer(), colony.colonyId());
        List<BlockPos> way = List.of();
        // Dry feet first; through water only when there is no other way.
        for (int wading = 0; wading < 2 && way.isEmpty(); wading++) {
            Paths.Ground ground = new PathWork.LevelGround(level, colony, areas, Set.of(), start.getX(), start.getZ())
                    .forWalking(wading == 1);
            way = find(ground, start, end, colony.beaconPos(), colony.claimRadius());
        }
        return way;
    }

    static List<BlockPos> find(Paths.Ground ground, BlockPos start, BlockPos end, BlockPos centre, int radius) {
        Paths.Ground there = new Paths.Ground() {
            @Override
            public int heightAt(int x, int z) {
                int height = ground.heightAt(x, z);
                // Ground below a cliff is no way to a place on top of it, however near it is.
                return height != Paths.UNUSABLE && Paths.isGoal(x, z, end.getX(), end.getZ())
                        && Math.abs(height - end.getY()) > END_HEIGHT ? Paths.UNUSABLE : height;
            }

            @Override
            public boolean isPath(int x, int z) {
                return ground.isPath(x, z);
            }
        };
        List<Paths.Column> route = Paths.route(there, start.getX(), start.getZ(), end.getX(), end.getZ(),
                centre.getX() - radius, centre.getZ() - radius, centre.getX() + radius, centre.getZ() + radius, NODES);
        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < route.size(); i++) {
            if (i % STRIDE == 0 || i == route.size() - 1) {
                Paths.Column column = route.get(i);
                out.add(new BlockPos(column.x(), ground.heightAt(column.x(), column.z()), column.z()));
            }
        }
        return out;
    }

    /** The place in front of the building {@code pos} is in, or {@code pos} itself out of doors. */
    private static BlockPos door(MinecraftServer server, Colony colony, BlockPos pos) {
        ColonyConstruction.Plan plan = ColonyConstruction.get(server).peek(colony.colonyId());
        if (plan == null) {
            return pos;
        }
        for (ColonyConstruction.Structure structure : plan.structures()) {
            za.co.neroland.nerocolonies.content.Blueprint look =
                    ColonyStyles.look(server, structure.blueprint(), structure.styleOrNull());
            if (look != null && structure.area(look.width(structure.rotation()), look.depth(structure.rotation()))
                    .containsColumn(pos.getX(), pos.getZ(), 0)) {
                return PathWork.startOf(structure, look);
            }
        }
        return pos;
    }
}
