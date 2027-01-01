package za.co.neroland.nerocolonies.colony.walls;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.Paths;

class ColonyWallsCodecTest {

    private static final UUID HOME = UUID.fromString("5a1d2c3b-7e4f-4a6b-8c9d-0e1f2a3b4c5d");

    private static ColonyWalls.Account account() {
        Map<Long, Integer> ground = new HashMap<>();
        for (int x = -4; x <= 34; x++) {
            for (int z = -4; z <= 4; z++) {
                ground.put(Paths.pack(x, z), 64 - Math.floorDiv(x, 16));
            }
        }
        ColonyWalls.Account account = new ColonyWalls.Account(HOME);
        account.walls.put(1, new Wall(1, false, 1, WallGrade.STONE, WallRules.line(0, 0, 30, 0), ground,
                List.of(Paths.pack(15, 0))));
        account.replan();
        return account;
    }

    private static JsonObject save(ColonyWalls.Account account) {
        return ColonyWalls.Account.CODEC.encodeStart(JsonOps.INSTANCE, account).result().orElseThrow()
                .getAsJsonObject();
    }

    private static ColonyWalls.Account load(JsonObject saved) {
        return ColonyWalls.Account.CODEC.parse(JsonOps.INSTANCE, saved).result().orElseThrow();
    }

    @Test
    void anAccountRoundTrips() {
        ColonyWalls.Account account = account();
        int all = account.waiting();
        assertTrue(all > 100);
        account.stands(account.queue.values().iterator().next());
        account.bells.add(BlockPos.asLong(3, 70, 3));
        JsonObject saved = save(account);
        assertEquals(Set.of("colony", "walls", "built", "bells"), saved.keySet());
        ColonyWalls.Account read = load(saved);
        assertEquals(HOME, read.colony());
        assertEquals(account.walls(), read.walls());
        assertEquals(1, read.standingBlocks());
        assertEquals(all - 1, read.waiting());
        assertEquals(account.built, read.built);
        assertEquals(account.bells(), read.bells());
        assertEquals(1, read.gates());
    }

    @Test
    void aBetterWallReplacesBlockByBlock() {
        ColonyWalls.Account account = account();
        for (WallPiece piece : List.copyOf(account.queue.values())) {
            account.stands(piece);
        }
        int all = account.standingBlocks();
        assertEquals(0, account.waiting());
        account.walls.put(1, account.walls.get(1).withGrade(WallGrade.ALLOY));
        account.replan();
        assertEquals(all, account.waiting());
        assertEquals(0, account.leaving(), "nothing is torn down first");
    }

    @Test
    void aGivenUpWallComesDownFromTheTop() {
        ColonyWalls.Account account = account();
        for (WallPiece piece : List.copyOf(account.queue.values())) {
            account.stands(piece);
        }
        account.walls.clear();
        account.replan();
        assertEquals(account.standingBlocks(), account.leaving());
        int last = Integer.MAX_VALUE;
        for (WallPiece piece : account.down.values()) {
            if (!piece.part().hangs()) {
                assertTrue(BlockPos.getY(piece.pos()) <= last);
                last = BlockPos.getY(piece.pos());
            }
        }
    }

    @Test
    void aPlayersBlockInTheWayIsLeftAlone() {
        ColonyWalls.Account account = account();
        WallPiece piece = account.queue.values().iterator().next();
        account.stands(piece);
        int waiting = account.waiting();
        account.lost(piece.pos(), false);
        assertEquals(waiting, account.waiting());
        account.requeue();
        assertEquals(waiting, account.waiting());
        assertNotNull(account.wallAt(Paths.pack(5, 0)));
    }
}
