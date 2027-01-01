package za.co.neroland.nerocolonies.content;

import java.util.List;
import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.visitors.VisitorKind;

/**
 * Something for visitors to do (since 2.0.0): which buildings offer it, what it is, how much visitors like it and
 * what they leave for it. Loaded from {@code data/<namespace>/nerocolonies/attractions/<path>.json}, so a mod makes
 * its building worth a visit with one file and no code.
 *
 * @param joy   how much joy one visit gives at the building's first level
 * @param coins what one visit leaves at the building's first level
 * @param likes the kinds of visitor that like it best; they come more often and enjoy it more
 */
public record AttractionDefinition(Identifier id, List<Identifier> buildings, Does does, int joy, int coins,
        List<VisitorKind> likes) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_attraction");
    public static final int MAX_BUILDINGS = 64;
    public static final int MAX_JOY = 20;
    public static final int MAX_COINS = 32;

    /** What a visitor does there. */
    public enum Does {
        EAT, PLAY, RIDE, SEE, LISTEN, SHOP, REST;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The text of what a visitor is doing. */
        public String key() {
            return "visitor.nerocolonies.does." + id();
        }

        @Nullable
        public static Does byId(String id) {
            for (Does does : values()) {
                if (does.id().equals(id)) {
                    return does;
                }
            }
            return null;
        }
    }

    private static final Codec<Does> DOES = Codec.STRING.comapFlatMap(text -> {
        Does does = Does.byId(text);
        return does == null ? DataResult.error(() -> "'" + text + "' is not something a visitor does")
                : DataResult.success(does);
    }, Does::id);

    private static final Codec<VisitorKind> KIND = Codec.STRING.comapFlatMap(text -> {
        VisitorKind kind = VisitorKind.byId(text);
        return kind == null ? DataResult.error(() -> "'" + text + "' is not a kind of visitor")
                : DataResult.success(kind);
    }, VisitorKind::id);

    /** Decodes everything but the id, which comes from the file path. */
    public static final Codec<AttractionDefinition> CODEC = RecordCodecBuilder.create(in -> in.group(
            Identifier.CODEC.listOf().fieldOf("buildings").forGetter(AttractionDefinition::buildings),
            DOES.fieldOf("does").forGetter(AttractionDefinition::does),
            Codec.INT.optionalFieldOf("joy", 5).forGetter(AttractionDefinition::joy),
            Codec.INT.optionalFieldOf("coins", 0).forGetter(AttractionDefinition::coins),
            KIND.listOf().optionalFieldOf("likes", List.of()).forGetter(AttractionDefinition::likes)
    ).apply(in, (buildings, does, joy, coins, likes) ->
            new AttractionDefinition(UNNAMED, buildings, does, joy, coins, likes)));

    public AttractionDefinition {
        buildings = List.copyOf(buildings);
        likes = List.copyOf(likes);
    }

    public AttractionDefinition withId(Identifier newId) {
        return new AttractionDefinition(newId, this.buildings, this.does, this.joy, this.coins, this.likes);
    }

    public AttractionDefinition withBuildings(List<Identifier> left) {
        return new AttractionDefinition(this.id, left, this.does, this.joy, this.coins, this.likes);
    }

    /** What is wrong with a file, or null when it is fine. */
    @Nullable
    public static String violation(AttractionDefinition file) {
        if (file.buildings.isEmpty() || file.buildings.size() > MAX_BUILDINGS) {
            return "names " + file.buildings.size() + " buildings (1 to " + MAX_BUILDINGS + ")";
        }
        if (file.joy < 1 || file.joy > MAX_JOY) {
            return "joy is " + file.joy + " (1 to " + MAX_JOY + ")";
        }
        if (file.coins < 0 || file.coins > MAX_COINS) {
            return "coins is " + file.coins + " (0 to " + MAX_COINS + ")";
        }
        // A mod speaks for its own buildings and ours; only our own files name other mods' buildings.
        String from = file.id.getNamespace();
        if (!"nerocolonies".equals(from)) {
            for (Identifier building : file.buildings) {
                if (!from.equals(building.getNamespace()) && !"nerocolonies".equals(building.getNamespace())) {
                    return "names building " + building + " of another mod";
                }
            }
        }
        return null;
    }
}
