package za.co.neroland.nerocolonies.colony;

/**
 * The pure rules of self-maintenance (since 1.0.0): what counts as damage to a block the colony built,
 * how the survey walks the colony's buildings, what a repair is paid with, and what happens to a laid path
 * cell that is no longer a path. No world, no server; unit-tested. {@link ColonyRepairs} is the world side.
 *
 * <h2>Damage, and what is left alone</h2>
 *
 * <p>A cell is damaged only when its blueprint expects a block there and the world holds air, fire, a plant
 * or other block that gives way, or a fluid. Any other block in the cell is somebody's change (a player's, or
 * the world's) and is left alone for good: the colony never "corrects" a customised building. A cell that
 * holds the expected block, in any orientation or state, is sound.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped.
 */
public final class RepairRules {

    private RepairRules() {
    }

    /** What the survey found in a cell whose blueprint expects a block. */
    public enum Found {
        /** The expected block (any orientation or state). */
        SAME,
        /** Nothing. */
        AIR,
        /** Fire. */
        FIRE,
        /** A plant, snow or other block that gives way, or vegetation the colony may clear (never a log). */
        PLANT,
        /** A fluid that gives way. */
        FLUID,
        /** Any other block: a player's or the world's change. */
        OTHER
    }

    /** What to do with a cell. */
    public enum Verdict {
        /** The cell is as built. */
        SOUND,
        /** The cell is damaged: queue it for repair. */
        REPAIR,
        /** Not the colony's to touch. */
        LEAVE
    }

    /**
     * The repair decision for one cell.
     *
     * @param expectsBlock whether the blueprint expects a (non-air) block in the cell
     * @param found        what the cell holds
     */
    public static Verdict decide(boolean expectsBlock, Found found) {
        if (!expectsBlock || found == null) {
            return Verdict.LEAVE;
        }
        return switch (found) {
            case SAME -> Verdict.SOUND;
            case AIR, FIRE, PLANT, FLUID -> Verdict.REPAIR;
            case OTHER -> Verdict.LEAVE;
        };
    }

    /**
     * Whether a block only turned into another by itself, so there is nothing to repair: copper that weathers, grass
     * that fades under a roof, concrete powder that got wet, coral that dried (since 1.16.0; before, weathered copper
     * was replaced for ever).
     *
     * @param found    the path of the id of the block that is there
     * @param expected the path of the id of the block that was laid
     */
    public static boolean aged(String found, String expected) {
        return switch (expected) {
            case "grass_block", "mycelium", "podzol" -> found.equals("dirt");
            case "crimson_nylium", "warped_nylium" -> found.equals("netherrack");
            default -> {
                int age = copperAge(expected);
                yield expected.endsWith("_concrete_powder") && expected.startsWith(found) && found.endsWith("_concrete")
                        || found.equals("dead_" + expected)
                        || age >= 0 && copperAge(found) > age && plainCopper(found).equals(plainCopper(expected));
            }
        };
    }

    private static int copperAge(String path) {
        return !path.contains("copper") && !path.contains("lightning_rod") || path.startsWith("waxed_") ? -1
                : path.startsWith("exposed_") ? 1 : path.startsWith("weathered_") ? 2
                : path.startsWith("oxidized_") ? 3 : 0;
    }

    private static String plainCopper(String path) {
        String plain = path.startsWith("exposed_") ? path.substring(8)
                : path.startsWith("weathered_") ? path.substring(10)
                : path.startsWith("oxidized_") ? path.substring(9) : path;
        return plain.equals("copper_block") ? "copper" : plain;
    }

