package za.co.neroland.nerocolonies.content;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/** The rules a {@link MakingDefinition} must keep (since 1.13.0). Pure: no world, no registry. */
public final class MakingRules {

    public static final int MAX_BUILDINGS = 32;
    /** Most names in one of the two lists of a file. */
    public static final int MAX_NAMES = 512;
    public static final int MAX_MAKES = 256;
    public static final int MAX_INPUTS = 8;
    public static final int MAX_COUNT = 64;
    public static final long MAX_ENERGY = 10_000_000L;

    private static final String OWN = "nerocolonies";

    private MakingRules() {
    }

    /** Why a file is dropped, or {@code null} when it is fine. */
    @Nullable
    public static String violation(MakingDefinition file) {
        String ns = file.id().getNamespace();
        if (file.buildings().isEmpty()) {
            return "names no building";
        }
        if (file.buildings().size() > MAX_BUILDINGS) {
            return "names more than " + MAX_BUILDINGS + " buildings";
        }
        Set<Identifier> seen = new HashSet<>();
        for (Identifier building : file.buildings()) {
            if (!building.getNamespace().equals(ns) && !building.getNamespace().equals(OWN)) {
                return "names building " + building + ", which is neither its own nor NeroColonies'";
            }
            if (!seen.add(building)) {
                return "names building " + building + " twice";
            }
        }
        if (file.crafts().isEmpty() && file.smelts().isEmpty() && file.makes().isEmpty()) {
            return "lists nothing to make";
        }
        if (file.crafts().size() > MAX_NAMES || file.smelts().size() > MAX_NAMES) {
            return "names more than " + MAX_NAMES + " items in one list";
        }
        if (file.makes().size() > MAX_MAKES) {
            return "lists more than " + MAX_MAKES + " recipes";
        }
        for (MakingDefinition.Make make : file.makes()) {
            String reason = makeViolation(make);
            if (reason != null) {
                return "recipe for " + make.output().item() + ": " + reason;
            }
        }
        return null;
    }

    @Nullable
    private static String makeViolation(MakingDefinition.Make make) {
        if (make.inputs().isEmpty()) {
            return "needs at least one input";
        }
        if (make.inputs().size() > MAX_INPUTS) {
            return "has more than " + MAX_INPUTS + " inputs";
        }
        for (ItemTarget input : make.inputs()) {
            if (input.count() > MAX_COUNT) {
                return "input " + input.label() + " asks for more than " + MAX_COUNT;
            }
            if (input.item().isPresent() && input.item().get().equals(make.output().item())) {
                return "uses what it makes";
            }
        }
        if (make.output().count() < 1 || make.output().count() > MAX_COUNT) {
            return "makes a count outside 1 to " + MAX_COUNT;
        }
        return make.energy() < 0 || make.energy() > MAX_ENERGY ? "has an energy outside 0 to " + MAX_ENERGY : null;
    }

    /** Which trades the accepted files bring to each building. */
    public static Map<Identifier, Set<Identifier>> trades(Iterable<MakingDefinition> files) {
        Map<Identifier, Set<Identifier>> out = new LinkedHashMap<>();
        for (MakingDefinition file : files) {
            for (Identifier building : file.buildings()) {
                out.computeIfAbsent(building, key -> new LinkedHashSet<>()).add(file.trade());
            }
        }
        return out;
    }

    /** The blueprints with every maker's trade among their unlocks. The files on disk are untouched. */
    static Map<Identifier, Blueprint> withMakers(Map<Identifier, Blueprint> blueprints,
            Iterable<MakingDefinition> files) {
        Map<Identifier, Set<Identifier>> trades = trades(files);
        if (trades.isEmpty()) {
            return blueprints;
        }
        Map<Identifier, Blueprint> out = new LinkedHashMap<>();
        for (Map.Entry<Identifier, Blueprint> entry : blueprints.entrySet()) {
            Blueprint blueprint = entry.getValue();
            List<Identifier> unlocks = new ArrayList<>(blueprint.unlocks());
            for (Identifier trade : trades.getOrDefault(entry.getKey(), Set.of())) {
                if (!unlocks.contains(trade)) {
                    unlocks.add(trade);
                }
            }
            out.put(entry.getKey(), unlocks.size() == blueprint.unlocks().size() ? blueprint
                    : blueprint.withUnlocks(unlocks));
        }
        return java.util.Collections.unmodifiableMap(out);
    }
}
