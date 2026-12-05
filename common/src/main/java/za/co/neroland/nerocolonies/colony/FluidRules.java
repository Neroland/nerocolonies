package za.co.neroland.nerocolonies.colony;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;

/**
 * The pure rules of fluid clearing (since 1.0.0): which water and lava around a colony building the colony
 * takes away, over which cells, and which buildings it leaves wet on purpose. No world, no server;
 * unit-tested. The world side is {@link Construction#clearFluids} (a site under construction) and
 * {@link ColonyRepairs} (finished buildings, through the repair queue).
 *
 * <h2>The band</h2>
 *
 * <p>A building's band is its footprint grown by {@value #MARGIN} block on every side, from its base layer up
 * to its height. Cells are walked top down, layer by layer, so a pool drains from the surface.
 *
 * <h2>What is taken away</h2>
 *
 * <ul>
 *   <li>Water or lava, source or flowing, standing as a plain liquid: removed (the cell becomes air).</li>
 *   <li>A plant or other block that gives way and holds water (seagrass, a bubble column): removed.</li>
 *   <li>A waterlogged block: drained only when it is the building's own block, in its own cell, and the
 *       blueprint does not ask for it waterlogged. Anybody else's waterlogged block is left.</li>
 * </ul>
 *
 * <p>Never outside the claim, never a block in {@code nerocolonies:protected}, never a block entity. A liquid
 * cell fed by fluid the colony leaves (beyond the band, beyond the claim, or held by a block it does not
 * drain) is left as well: taking it away would only let it flow back. A lake beside a building stays a lake.
 *
 * <h2>Wet buildings</h2>
 *
 * <p>A building whose blueprint places water or lava itself, or a waterlogged block (a farm, a well, a
 * harbour), keeps its fluids: it is passed over entirely.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped.
 */
public final class FluidRules {

    /** How far past a building's footprint fluid is cleared. */
    public static final int MARGIN = 1;

    /** Block paths that are themselves a fluid, or always hold one. */
    private static final Set<String> WET_PATHS = Set.of("water", "lava", "bubble_column", "seagrass",
            "tall_seagrass", "kelp", "kelp_plant");

    private FluidRules() {
    }

    /** What a cell holds, fluid-wise. */
    public enum Kind {
        /** No water or lava. */
        NONE,
        /** A plain water or lava block, source or flowing. */
        LIQUID,
        /** A block that gives way and holds water (seagrass, a bubble column). */
        PLANT,
        /** A block that is waterlogged. */
        WATERLOGGED,
        /** Any other block holding water or lava (kelp): left alone. */
        OTHER
    }

    /** What to do with a cell. */
    public enum Action {
        /** Not the colony's to touch, or nothing to do. */
        LEAVE,
        /** Take the fluid away: the cell becomes air. */
        REMOVE,
        /** Take the water out of the building's own waterlogged block. */
        DRAIN
    }

    /**
     * What a cell holds, from what the world side read of it, checked in this order.
     *
     * @param waterOrLava  the cell's fluid is water or lava
     * @param liquidBlock  the block is the fluid itself
     * @param waterlogged  the block has the waterlogged property set
     * @param givesWay     the block gives way (replaceable)
     */
    public static Kind kind(boolean waterOrLava, boolean liquidBlock, boolean waterlogged, boolean givesWay) {
        if (!waterOrLava) {
            return Kind.NONE;
        }
        if (liquidBlock) {
            return Kind.LIQUID;
        }
        if (waterlogged) {
            return Kind.WATERLOGGED;
        }
        return givesWay ? Kind.PLANT : Kind.OTHER;
    }

