package za.co.neroland.nerocolonies.colony.streets;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * How many steps Nerans have taken on each path cell lately. Session memory only: what has become a street is
 * saved, the counting starts again with the server. Counts halve once a day, so a street is a busy path and not
 * merely an old one.
 *
 * <p>Pure. Unit-tested.
 */
public final class Footfall {

    static final int MAX_CELLS = 8192;
    private static final int MAX_STEPS = 10_000;

    private final Map<Long, Integer> steps = new HashMap<>();
    private long halved = Long.MIN_VALUE;

    /** Counts one Neran stepping on a cell. */
    public void step(long column) {
        Integer known = this.steps.get(column);
        if (known == null && this.steps.size() >= MAX_CELLS) {
            return;
        }
        this.steps.put(column, known == null ? 1 : Math.min(MAX_STEPS, known + 1));
    }

    public int at(long column) {
        return this.steps.getOrDefault(column, 0);
    }

    public Map<Long, Integer> all() {
        return this.steps;
    }

    public void forget(long column) {
        this.steps.remove(column);
    }

    /** Halves every count when another day has gone by. */
    public void day(long gameTime, long length) {
        if (this.halved == Long.MIN_VALUE || gameTime < this.halved) {
            this.halved = gameTime;
            return;
        }
        if (gameTime - this.halved < length) {
            return;
        }
        this.halved = gameTime;
        Iterator<Map.Entry<Long, Integer>> all = this.steps.entrySet().iterator();
        while (all.hasNext()) {
            Map.Entry<Long, Integer> entry = all.next();
            if (entry.getValue() <= 1) {
                all.remove();
            } else {
                entry.setValue(entry.getValue() / 2);
            }
        }
    }
}
