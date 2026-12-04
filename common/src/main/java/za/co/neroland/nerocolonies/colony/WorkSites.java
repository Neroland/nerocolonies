package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.List;

/**
 * The pure geometry of a <b>work site</b>: the quarry, field or animal pen that belongs to a building and is
 * shared by everyone who works there (see {@link ColonyWorkSites} for the store and {@link WorkSiteWork} for the
 * world rules).
 *
 * <h2>Sizes</h2>
 *
 * <p>The size in use follows the owning building's level (a building without tiers is level 1): a quarry
 * is 5, 7 or 9 blocks square and always {@value #QUARRY_DEPTH} deep; a field is 9, 11 or 13 square. The
 * <b>reserve</b>, the ground set aside for the site, is the level-3 size plus a one-block rim for the
 * fence (11 square for a quarry, 15 for a field, 13 for a pen). A pen is 7, 9 or 11 square and holds at
 * most {@link #penCap(int)} head of each kind of animal. Where that does not fit, a site gets a small reserve
 * of its level-1 size plus the rim, and then never grows. The active area of a level is centred in the
 * reserve, so the site widens evenly on every side.
 *
 * <h2>The fence</h2>
 *
 * <p>The ring is the cells one block outside the active area, walked from its north-west corner east,
 * then south, then west, then north. Light posts stand on its four corners. One ring cell is the way in:
 * on a quarry or a field it is left open as a gap; on a pen it holds a fence gate, kept closed, so the ring
 * is whole. For a field or a pen the way in is the middle of the side facing the building; for a quarry, the ring cell beside the top step of the pit's
 * spiral stair (the stair starts at the pit's north-west corner), on whichever of its two sides is nearer
 * the building, so a Miner always has a way down and back out.
 *
 * <p>Offsets here are relative to the active area's minimum (north-west) corner unless they say
 * otherwise. Pure: no level, no server. Unit-tested.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. A site is a rectangle of colony ground.
 */
public final class WorkSites {

    /** A miner's quarry. */
    public static final String QUARRY = "quarry";

    /** A farmer's field. */
    public static final String FIELD = "field";

    /** A Beastkeeper's animal pen. */
    public static final String PEN = "pen";

    /** The biggest level a site grows to. */
    public static final int MAX_LEVEL = 3;

    /** Depth of a quarry at every level. */
    public static final int QUARRY_DEPTH = 16;

    /** Width of the fence rim around the active area. */
    public static final int RIM = 1;

    private static final int[] QUARRY_SIDES = {5, 7, 9};
    private static final int[] FIELD_SIDES = {9, 11, 13};
    private static final int[] PEN_SIDES = {7, 9, 11};
    private static final int[] PEN_CAPS = {6, 10, 14};

    private WorkSites() {
    }

    /** Whether {@code kind} is a site kind this version knows. */
    public static boolean known(String kind) {
        return QUARRY.equals(kind) || FIELD.equals(kind) || PEN.equals(kind);
    }

    /** Most head of one kind of animal (young included) a pen of {@code level} (clamped) holds. */
    public static int penCap(int level) {
        return PEN_CAPS[clampLevel(level) - 1];
    }

    /** {@code level} clamped to {@code [1, MAX_LEVEL]}. */
    public static int clampLevel(int level) {
        return Math.max(1, Math.min(MAX_LEVEL, level));
    }

    /** Side of the active area at {@code level} (clamped). An unknown kind sizes as a quarry. */
    public static int side(String kind, int level) {
        int[] sides = FIELD.equals(kind) ? FIELD_SIDES : PEN.equals(kind) ? PEN_SIDES : QUARRY_SIDES;
        return sides[clampLevel(level) - 1];
    }

    /** Side of the reserve a site needs to reach {@code level}: the active side plus the rim on both sides. */
    public static int reserveSide(String kind, int level) {
        return side(kind, level) + 2 * RIM;
    }

    /** Side of a full reserve: room for the biggest level. */
    public static int fullReserveSide(String kind) {
        return reserveSide(kind, MAX_LEVEL);
    }

    /** Side of the fallback reserve: the level-1 area and its rim only. */
    public static int smallReserveSide(String kind) {
        return reserveSide(kind, 1);
    }

