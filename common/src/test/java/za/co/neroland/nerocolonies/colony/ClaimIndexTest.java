package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Covers {@link ClaimIndex}, which answers whose ground a block stands on. */
class ClaimIndexTest {

    private static final UUID HOME = new UUID(1, 1);
    private static final UUID OTHER = new UUID(2, 2);

    private final ClaimIndex<String> index = new ClaimIndex<>();

    @Test
    @DisplayName("A claim on another world at the same coordinates leaves the first one alone")
    void worldsAreSeparate() {
        this.index.add("overworld", 0, 0, 48, HOME);
        this.index.add("luna", 0, 0, 48, OTHER);
        assertEquals(List.of(HOME), this.index.at("overworld", 8, 11));
        assertEquals(List.of(OTHER), this.index.at("luna", 8, 11));

        this.index.remove("luna", 0, 0, 48, OTHER);
        assertEquals(List.of(HOME), this.index.at("overworld", 8, 11));
        assertEquals(List.of(), this.index.at("luna", 8, 11));
    }

    @Test
    @DisplayName("Two claims that meet inside a chunk are both found there")
    void neighboursShareAChunk() {
        this.index.add("overworld", 0, 0, 20, HOME);
        this.index.add("overworld", 45, 0, 20, OTHER);
        assertEquals(List.of(HOME, OTHER), this.index.at("overworld", 20, 0));
        this.index.remove("overworld", 0, 0, 20, HOME);
        assertEquals(List.of(OTHER), this.index.at("overworld", 20, 0));
        assertEquals(List.of(), this.index.at("overworld", 0, 0));
    }

    @Test
    @DisplayName("A claim reaches its edge on both sides of zero, and filing it twice counts once")
    void edges() {
        this.index.add("overworld", -10, -10, 48, HOME);
        this.index.add("overworld", -10, -10, 48, HOME);
        assertEquals(List.of(HOME), this.index.at("overworld", -58, 38));
        assertEquals(List.of(), this.index.at("overworld", -80, 0));
    }
}
