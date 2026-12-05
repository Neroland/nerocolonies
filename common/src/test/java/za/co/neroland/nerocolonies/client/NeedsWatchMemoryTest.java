package za.co.neroland.nerocolonies.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Locks the needs overlay's remembered-colony list: order, cap, forgetting, parsing and the file. */
class NeedsWatchMemoryTest {

    private static final String A = "00000000-0000-0000-0000-00000000000a";
    private static final String B = "00000000-0000-0000-0000-00000000000b";

    @Test
    void rememberMovesToFrontWithoutDuplicates() {
        List<String> ids = NeedsWatchMemory.remember(List.of(), A);
        ids = NeedsWatchMemory.remember(ids, B);
        assertEquals(List.of(B, A), ids);
        assertEquals(List.of(A, B), NeedsWatchMemory.remember(ids, A));
    }

    @Test
    void rememberIgnoresInvalidIds() {
        assertEquals(List.of(A), NeedsWatchMemory.remember(List.of(A), "not-a-colony"));
        assertEquals(List.of(A), NeedsWatchMemory.remember(List.of(A), ""));
    }

    @Test
    void rememberCapsTheList() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < NeedsWatchMemory.MAX_ENTRIES + 5; i++) {
            ids = new ArrayList<>(NeedsWatchMemory.remember(ids, UUID.randomUUID().toString()));
        }
        assertEquals(NeedsWatchMemory.MAX_ENTRIES, ids.size());
    }

    @Test
    void forgetRemovesOnlyThatColony() {
        assertEquals(List.of(B), NeedsWatchMemory.forget(List.of(A, B), A));
        assertEquals(List.of(A, B), NeedsWatchMemory.forget(List.of(A, B), "other"));
    }

    @Test
    void parseSkipsJunkAndDuplicates() {
        assertEquals(List.of(A, B), NeedsWatchMemory.parse(A + "\n\njunk\r\n " + B + " \n" + A + "\n"));
    }

    @Test
    void fileRoundTripAndEmptyListDeletesIt(@TempDir Path dir) {
        Path file = dir.resolve("sub").resolve(NeedsWatchMemory.FILE_NAME);
        assertEquals(List.of(), NeedsWatchMemory.load(file));
        assertTrue(NeedsWatchMemory.save(file, List.of(B, A)));
        assertEquals(List.of(B, A), NeedsWatchMemory.load(file));
        assertTrue(NeedsWatchMemory.save(file, List.of()));
        assertFalse(Files.exists(file));
        assertFalse(NeedsWatchMemory.save(null, List.of(A)));
    }
}