    /** The highest level whose area and rim fit a reserve of side {@code reserveSide}; at least 1. */
    public static int maxLevelFor(String kind, int reserveSide) {
        int best = 1;
        for (int level = 1; level <= MAX_LEVEL; level++) {
            if (reserveSide(kind, level) <= reserveSide) {
                best = level;
            }
        }
        return best;
    }

    /** Offset of an active area of side {@code activeSide} from the corner of a reserve of side {@code reserveSide}. */
    public static int offset(int reserveSide, int activeSide) {
        return Math.max(0, (reserveSide - activeSide) / 2);
    }

    /**
     * The level a site works at next: the owner's level (clamped, and capped by what the reserve allows),
     * but never lower than the level it is at already. A site never shrinks.
     */
    public static int nextLevel(int current, int ownerLevel, int maxLevel) {
        int target = Math.min(clampLevel(ownerLevel), clampLevel(maxLevel));
        return Math.max(clampLevel(current), target);
    }

    /**
     * The ring of fence cells around an active area of side {@code activeSide}, in walking order: from
     * {@code (-1, -1)} east along the north side, south along the east side, west along the south side and
     * north along the west side. {@code 4 * (activeSide + 1)} cells, each beside the one before.
     */
    public static List<int[]> ring(int activeSide) {
        int far = activeSide;
        List<int[]> out = new ArrayList<>(4 * (activeSide + 1));
        for (int x = -1; x < far; x++) {
            out.add(new int[] {x, -1});
        }
        for (int z = -1; z < far; z++) {
            out.add(new int[] {far, z});
        }
        for (int x = far; x > -1; x--) {
            out.add(new int[] {x, far});
        }
        for (int z = far; z > -1; z--) {
            out.add(new int[] {-1, z});
        }
        return out;
    }

    /** The four corners of the ring: north-west, north-east, south-east, south-west. */
    public static List<int[]> corners(int activeSide) {
        int far = activeSide;
        return List.of(new int[] {-1, -1}, new int[] {far, -1}, new int[] {far, far}, new int[] {-1, far});
    }

    /**
     * The open ring cell of a field: the middle of the side that faces {@code (towardX, towardZ)} (the
     * owning building's centre, relative to the active area's corner).
     */
    public static int[] fieldGate(int activeSide, double towardX, double towardZ) {
        int middle = (activeSide - 1) / 2;
        double dx = towardX - middle;
        double dz = towardZ - middle;
        if (Math.abs(dx) >= Math.abs(dz)) {
            return new int[] {dx >= 0 ? activeSide : -1, middle};
        }
        return new int[] {middle, dz >= 0 ? activeSide : -1};
    }

    /**
     * The open ring cell of a quarry: beside the pit's top stair step (its north-west corner), west or
     * north of it, whichever is nearer {@code (towardX, towardZ)}; west on a tie.
     */
    public static int[] quarryGate(double towardX, double towardZ) {
        double west = sq(-1 - towardX) + sq(0 - towardZ);
        double north = sq(0 - towardX) + sq(-1 - towardZ);
        return north < west ? new int[] {0, -1} : new int[] {-1, 0};
    }

    /** The way-in ring cell for a site of {@code kind}: a gap for a quarry or field, the gate of a pen. */
    public static int[] gate(String kind, int activeSide, double towardX, double towardZ) {
        return FIELD.equals(kind) || PEN.equals(kind) ? fieldGate(activeSide, towardX, towardZ)
                : quarryGate(towardX, towardZ);
    }

    /** Whether a site of {@code kind} closes its way in with a gate rather than leaving a gap. */
    public static boolean gated(String kind) {
        return PEN.equals(kind);
    }

    /**
     * Whether a way-in cell lies on the north or south side of its ring (so a gate there swings on the
     * east-west line and faces north or south), as opposed to the east or west side.
     */
    public static boolean gateFacesNorthSouth(int activeSide, int[] gate) {
        return gate[1] == -1 || gate[1] == activeSide;
    }

    /** Whether a column offset from the active area's corner lies inside an area of side {@code activeSide}. */
    public static boolean inside(int activeSide, int dx, int dz) {
        return dx >= 0 && dz >= 0 && dx < activeSide && dz < activeSide;
    }

    private static double sq(double v) {
        return v * v;
    }
}
