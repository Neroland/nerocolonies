package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One colony's repair queue (since 0.17.0): damaged cells, as packed block positions, in the order the survey
 * found them, each with the packed corner of the building it belongs to. Capped; a cell is queued once.
 * Session memory only: nothing here is saved, and the next survey finds the damage again after a restart.
 *
 * <p>Pure Java (no world, no server); unit-tested.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Every position is a block of a colony building.
 */
public final class RepairQueue {

    private final int cap;
    private final Map<Long, Long> cells = new LinkedHashMap<>();

    public RepairQueue(int cap) {
        this.cap = Math.max(0, cap);
    }

    /** The most cells the queue holds. */
    public int cap() {
        return this.cap;
    }

    /** How many cells are queued. */
    public int size() {
        return this.cells.size();
    }

    public boolean isEmpty() {
        return this.cells.isEmpty();
    }

    public boolean isFull() {
        return this.cells.size() >= this.cap;
    }

    public boolean contains(long cell) {
        return this.cells.containsKey(cell);
    }

    /**
     * Queues a damaged cell of the building whose corner is {@code origin}.
     *
     * @return whether it was added (false when already queued or the queue is full)
     */
    public boolean offer(long cell, long origin) {
        if (this.cells.containsKey(cell) || this.cells.size() >= this.cap) {
            return false;
        }
        this.cells.put(cell, origin);
        return true;
    }

    /** The corner of the building a queued cell belongs to, or null when it is not queued. */
    public Long originOf(long cell) {
        return this.cells.get(cell);
    }

    /** Takes a cell off the queue; returns whether it was there. */
    public boolean remove(long cell) {
        return this.cells.remove(cell) != null;
    }

    /** Moves a queued cell to the back (a cell nobody could reach waits its turn again). */
    public boolean moveToBack(long cell) {
        Long origin = this.cells.remove(cell);
        if (origin == null) {
            return false;
        }
        this.cells.put(cell, origin);
        return true;
    }

    /** The first {@code limit} queued cells, in queue order (a copy). */
    public List<Long> first(int limit) {
        List<Long> out = new ArrayList<>(Math.min(Math.max(0, limit), this.cells.size()));
        Iterator<Long> it = this.cells.keySet().iterator();
        while (it.hasNext() && out.size() < limit) {
            out.add(it.next());
        }
        return out;
    }

    /** Every queued cell, in queue order (a copy). */
    public List<Long> all() {
        return new ArrayList<>(this.cells.keySet());
    }

    public void clear() {
        this.cells.clear();
    }
}
