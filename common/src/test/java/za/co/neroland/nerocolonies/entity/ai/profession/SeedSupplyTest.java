package za.co.neroland.nerocolonies.entity.ai.profession;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Which seed kinds a Farmer can sow: what it carries as well as what the colony stores. */
class SeedSupplyTest {

    private static final List<String> KINDS = List.of("wheat_seeds", "carrot", "potato", "beetroot_seeds");

    private static List<String> available(Map<String, Integer> carried, Map<String, Integer> stored) {
        return SeedSupply.available(KINDS, kind -> carried.getOrDefault(kind, 0),
                kind -> stored.getOrDefault(kind, 0));
    }

    @Test
    @DisplayName("nothing carried and nothing stored: nothing to sow")
    void none() {
        assertEquals(List.of(), available(Map.of(), Map.of()));
    }

    @Test
    @DisplayName("seed in the Farmer's pocket is sowable with none in storage")
    void pocketOnly() {
        assertEquals(List.of("wheat_seeds"), available(Map.of("wheat_seeds", 3), Map.of()));
    }

    @Test
    @DisplayName("carried and stored kinds merge, once each, in preference order")
    void merged() {
        assertEquals(List.of("wheat_seeds", "potato", "beetroot_seeds"),
                available(Map.of("beetroot_seeds", 1, "wheat_seeds", 2), Map.of("potato", 5, "wheat_seeds", 1)));
    }
}
