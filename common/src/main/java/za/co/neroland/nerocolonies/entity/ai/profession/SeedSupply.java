package za.co.neroland.nerocolonies.entity.ai.profession;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Where a Farmer's seed comes from (pure, unit-tested). Seed a Farmer carries (the harvest it has not walked to a
 * box yet, or what it cut from wild grass) is sown before the colony's stored seed, so a Farmer never has to walk
 * its seeds to storage first, and a colony whose seeds are all in a Farmer's pocket still gets its field sown.
 * Nothing is ever made from nothing: a seed is sown only when one is taken from the pocket or from storage.
 */
final class SeedSupply {

    private SeedSupply() {
    }

    /**
     * The seed kinds a Farmer can sow, in {@code kinds} order: every kind it carries or the colony stores.
     *
     * @param kinds   the sowable seed kinds, in preference order
     * @param carried how many of a kind the Farmer carries
     * @param stored  how many of a kind the colony stores; asked only for kinds the Farmer does not carry
     */
    static List<String> available(List<String> kinds, ToIntFunction<String> carried, ToIntFunction<String> stored) {
        List<String> out = new ArrayList<>();
        for (String kind : kinds) {
            if (carried.applyAsInt(kind) > 0 || stored.applyAsInt(kind) > 0) {
                out.add(kind);
            }
        }
        return out;
    }
}
