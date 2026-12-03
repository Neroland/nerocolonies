package za.co.neroland.nerocolonies.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The storage screen reopens on the remembered page, only for the same colony. */
class StoragePageMemoryTest {

    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID COLONY = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-0000000000bb");

    @AfterEach
    void reset() {
        StoragePageMemory.clear();
    }

    @Test
    void unknownStartsOnFirstPage() {
        assertEquals(0, StoragePageMemory.recall(PLAYER, COLONY));
        assertEquals(0, StoragePageMemory.recall((UUID) null, COLONY));
        assertEquals(0, StoragePageMemory.recall(PLAYER, null));
    }

    @Test
    void remembersPerColony() {
        StoragePageMemory.remember(PLAYER, COLONY, 3);
        assertEquals(3, StoragePageMemory.recall(PLAYER, COLONY));
        assertEquals(0, StoragePageMemory.recall(PLAYER, OTHER));
        StoragePageMemory.remember(PLAYER, OTHER, 1);
        assertEquals(0, StoragePageMemory.recall(PLAYER, COLONY));
    }

    @Test
    void forgetAndNegatives() {
        StoragePageMemory.remember(PLAYER, COLONY, -4);
        assertEquals(0, StoragePageMemory.recall(PLAYER, COLONY));
        StoragePageMemory.remember(PLAYER, COLONY, 2);
        StoragePageMemory.forget(PLAYER);
        assertEquals(0, StoragePageMemory.recall(PLAYER, COLONY));
    }
}
