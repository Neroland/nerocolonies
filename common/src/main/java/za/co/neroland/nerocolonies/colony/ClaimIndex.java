package za.co.neroland.nerocolonies.colony;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongConsumer;
import java.util.stream.Stream;

/**
 * Which claims reach into a chunk, for each world on its own: colonies on two worlds may well stand at the same
 * coordinates. Two claims beside each other in one world can share a chunk at their edge, so a chunk may hold more
 * than one id, and the caller still tests the exact square. Derived data, never saved.
 *
 * @param <D> what names a world
 */
final class ClaimIndex<D> {

    private final Map<D, Map<Long, List<UUID>>> worlds = new HashMap<>();

    /** Files a claim: a square of {@code radius} blocks around {@code x}, {@code z}. */
    void add(D world, int x, int z, int radius, UUID id) {
        Map<Long, List<UUID>> chunks = this.worlds.computeIfAbsent(world, key -> new HashMap<>());
        forEachChunk(x, z, radius, chunk -> {
            List<UUID> ids = chunks.getOrDefault(chunk, List.of());
            if (!ids.contains(id)) {
                chunks.put(chunk, with(ids, id));
            }
        });
    }

    /** Takes a claim out again, with the place and radius it was filed under. */
    void remove(D world, int x, int z, int radius, UUID id) {
        Map<Long, List<UUID>> chunks = this.worlds.get(world);
        if (chunks == null) {
            return;
        }
        forEachChunk(x, z, radius, chunk -> chunks.computeIfPresent(chunk, (key, ids) -> {
            List<UUID> left = ids.stream().filter(other -> !other.equals(id)).toList();
            return left.isEmpty() ? null : left;
        }));
        if (chunks.isEmpty()) {
            this.worlds.remove(world);
        }
    }

    /** The claims that reach into the chunk of this block. */
    List<UUID> at(D world, int x, int z) {
        Map<Long, List<UUID>> chunks = this.worlds.get(world);
        return chunks == null ? List.of() : chunks.getOrDefault(key(x >> 4, z >> 4), List.of());
    }

    void clear() {
        this.worlds.clear();
    }

    private static List<UUID> with(List<UUID> ids, UUID id) {
        return Stream.concat(ids.stream(), Stream.of(id)).toList();
    }

    private static void forEachChunk(int x, int z, int radius, LongConsumer action) {
        for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++) {
            for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) {
                action.accept(key(cx, cz));
            }
        }
    }

    private static long key(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xffffffffL);
    }
}
