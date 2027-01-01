package za.co.neroland.nerocolonies.content;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.duty.Duty;

/** The rules a {@link DutyDefinition} must keep (since 1.15.0). Pure: no world, no registry. */
public final class DutyRules {

    public static final int MAX_BUILDINGS = 32;
    public static final int MAX_LINES = 128;
    public static final int MAX_COUNT = 1_024;
    public static final int MAX_REWARD = 64;
    public static final int MAX_REPUTATION = 100;
    public static final int MAX_MORALE = 10;

    private static final String OWN = "nerocolonies";

    private DutyRules() {
    }

    /** Why a file is dropped, or {@code null} when it is fine. */
    @Nullable
    public static String violation(DutyDefinition file) {
        String ns = file.id().getNamespace();
        if (file.buildings().isEmpty()) {
            return "names no building";
        }
        if (file.buildings().size() > MAX_BUILDINGS) {
            return "names more than " + MAX_BUILDINGS + " buildings";
        }
        Set<Identifier> seen = new HashSet<>();
        for (Identifier building : file.buildings()) {
            // NeroColonies may give another mod's building a job; another mod only its own and NeroColonies'.
            if (!OWN.equals(ns) && !building.getNamespace().equals(ns) && !building.getNamespace().equals(OWN)) {
                return "names building " + building + ", which is neither its own nor NeroColonies'";
            }
            if (!seen.add(building)) {
                return "names building " + building + " twice";
            }
        }
        if (file.moralePoints() < 0 || file.moralePoints() > MAX_MORALE) {
            return "has a morale outside 0 to " + MAX_MORALE;
        }
        if (file.deliveries().size() > MAX_LINES || file.jobs().size() > MAX_LINES) {
            return "has more than " + MAX_LINES + " lines";
        }
        if (file.kind() == Duty.DELIVERIES && file.deliveries().isEmpty()) {
            return "is a delivery job without deliveries";
        }
        if (file.kind() == Duty.NOTICES && file.jobs().isEmpty()) {
            return "is a notices job without jobs";
        }
        if (file.material().isPresent() && file.material().get().count() > MAX_REWARD) {
            return "uses more than " + MAX_REWARD + " of its material at once";
        }
        for (DutyDefinition.Delivery line : file.deliveries()) {
            if (line.goods().count() > MAX_COUNT || line.keep() < 0 || line.keep() > 1_000_000) {
                return "delivery of " + line.goods().label() + " has a count or keep that is out of range";
            }
            if (line.reputation() < 1 || line.reputation() > MAX_REPUTATION) {
                return "delivery of " + line.goods().label() + " has a reputation outside 1 to " + MAX_REPUTATION;
            }
        }
        for (DutyDefinition.Job job : file.jobs()) {
            if (job.goods().count() > MAX_COUNT || job.weight() < 1 || job.weight() > 1_000) {
                return "job for " + job.goods().label() + " has a count or weight that is out of range";
            }
            if (job.reward().isEmpty() || job.reward().size() > 4) {
                return "job for " + job.goods().label() + " needs one to four rewards";
            }
            for (ItemAmount reward : job.reward()) {
                if (reward.count() < 1 || reward.count() > MAX_REWARD) {
                    return "job for " + job.goods().label() + " gives a count outside 1 to " + MAX_REWARD;
                }
            }
        }
        return null;
    }

    /** The blueprints with the trade of every job among their unlocks. The files on disk are untouched. */
    static Map<Identifier, Blueprint> withWorkers(Map<Identifier, Blueprint> blueprints,
            Collection<DutyDefinition> files) {
        if (files.isEmpty()) {
            return blueprints;
        }
        Map<Identifier, Blueprint> out = new LinkedHashMap<>(blueprints);
        for (DutyDefinition file : files) {
            for (Identifier building : file.buildings()) {
                out.computeIfPresent(building, (id, blueprint) -> {
                    if (blueprint.unlocks().contains(file.worker())) {
                        return blueprint;
                    }
                    List<Identifier> unlocks = new ArrayList<>(blueprint.unlocks());
                    unlocks.add(file.worker());
                    return blueprint.withUnlocks(unlocks);
                });
            }
        }
        return Collections.unmodifiableMap(out);
    }
}
