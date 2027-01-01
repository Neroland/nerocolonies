package za.co.neroland.nerocolonies.content;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

/**
 * What a guide says on the tour of a colony (since 2.0.0). Loaded from
 * {@code data/<namespace>/nerocolonies/tour/<path>.json}, so a mod gives its buildings a line with one file and no
 * code. Every value is a translation key; plain text works too.
 *
 * @param buildings a building's blueprint id, with or without the {@code _<level>} at its end, to its line
 * @param roles     a building role to the line for a building without one of its own
 * @param trades    a trade to the line for a building where it works and that has neither
 */
public record TourDefinition(Identifier id, Map<Identifier, String> buildings, Map<String, String> roles,
        Map<Identifier, String> trades) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_tour");

    /** The longest line a file may hold: a key, or a sentence or two of plain text. */
    public static final int MAX_LINE = 200;

    /** Decodes everything but the id, which comes from the file path. */
    public static final Codec<TourDefinition> CODEC = RecordCodecBuilder.create(in -> in.group(
            Codec.unboundedMap(Identifier.CODEC, Codec.STRING).optionalFieldOf("buildings", Map.of())
                    .forGetter(TourDefinition::buildings),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("roles", Map.of())
                    .forGetter(TourDefinition::roles),
            Codec.unboundedMap(Identifier.CODEC, Codec.STRING).optionalFieldOf("trades", Map.of())
                    .forGetter(TourDefinition::trades)
    ).apply(in, (buildings, roles, trades) -> new TourDefinition(UNNAMED, buildings, roles, trades)));

    public TourDefinition {
        buildings = Map.copyOf(buildings);
        roles = Map.copyOf(roles);
        trades = Map.copyOf(trades);
    }

    public TourDefinition withId(Identifier newId) {
        return new TourDefinition(newId, this.buildings, this.roles, this.trades);
    }

    /** What is wrong with a file, or null. */
    @Nullable
    public static String violation(TourDefinition file) {
        if (file.buildings.isEmpty() && file.roles.isEmpty() && file.trades.isEmpty()) {
            return "says nothing (needs buildings, roles or trades)";
        }
        List<String> lines = new ArrayList<>(file.buildings.values());
        lines.addAll(file.roles.values());
        lines.addAll(file.trades.values());
        for (String line : lines) {
            if (line.isBlank() || line.length() > MAX_LINE) {
                return "has a line that is empty or longer than " + MAX_LINE + " characters";
            }
        }
        return null;
    }

    /** A building's id without the level at its end: {@code mill_2} is a {@code mill}. */
    public static Identifier family(Identifier blueprint) {
        String path = blueprint.getPath();
        int cut = path.length();
        while (cut > 0 && Character.isDigit(path.charAt(cut - 1))) {
            cut--;
        }
        return cut == path.length() || cut < 2 || path.charAt(cut - 1) != '_' ? blueprint
                : Identifier.fromNamespaceAndPath(blueprint.getNamespace(), path.substring(0, cut - 1));
    }

    /** All files as one. */
    public record Lines(Map<Identifier, String> buildings, Map<String, String> roles,
            Map<Identifier, String> trades) {

        public static final Lines NONE = new Lines(Map.of(), Map.of(), Map.of());

        /**
         * Files in the order of their ids, the first line for something wins. What a mod says about its own
         * buildings and trades always wins over what somebody else says about them.
         */
        public static Lines of(Collection<TourDefinition> files) {
            List<TourDefinition> sorted = new ArrayList<>(files);
            sorted.sort(Comparator.comparing(file -> file.id().toString()));
            Map<Identifier, String> buildings = new HashMap<>();
            Map<String, String> roles = new HashMap<>();
            Map<Identifier, String> trades = new HashMap<>();
            for (boolean own : new boolean[] {true, false}) {
                for (TourDefinition file : sorted) {
                    String namespace = file.id().getNamespace();
                    file.buildings().forEach((id, line) -> {
                        if (id.getNamespace().equals(namespace) == own) {
                            buildings.putIfAbsent(id, line);
                        }
                    });
                    file.trades().forEach((id, line) -> {
                        if (id.getNamespace().equals(namespace) == own) {
                            trades.putIfAbsent(id, line);
                        }
                    });
                    if (!own) {
                        file.roles().forEach(roles::putIfAbsent);
                    }
                }
            }
            return new Lines(Map.copyOf(buildings), Map.copyOf(roles), Map.copyOf(trades));
        }

        /**
         * The line for a building: its own, its family's, that of its first trade with one, that of its first role
         * with one, else null. A building that gives work is told by its work first.
         */
        @Nullable
        public String line(Identifier blueprint, List<Identifier> unlocks, List<String> does) {
            String line = this.buildings.get(blueprint);
            if (line == null) {
                line = this.buildings.get(family(blueprint));
            }
            for (int i = 0; line == null && i < unlocks.size(); i++) {
                line = this.trades.get(unlocks.get(i));
            }
            for (int i = 0; line == null && i < does.size(); i++) {
                line = this.roles.get(does.get(i));
            }
            return line;
        }
    }
}
