package za.co.neroland.nerocolonies.entity.ai.profession;

import za.co.neroland.nerocolonies.entity.ColonistEntity;

/**
 * What a Neran is doing right now, and the last thing it finished. The task and the result are a
 * byte each on the entity, so a player looking at the Neran and the {@code colony workers} command
 * both read the same words. Counts are for this session only and are never saved.
 *
 * <p>Ordinals are synced. Append new values; do not reorder.
 */
public final class WorkLedger {

    /** The work a Neran is in the middle of. */
    public enum Task {
        NONE("none"),
        MINING("mining"),
        LIGHTING("lighting"),
        FELLING("felling"),
        REPLANTING("replanting"),
        HARVESTING("harvesting"),
        TILLING("tilling"),
        SOWING("sowing"),
        HAULING("hauling"),
        PATROLLING("patrolling"),
        TENDING("tending"),
        REPAIRING("repairing"),
        FISHING("fishing"),
        BUILDING("building"),
        IDLE("idle"),
        ORDER("order"),
        // One for each job of a building, named like its Duty (since 2.0.0).
        RELICS("relics"),
        WATCH("watch"),
        NOTICES("notices"),
        PATTERNS("patterns"),
        CHARTS("charts"),
        MUSIC("music"),
        DELIVERIES("deliveries"),
        TROPHIES("trophies"),
        GAMES("games"),
        ROBOTS("robots"),
        TEACHING("teaching"),
        HOSTING("hosting"),
        LEARNING("learning"),
        GUIDING("guiding");

        private final String id;

        Task(String id) {
            this.id = id;
        }

        /** Translation key {@code neran.nerocolonies.task.<id>}. */
        public String key() {
            return "neran.nerocolonies.task." + this.id;
        }

        public static Task byOrdinal(int ordinal) {
            Task[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : NONE;
        }
    }

    /** The last thing a work stroke finished. */
    public enum Result {
        NONE("none"),
        DUG("dug"),
        LIT("lit"),
        FELLED("felled"),
        REPLANTED("replanted"),
        HARVESTED("harvested"),
        SOWN("sown"),
        TILLED("tilled"),
        NO_TOOL("no_tool"),
        STORAGE_FULL("storage_full"),
        NO_TARGET("no_target"),
        RESTING("resting"),
        CAUGHT("caught"),
        PLACED("placed");

        private final String id;

        Result(String id) {
            this.id = id;
        }

        /** Translation key {@code neran.nerocolonies.result.<id>}. */
        public String key() {
            return "neran.nerocolonies.result." + this.id;
        }

        public static Result byOrdinal(int ordinal) {
            Result[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : NONE;
        }
    }

    private WorkLedger() {
    }

    /**
     * Records the task. A result of {@link Result#NONE} leaves the previous result. {@code produced}
     * adds one to the session gather count.
     */
    public static void note(ColonistEntity neran, Task task, Result result, boolean produced) {
        if (neran == null) {
            return;
        }
        WorkMemory memory = neran.workMemory();
        memory.task = task == null ? Task.NONE : task;
        if (result != null && result != Result.NONE) {
            memory.result = result;
        }
        if (produced && memory.gathered < Integer.MAX_VALUE) {
            memory.gathered++;
        }
        neran.syncWork(memory.task, memory.result, memory.gathered);
    }

    /** The task a trade shows when its own behaviour has not named a finer one. */
    public static Task taskFor(String behaviourPath) {
        if (behaviourPath == null || behaviourPath.isBlank()) {
            return Task.TENDING;
        }
        String path = behaviourPath;
        int colon = path.lastIndexOf(':');
        if (colon >= 0) {
            path = path.substring(colon + 1);
        }
        return switch (path) {
            case "miner" -> Task.MINING;
            case "forester" -> Task.FELLING;
            case "farmer" -> Task.HARVESTING;
            case "builder" -> Task.BUILDING;
            case "hauler", "porter" -> Task.HAULING;
            case "guard" -> Task.PATROLLING;
            case "fisher" -> Task.FISHING;
            case "mason" -> Task.REPAIRING;
            case "teacher" -> Task.TEACHING;
            case "innkeeper" -> Task.HOSTING;
            default -> Task.TENDING;
        };
    }
}
