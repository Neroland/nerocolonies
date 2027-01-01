package za.co.neroland.nerocolonies.colony.walls;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.NeroColoniesCommon;
import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerocolonies.colony.ColonyConstruction;
import za.co.neroland.nerocolonies.colony.Construction;
import za.co.neroland.nerocolonies.colony.PathWork;
import za.co.neroland.nerocolonies.colony.Paths;
import za.co.neroland.nerocolonies.colony.streets.Streets;

/** The land along a wall that is being drawn. Reads loaded chunks only; made anew for every drawing. */
final class WallGround {

    private static final TagKey<Block> BRIDGE_GROUND = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroColoniesCommon.MOD_ID, "bridge_ground"));

    private final ServerLevel level;
    private final Colony colony;
    private final List<ColonyConstruction.PlotRect> areas;
    private final Map<Long, Integer> streets;
    private final Set<Long> keepClear;
    @Nullable
    private final ColonyWalls.Account account;
    private final int own;
    /** Whether part of the line lies in a chunk that is not loaded. */
    boolean away;

    /** @param own the wall that is drawn again, whose own columns count as free, or -1 */
    WallGround(ServerLevel level, Colony colony, int own) {
        MinecraftServer server = level.getServer();
        UUID id = colony.colonyId();
        this.level = level;
        this.colony = colony;
        this.own = own;
        this.areas = Construction.groundAreas(server, id);
        this.streets = Streets.heights(server, id);
        this.keepClear = Streets.keepClear(server, id);
        this.account = ColonyWalls.get(server).peek(id);
    }

    /** The heights of every usable column a wall may stand on, along its line and around its corners. */
    Map<Long, Integer> along(Wall wall) {
        Map<Long, Integer> out = new HashMap<>();
        for (Wall.Cell cell : wall.cells()) {
            int reach = 2;
            for (int a = cell.corner() ? -reach : 0; a <= (cell.corner() ? reach : 0); a++) {
                for (int d = -reach; d <= reach; d++) {
                    long column = cell.column(a, d);
                    if (!out.containsKey(column)) {
                        Integer height = at(Paths.unpackX(column), Paths.unpackZ(column));
                        if (height != null) {
                            out.put(column, height);
                        }
                    }
                }
            }
        }
        return out;
    }

    @Nullable
    private Integer at(int x, int z) {
        long column = Paths.pack(x, z);
        BlockPos probe = new BlockPos(x, this.colony.beaconPos().getY(), z);
        if (!this.colony.contains(probe) || PathWork.insideAreas(this.areas, x, z)
                || Construction.insideActiveSite(this.level.getServer(), this.colony.colonyId(), probe)
                || this.keepClear.contains(column)) {
            return null;
        }
        if (!this.level.isLoaded(probe)) {
            this.away = true;
            return null;
        }
        if (this.account != null && this.account.uses(column)) {
            Wall other = this.account.wallAt(column);
            return other != null && other.id() == this.own ? other.ground().get(column) : null;
        }
        Integer street = this.streets.get(column);
        int y = street != null ? street : Construction.groundAt(this.level, x, z);
        BlockPos below = new BlockPos(x, y - 1, z);
        BlockState ground = this.level.getBlockState(below);
        if (Construction.offLimits(ground) || ground.hasBlockEntity() || !ground.getFluidState().isEmpty()
                || !this.level.getFluidState(below.above()).isEmpty()) {
            return null;
        }
        if (street == null && !ground.is(PathWork.PATH_GROUND) && !ground.is(PathWork.PATHS)
                && !ground.is(BRIDGE_GROUND)) {
            return null;
        }
        BlockState over = this.level.getBlockState(below.above());
        return over.is(BlockTags.LOGS) && !WallWork.mayClear(this.level, below.above()) ? null : y;
    }
}
