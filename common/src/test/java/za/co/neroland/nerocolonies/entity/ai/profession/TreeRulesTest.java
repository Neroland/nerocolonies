package za.co.neroland.nerocolonies.entity.ai.profession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Leaf felling, the matching sapling, and which leaves belong to one tree. */
class TreeRulesTest {

    @Test
    @DisplayName("natural leaves may be felled; player-placed leaves and logs may not")
    void leaves() {
        assertTrue(TreeRules.mayFellLeaf(true, false));
        assertFalse(TreeRules.mayFellLeaf(true, true));
        assertFalse(TreeRules.mayFellLeaf(false, false));
    }

    @Test
    @DisplayName("the matching sapling is tried first, and only when it can be planted")
    void replant() {
        List<String> fallbacks = List.of("oak_sapling", "birch_sapling", "spruce_sapling");
        assertEquals(List.of("birch_sapling", "oak_sapling"),
                TreeRules.replantOrder("birch_sapling", fallbacks, name -> !name.startsWith("spruce")));
        assertEquals(List.of("oak_sapling"),
                TreeRules.replantOrder("jungle_sapling", fallbacks, "oak_sapling"::equals));
        assertTrue(TreeRules.replantOrder(null, List.of(), name -> true).isEmpty());
        assertEquals("oak_sapling", WorkGeometry.saplingFor("oak_log"));
    }

    @Test
    @DisplayName("leaves are collected from the stump, capped, and not through air past the reach")
    void collect() {
        BlockPos stump = new BlockPos(0, 64, 0);
        Set<Long> leaves = new HashSet<>();
        leaves.add(new BlockPos(1, 64, 0).asLong());
        leaves.add(new BlockPos(2, 64, 0).asLong());
        leaves.add(new BlockPos(1, 65, 0).asLong());
        leaves.add(new BlockPos(0, 70, 0).asLong()); // above the reach of 2
        List<BlockPos> found = TreeRules.collectLeaves(List.of(stump),
                pos -> leaves.contains(pos.asLong()), 48, 2);
        assertEquals(3, found.size());
        assertFalse(found.contains(new BlockPos(0, 70, 0)));
        assertFalse(found.contains(stump));
        List<BlockPos> capped = TreeRules.collectLeaves(List.of(stump),
                pos -> leaves.contains(pos.asLong()), 1, 6);
        assertEquals(1, capped.size());
        assertTrue(TreeRules.collectLeaves(List.of(), pos -> true, 8, 4).isEmpty());
    }
}
