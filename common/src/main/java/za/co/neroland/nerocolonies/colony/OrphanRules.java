package za.co.neroland.nerocolonies.colony;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/**
 * Which of a colony's building records to forget once their blueprint is gone (since 0.18.0): pure decisions,
 * unit-tested. {@link ColonyConstruction.Plan#forgetOrphans} applies them; {@link ColonyOrphans} decides when.
 *
 * <p>A record is an <b>orphan</b> when its blueprint id no longer resolves, the usual cause being a removed mod
 * that shipped mod buildings. NeroColonies' own ids are never orphans: a missing {@code nerocolonies:} blueprint
 * means a broken or overridden load, never a removed mod, and its record waits for the content to come back.
 *
 * <p>Upgrade chains: a building is kept at its current level while that level's blueprint resolves, whatever
 * happened to the levels above it (it simply stops upgrading). An upgrade under way to a level that is gone is
 * abandoned and the building stays as it stands; a building whose own level is gone is forgotten, and an
 * upgrade of it under way is abandoned with it.
 */
public final class OrphanRules {

    private OrphanRules() {
    }

    /** Whether an id is an orphan: not NeroColonies' own, and not among the loaded blueprints. */
    public static boolean orphan(Identifier id, Predicate<Identifier> loaded) {
        return !za.co.neroland.nerocolonies.content.ModBuildingRules.OWN.equals(id.getNamespace())
                && !loaded.test(id);
    }

    /**
     * What to forget.
     *
     * @param keepStructures indices (into the structure list) of the buildings that stay, in order
     * @param abandonActive  whether the build under way goes
     * @param upgrading      the index, among the kept buildings, of the building under upgrade, or -1
     * @param keepQueued     indices of the hand-placed plans that stay, in order
     * @param orphans        every orphaned blueprint id found, sorted, for the report
     */
    public record Verdict(List<Integer> keepStructures, boolean abandonActive, int upgrading,
            List<Integer> keepQueued, List<Identifier> orphans) {

        /** Whether anything at all is forgotten. */
        public boolean changes(int structures, int queued) {
            return this.abandonActive || this.keepStructures.size() != structures || this.keepQueued.size() != queued
                    || !this.orphans.isEmpty();
        }
    }

    /**
     * Plans the forgetting for one colony.
     *
     * @param structures the finished buildings' blueprint ids, in record order
     * @param active     the blueprint under construction, or null
     * @param upgrading  the index of the building the active build upgrades, or -1 for a new building
     * @param queued     the hand-placed plans' blueprint ids, in queue order
     * @param tallies    the blueprint ids the build tally counts
     * @param orphan     answers whether an id is an orphan (see {@link #orphan})
     */
    public static Verdict plan(List<Identifier> structures, @Nullable Identifier active, int upgrading,
            List<Identifier> queued, Iterable<Identifier> tallies, Predicate<Identifier> orphan) {
        TreeMap<String, Identifier> names = new TreeMap<>();
        List<Integer> keep = new ArrayList<>(structures.size());
        int newUpgrading = -1;
        boolean upgradeTargetGone = false;
        for (int i = 0; i < structures.size(); i++) {
            Identifier id = structures.get(i);
            if (orphan.test(id)) {
                names.put(id.toString(), id);
                if (i == upgrading) {
                    upgradeTargetGone = true;
                }
                continue;
            }
            if (i == upgrading) {
                newUpgrading = keep.size();
            }
            keep.add(i);
        }
        boolean abandon = false;
        if (active != null) {
            if (orphan.test(active)) {
                names.put(active.toString(), active);
                abandon = true;
            } else if (upgradeTargetGone) {
                abandon = true; // the building it was upgrading is forgotten
            }
        }
        List<Integer> keepQueued = new ArrayList<>(queued.size());
        for (int i = 0; i < queued.size(); i++) {
            if (orphan.test(queued.get(i))) {
                names.put(queued.get(i).toString(), queued.get(i));
            } else {
                keepQueued.add(i);
            }
        }
        for (Identifier id : tallies) {
            if (orphan.test(id)) {
                names.put(id.toString(), id);
            }
        }
        List<Identifier> orphans = new ArrayList<>(names.values());
        return new Verdict(List.copyOf(keep), abandon, abandon || active == null ? -1 : newUpgrading,
                List.copyOf(keepQueued), List.copyOf(orphans));
    }
}
