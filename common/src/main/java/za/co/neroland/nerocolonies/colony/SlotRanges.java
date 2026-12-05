package za.co.neroland.nerocolonies.colony;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Cached {@code int[]} runs of container indices, for {@code WorldlyContainer#getSlotsForFace} on the
 * boxes and the beacon. Colony storage has no fixed size since 1.2.0, so these arrays are built for
 * the current size instead of once; pipes ask for them every transfer, so a run of a given offset and
 * length is built once and shared. Callers must not modify the returned array. Pure; unit-tested.
 */
public final class SlotRanges {

    private static final ConcurrentHashMap<Long, int[]> CACHE = new ConcurrentHashMap<>();

    /** The most runs kept; a colony only ever has a few sizes in play at once. */
    private static final int MAX_CACHED = 64;

    private SlotRanges() {
    }

    /** {@code offset, offset + 1, ..., offset + count - 1}. */
    public static int[] of(int offset, int count) {
        if (count <= 0) {
            return new int[0];
        }
        long key = ((long) offset << 32) | (count & 0xFFFFFFFFL);
        int[] cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        int[] run = new int[count];
        for (int i = 0; i < count; i++) {
            run[i] = offset + i;
        }
        if (CACHE.size() >= MAX_CACHED) {
            CACHE.clear();
        }
        CACHE.put(key, run);
        return run;
    }

    /** {@code head} followed by {@link #of(int, int) of(offset, count)}, as a new array. */
    public static int[] concat(int[] head, int offset, int count) {
        int[] tail = of(offset, count);
        int[] out = new int[head.length + tail.length];
        System.arraycopy(head, 0, out, 0, head.length);
        System.arraycopy(tail, 0, out, head.length, tail.length);
        return out;
    }
}