    /**
     * The decision for one cell of a building's band.
     *
     * @param kind     what the cell holds
     * @param inClaim  the cell is inside the colony's claim
     * @param guarded  the block is protected or keeps a block entity
     * @param fed      a neighbour holds fluid the colony leaves (see {@link #feeds})
     * @param blueprintCell the building's blueprint has a block in this cell (laying or repairing that block
     *                 replaces a liquid there, so it is not this rule's to clear)
     * @param ownBlock the cell holds the block the building's blueprint has there, which the blueprint does
     *                 not ask for waterlogged
     */
    public static Action decide(Kind kind, boolean inClaim, boolean guarded, boolean fed, boolean blueprintCell,
            boolean ownBlock) {
        if (kind == null || !inClaim || guarded) {
            return Action.LEAVE;
        }
        return switch (kind) {
            case LIQUID, PLANT -> fed || blueprintCell ? Action.LEAVE : Action.REMOVE;
            case WATERLOGGED -> ownBlock ? Action.DRAIN : Action.LEAVE;
            case NONE, OTHER -> Action.LEAVE;
        };
    }

    /**
     * Whether a neighbour (beside or above a cell) keeps it fed: it holds water or lava that will still be
     * there after clearing, because it lies past the band or the claim, or the colony leaves it (anything
     * but a plain liquid or a plant that gives way, or a guarded block). An unloaded neighbour counts as
     * holding fluid.
     */
    public static boolean feeds(boolean neighbourFluid, boolean neighbourInBand, boolean neighbourInClaim,
            Kind neighbourKind, boolean neighbourGuarded) {
        if (!neighbourFluid) {
            return false;
        }
        if (!neighbourInBand || !neighbourInClaim || neighbourGuarded) {
            return true;
        }
        return neighbourKind != Kind.LIQUID && neighbourKind != Kind.PLANT;
    }

    // --- the band ----------------------------------------------------------------------

    /** Cells in the band of a {@code sizeX × sizeZ × height} footprint grown by {@code margin}. */
    public static int bandSize(int sizeX, int sizeZ, int height, int margin) {
        if (sizeX <= 0 || sizeZ <= 0 || height <= 0) {
            return 0;
        }
        int m = Math.max(0, margin);
        return (sizeX + 2 * m) * (sizeZ + 2 * m) * height;
    }

    /**
     * The {@code index}-th cell of the band, top layer first, as {x, y, z} relative to the footprint's minimum
     * corner (x and z run from {@code -margin}); or null past the end.
     */
    public static int[] bandCell(int index, int sizeX, int sizeZ, int height, int margin) {
        if (index < 0 || index >= bandSize(sizeX, sizeZ, height, margin)) {
            return null;
        }
        int m = Math.max(0, margin);
        int spanX = sizeX + 2 * m;
        int layer = spanX * (sizeZ + 2 * m);
        int y = height - 1 - index / layer;
        int rest = index % layer;
        return new int[] {rest % spanX - m, y, rest / spanX - m};
    }

    /** Whether a cell (relative to the footprint's minimum corner) lies in the band. */
    public static boolean inBand(int rx, int ry, int rz, int sizeX, int sizeZ, int height, int margin) {
        int m = Math.max(0, margin);
        return rx >= -m && rx < sizeX + m && rz >= -m && rz < sizeZ + m && ry >= 0 && ry < height;
    }

    /** Whether a column (relative to the footprint's minimum corner) lies in the footprint itself. */
    public static boolean inFootprint(int rx, int rz, int sizeX, int sizeZ) {
        return rx >= 0 && rx < sizeX && rz >= 0 && rz < sizeZ;
    }

    // --- wet buildings -------------------------------------------------------------------

    /** Whether a blueprint palette places a fluid, or a block that holds one: such a building keeps its fluids. */
    public static boolean wetPalette(Collection<String> palette) {
        if (palette == null) {
            return false;
        }
        for (String text : palette) {
            if (wetText(text)) {
                return true;
            }
        }
        return false;
    }

    /** Whether one palette entry ({@code ns:block[prop=value,...]}) is a fluid, a water plant or waterlogged. */
    public static boolean wetText(String text) {
        if (text == null) {
            return false;
        }
        String raw = text.trim().toLowerCase(Locale.ROOT);
        int bracket = raw.indexOf('[');
        String id = bracket < 0 ? raw : raw.substring(0, bracket);
        String props = bracket < 0 ? "" : raw.substring(bracket);
        int colon = id.indexOf(':');
        String path = colon < 0 ? id : id.substring(colon + 1);
        if (WET_PATHS.contains(path)) {
            return true;
        }
        return props.replace(" ", "").contains("waterlogged=true");
    }
}
