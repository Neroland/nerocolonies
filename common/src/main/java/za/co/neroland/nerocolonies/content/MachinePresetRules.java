package za.co.neroland.nerocolonies.content;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/**
 * The rules of machine presets (since 1.14.0), pure and unit-tested. A preset that breaks one is left out with a
 * reason; the rest of its file still counts. A preset for a block that is not in the game says nothing, because
 * a preset for an absent mod is normal.
 */
public final class MachinePresetRules {

    /** The most items one preset machine moves in a colony cycle when its file does not say. */
    public static final int DEFAULT_BUDGET = 32;

    /** Input and fuel lines one machine can have. */
    public static final int MAX_LINES = 8;

    private static final String OWN = "nerocolonies";

    private MachinePresetRules() {
    }

    /** Why a preset cannot be used, or null. */
    @Nullable
    public static String violation(MachinePreset.Machine machine) {
        if (machine.inputs().size() + machine.fuel().size() > MAX_LINES) {
            return "machine " + machine.block() + ": more than " + MAX_LINES + " inputs and fuels";
        }
        List<TendingDefinition.Stock> lines = new ArrayList<>(machine.inputs());
        lines.addAll(machine.fuel());
        for (TendingDefinition.Stock stock : lines) {
            if (stock.keep() < 1 || stock.keep() > TendingRules.MAX_KEEP) {
                return "machine " + machine.block() + ": keep for " + stock.target().label() + " must be 1 to "
                        + TendingRules.MAX_KEEP;
            }
            if (stock.reserve() < 0 || stock.reserve() > TendingRules.MAX_RESERVE) {
                return "machine " + machine.block() + ": reserve for " + stock.target().label() + " must be 0 to "
                        + TendingRules.MAX_RESERVE;
            }
        }
        for (String face : List.of(machine.inputFace(), machine.fuelFace(), machine.outputFace())) {
            if (TendingRules.face(face) == null) {
                return "machine " + machine.block() + ": unknown side '" + face + "'";
            }
        }
        return null;
    }

    /**
     * One preset per block. A file in the block's own namespace wins, then any other mod's, then NeroColonies'
     * own; within one rank the first file in id order.
     *
     * @param known   whether the game has a block
     * @param problem told a file's id and the reason one of its presets was left out
     */
    public static Map<Identifier, MachinePreset.Machine> index(Collection<MachinePreset> files,
            Predicate<Identifier> known, BiConsumer<Identifier, String> problem) {
        List<MachinePreset> sorted = new ArrayList<>(files);
        sorted.sort(Comparator.comparing(file -> file.id().toString()));
        Map<Identifier, MachinePreset.Machine> out = new LinkedHashMap<>();
        Map<Identifier, Integer> ranks = new LinkedHashMap<>();
        for (MachinePreset file : sorted) {
            for (MachinePreset.Machine machine : file.machines()) {
                if (!known.test(machine.block())) {
                    continue;
                }
                String reason = violation(machine);
                if (reason != null) {
                    problem.accept(file.id(), reason);
                    continue;
                }
                int rank = rank(file.id().getNamespace(), machine.block().getNamespace());
                Integer held = ranks.get(machine.block());
                if (held == null || rank < held) {
                    ranks.put(machine.block(), rank);
                    out.put(machine.block(), machine);
                }
            }
        }
        return Collections.unmodifiableMap(out);
    }

    private static int rank(String file, String block) {
        if (file.equals(block)) {
            return 0;
        }
        return OWN.equals(file) ? 2 : 1;
    }
}
