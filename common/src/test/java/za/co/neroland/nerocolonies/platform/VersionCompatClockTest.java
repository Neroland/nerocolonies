package za.co.neroland.nerocolonies.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The Neran day clock: the level clock while it works, the game time once it has thrown. */
class VersionCompatClockTest {

    @AfterEach
    void reset() {
        VersionCompat.resetClockForTest();
    }

    @Test
    @DisplayName("a working clock is read as is")
    void working() {
        assertEquals(6_000L, VersionCompat.clockOr(() -> 6_000L, () -> 99L));
    }

    @Test
    @DisplayName("a clock that throws falls back to game time, and is never asked again")
    void throwing() {
        AtomicInteger asked = new AtomicInteger();
        assertEquals(99L, VersionCompat.clockOr(() -> {
            asked.incrementAndGet();
            throw new IllegalStateException("no time marker");
        }, () -> 99L));
        assertEquals(100L, VersionCompat.clockOr(() -> {
            asked.incrementAndGet();
            return 6_000L;
        }, () -> 100L));
        assertEquals(1, asked.get());
    }
}