    /**
     * What a cell holds, from what the world side read of it, checked in this order. The block is compared
     * first and alone: a cell holding the expected block is {@link Found#SAME} whatever its state, orientation or
     * block entity, so a machine a colony tends (its {@code lit} or {@code facing} changing as it runs, its
     * inventory filling and emptying) is never mistaken for damage (since 1.0.0 a pure helper, unit-tested).
     *
     * @param sameBlock    the cell holds the expected block (any state)
     * @param air          the cell is air
     * @param fire         the cell is fire
     * @param guarded      the cell is protected or keeps a block entity
     * @param fluid        the cell is a fluid that gives way
     * @param givesWay     the cell gives way, or is vegetation the colony may clear (never a log)
     */
    public static Found classify(boolean sameBlock, boolean air, boolean fire, boolean guarded, boolean fluid,
            boolean givesWay) {
        if (sameBlock) {
            return Found.SAME;
        }
        if (air) {
            return Found.AIR;
        }
        if (fire) {
            return Found.FIRE;
        }
        if (guarded) {
            return Found.OTHER;
        }
        if (fluid) {
            return Found.FLUID;
        }
        return givesWay ? Found.PLANT : Found.OTHER;
    }

    // --- the survey cursor ----------------------------------------------------------

    /** Where the survey stands: a structure index and a cell index in its build order. */
    public record Cursor(int structure, int cell) {

        public static final Cursor START = new Cursor(0, 0);
    }

    /** A cursor made safe for {@code structures} buildings: past the end (or negative) starts again at the top. */
    public static Cursor normalise(Cursor cursor, int structures) {
        if (cursor == null || structures <= 0 || cursor.structure() < 0 || cursor.structure() >= structures
                || cursor.cell() < 0) {
            return Cursor.START;
        }
        return cursor;
    }

    /** The first cell of the next building, wrapping round to the first. */
    public static Cursor nextStructure(Cursor cursor, int structures) {
        if (structures <= 0) {
            return Cursor.START;
        }
        return new Cursor(Math.floorMod(cursor.structure() + 1, structures), 0);
    }

    /** The next cell: the next one of the same building, or the first of the next building once it has none left. */
    public static Cursor nextCell(Cursor cursor, int cells, int structures) {
        if (cursor.cell() + 1 < cells) {
            return new Cursor(cursor.structure(), cursor.cell() + 1);
        }
        return nextStructure(cursor, structures);
    }

    /**
     * Cells the survey may look at this cycle: the configured budget, or none while the repair queue is
     * full (nothing found could be queued).
     */
    public static int surveyBudget(int configured, int queued, int cap) {
        if (configured <= 0 || queued >= cap) {
            return 0;
        }
        return configured;
    }

    // --- materials ---------------------------------------------------------------------

    /** What one repaired block takes from colony storage. */
    public enum Material {
        /** One of the building's own blueprint material that the block is (a plank for an oak plank). */
        BLUEPRINT,
        /** One of the block's own item (a stair for a stair, a pane for a pane). */
        OWN_ITEM,
        /** The block has no item: the cell cannot be paid for and is left. */
        NONE
    }

    /**
     * The material a repaired block is paid with: the blueprint's material that matches the block's item
     * when there is one, otherwise the block's own item, otherwise nothing.
     */
    public static Material material(boolean blueprintMatch, boolean hasItem) {
        if (!hasItem) {
            return Material.NONE;
        }
        return blueprintMatch ? Material.BLUEPRINT : Material.OWN_ITEM;
    }

    // --- path cells --------------------------------------------------------------------

    /** What happens to a laid path cell. */
    public enum PathVerdict {
        /** Still a path. */
        KEEP,
        /** Damaged, and ground a path may be laid on again: back to the pending list. */
        REQUEUE,
        /** Something else is there now (a block, a building) or the ground has moved: forget it. */
        DROP
    }

    /**
     * The decision for one laid path cell.
     *
     * @param isPath      whether the cell still holds a path block
     * @param allowed     whether the column is in the claim and off every building ground and reserve
     * @param heightDelta the ground block's height now, less the laid cell's height (0 when the path was turned
     *                    back to plain ground in place, -1 when it was dug out; +1 or more when something stands
     *                    on it)
     * @param layable     whether that ground block passes the path ground rules
     */
    public static PathVerdict pathVerdict(boolean isPath, boolean allowed, int heightDelta, boolean layable) {
        if (isPath) {
            return PathVerdict.KEEP;
        }
        if (!allowed || heightDelta > 0 || heightDelta < -1 || !layable) {
            return PathVerdict.DROP;
        }
        return PathVerdict.REQUEUE;
    }
}
