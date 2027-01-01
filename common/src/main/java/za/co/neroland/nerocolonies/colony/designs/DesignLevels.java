package za.co.neroland.nerocolonies.colony.designs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.plan.Plan;

/**
 * Fits a drawing onto the level below it (since 1.16.0). A colony sets a higher level so that the one below stands in
 * the middle from left to right and both have the same front. A player just marks the bigger house, so this finds
 * where the old one is in it, by the blocks both have, and widens the drawing with empty ground until that is true.
 * Pure: it compares block texts and knows no Minecraft class.
 */
public final class DesignLevels {

    /** Most pairs of blocks looked at to find the place. */
    private static final int MOST_PAIRS = 20_000;

    /** How many of the likeliest places are compared block by block. */
    private static final int MOST_PLACES = 24;

    /** Where the lower level lies in the drawing of the next one. */
    record Shift(int x, int z) {
    }

    /** The widened drawing, or why there is none. */
    public record Fitted(@Nullable Plan plan, @Nullable DesignProblem problem) {
    }

    private DesignLevels() {
    }

    /** {@code next} widened to fit onto {@code before}. Both face south. */
    public static Fitted fit(Plan before, Plan next) {
        Shift shift = find(before, next);
        if (shift == null) {
            return new Fitted(null, DesignProblem.LEVEL_DIFFERENT);
        }
        int front = shift.z() + before.sizeZ();
        int left = Math.max(0, shift.x());
        int right = Math.max(0, next.sizeX() - shift.x() - before.sizeX());
        int margin = Math.max(left, right);
        int fromX = shift.x() - margin;
        int fromZ = Math.min(0, shift.z());
        List<Plan.Cell> cells = new ArrayList<>(next.cells().size());
        for (Plan.Cell cell : next.cells()) {
            if (cell.z() >= front) {
                return new Fitted(null, DesignProblem.LEVEL_FRONT);
            }
            cells.add(new Plan.Cell(cell.x() - fromX, cell.y(), cell.z() - fromZ, cell.block()));
        }
        return new Fitted(new Plan(next.name(), before.sizeX() + 2 * margin, Math.max(before.sizeY(), next.sizeY()),
                front - fromZ, next.front(), next.blocks(), cells, next.extra()), null);
    }

    /** Where {@code before} lies in {@code next}; null when they have hardly anything in common. */
    @Nullable
    static Shift find(Plan before, Plan next) {
        Map<String, List<Plan.Cell>> old = byBlock(before);
        Map<String, List<Plan.Cell>> now = byBlock(next);
        List<String> shared = old.keySet().stream().filter(now::containsKey)
                .sorted(Comparator.comparingLong((String text) -> (long) old.get(text).size() * now.get(text).size())
                        .thenComparing(Comparator.naturalOrder())).toList();
        Map<Long, Integer> votes = new HashMap<>();
        long pairs = 0;
        for (String text : shared) {
            pairs += (long) old.get(text).size() * now.get(text).size();
            if (pairs > MOST_PAIRS && !votes.isEmpty()) {
                break;
            }
            int looked = 0;
            for (Plan.Cell a : old.get(text)) {
                for (Plan.Cell b : now.get(text)) {
                    if (looked++ < MOST_PAIRS && a.y() == b.y()) {
                        votes.merge(key(b.x() - a.x(), b.z() - a.z()), 1, Integer::sum);
                    }
                }
            }
        }
        List<Shift> places = new ArrayList<>();
        places.add(new Shift(Math.floorDiv(next.sizeX() - before.sizeX(), 2), next.sizeZ() - before.sizeZ()));
        votes.entrySet().stream().sorted(Map.Entry.<Long, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey())).limit(MOST_PLACES)
                .forEach(entry -> places.add(new Shift((int) (entry.getKey() >> 32), entry.getKey().intValue())));
        Map<Long, String> there = new HashMap<>();
        for (Plan.Cell cell : next.cells()) {
            there.put(cell(cell.x(), cell.y(), cell.z()), next.blocks().get(cell.block()));
        }
        Shift best = null;
        int most = 0;
        for (Shift place : places) {
            int same = 0;
            for (Plan.Cell cell : before.cells()) {
                if (before.blocks().get(cell.block())
                        .equals(there.get(cell(cell.x() + place.x(), cell.y(), cell.z() + place.z())))) {
                    same++;
                }
            }
            if (same > most) {
                best = place;
                most = same;
            }
        }
        // At least a tenth of the old house is still there, or they are two different houses.
        return best != null && most * 10 >= before.cells().size() ? best : null;
    }

    private static Map<String, List<Plan.Cell>> byBlock(Plan plan) {
        Map<String, List<Plan.Cell>> out = new TreeMap<>();
        for (Plan.Cell cell : plan.cells()) {
            out.computeIfAbsent(plan.blocks().get(cell.block()), text -> new ArrayList<>()).add(cell);
        }
        return out;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    private static long cell(int x, int y, int z) {
        return (long) (x & 0xFFFF) << 32 | (long) (y & 0xFFFF) << 16 | z & 0xFFFF;
    }
}
