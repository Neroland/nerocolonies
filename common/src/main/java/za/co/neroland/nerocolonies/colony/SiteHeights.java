package za.co.neroland.nerocolonies.colony;

import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.streets.Streets;
import za.co.neroland.nerocolonies.config.NeroColoniesConfig;

/**
 * How far above and below its beacon a colony builds (since 2.0.0), and whether its Nerans could walk to a site up
 * there. Under a ceiling, as in the Nether, the ground a column shows is the roof of the world, so nothing is built
 * further than {@link Construction#NEAR_HEIGHT} from the beacon there.
 */
public final class SiteHeights {

    /** How far from the beacon's height a way may end and still have reached the beacon. */
    private static final int AT_BEACON = 3;

    /** Of this many steps of the second sweep, one looks at a site: to find a way to it takes much longer. */
    private static final int STEPS_PER_SITE = 8;

    private SiteHeights() {
    }

    /** How far above the beacon the ground of a building may lie. */
    public static int above(Level level) {
        return limit(NeroColoniesConfig.BUILD_HEIGHT_ABOVE.get(), level.dimensionType().hasCeiling());
    }

    /** How far below the beacon the ground of a building may lie. */
    public static int below(Level level) {
        return limit(NeroColoniesConfig.BUILD_HEIGHT_BELOW.get(), level.dimensionType().hasCeiling());
    }

    static int limit(int setting, boolean ceiling) {
        return ceiling ? Math.min(setting, Construction.NEAR_HEIGHT) : setting;
    }

    /** The steps of both sweeps over this many cells, the beacon's own cell left out. */
    static int sweep(int cells) {
        return cells + (cells - 1) * STEPS_PER_SITE;
    }

    /** The cell a step of the sweeps looks at, or -1 when it rests. */
    static int cellAt(int step, int cells) {
        if (step < cells) {
            return step;
        }
        int far = step - cells;
        return far % STEPS_PER_SITE == 0 ? far / STEPS_PER_SITE + 1 : -1;
    }

    /** Whether a site at this height needs a way to be found before the planner takes it. */
    static boolean needsWay(int siteY, int beaconY) {
        return Math.abs(siteY - beaconY) > Construction.NEAR_HEIGHT;
    }

    /** Whether a way that ends at this height has come out at the beacon, not on a roof over it. */
    static boolean endsAtBeacon(int endY, int beaconY) {
        return endY != Paths.UNUSABLE && Math.abs(endY - beaconY) <= AT_BEACON;
    }

    /** Looks for ways to several sites in one go; the ground it has read is kept between them. */
    static final class Way {

        private final ServerLevel level;
        private final Colony colony;
        @Nullable
        private PathWork.LevelGround ground;

        Way(ServerLevel level, Colony colony) {
            this.level = level;
            this.colony = colony;
        }

        /** Whether a building here is near the beacon's height, or can be walked to from it. */
        boolean reaches(BlockPos corner, int sizeX, int sizeZ, int x, int z, Rotation rotation) {
            BlockPos beacon = this.colony.beaconPos();
            if (!needsWay(corner.getY(), beacon.getY())) {
                return true;
            }
            BlockPos start = Construction.frontCentre(new BlockPos(x, corner.getY(), z), sizeX, sizeZ, rotation);
            if (this.ground == null) {
                this.ground = new PathWork.LevelGround(this.level, this.colony,
                        Construction.groundAreas(this.level.getServer(), this.colony.colonyId()), Set.of(), start.getX(),
                        start.getZ());
            }
            int radius = this.colony.claimRadius();
            List<Paths.Column> route = Paths.route(this.ground, start.getX(), start.getZ(), beacon.getX(), beacon.getZ(),
                    beacon.getX() - radius, beacon.getZ() - radius, beacon.getX() + radius, beacon.getZ() + radius,
                    Paths.DEFAULT_NODE_CAP);
            if (!route.isEmpty()) {
                Paths.Column end = route.get(route.size() - 1);
                return endsAtBeacon(this.ground.heightAt(end.x(), end.z()), beacon.getY());
            }
            return endsAtBeacon(Streets.crossingEnd(this.level, this.colony, this.ground, start), beacon.getY());
        }
    }
}
