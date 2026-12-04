package za.co.neroland.nerocolonies.content;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

/**
 * One <b>building morale</b> file (since 1.0.0), loaded from {@code data/<ns>/nerocolonies/morale/<path>.json}:
 * which of a mod's buildings lift a colony's spirits, and by how much. While a colony has at least one finished
 * building the file names, its morale target gains the best such building's {@code bonus}, in morale points (the
 * same 0 to 100 scale as a research {@code morale_bonus}), capped by {@code moraleBuildingBonusCap}. Bonuses never
 * add up: three parks cheer a colony no more than its best one.
 *
 * <pre>{@code
 * {
 *   "buildings": [
 *     { "building": "examplemod:park_1", "bonus": 2 },
 *     { "building": "examplemod:park_2", "bonus": 3 }
 *   ]
 * }
 * }</pre>
 *
 * <p>A building morale file is not a field on {@link Blueprint}, and it adds nothing to the colony record. The rules
 * are {@link MoraleBonusRules}; the world side is {@code colony/ColonyMoraleBonus}. A file that breaks a rule is
 * dropped by the content load with a reason.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> content, nothing player-shaped.
 *
 * @param id        the file-derived id
 * @param buildings one entry per morale building
 */
public record MoraleBonusDefinition(Identifier id, List<Entry> buildings) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_morale");

    public MoraleBonusDefinition {
        id = id == null ? UNNAMED : id;
        buildings = buildings == null ? List.of() : List.copyOf(buildings);
    }

    /**
     * One morale building.
     *
     * @param building a mod building of the file's own namespace
     * @param bonus    the morale points this building adds to its colony's morale target while it is the colony's
     *                 best morale building, 1 to {@link MoraleBonusRules#MAX_BONUS}
     */
    public record Entry(Identifier building, int bonus) {

        private static final MapCodec<Entry> MAP_CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
                Identifier.CODEC.fieldOf("building").forGetter(Entry::building),
                Codec.INT.fieldOf("bonus").forGetter(Entry::bonus)
        ).apply(inst, Entry::new));

        public static final Codec<Entry> CODEC = MAP_CODEC.codec();
    }

    public static final Codec<MoraleBonusDefinition> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Identifier.CODEC.optionalFieldOf("id", UNNAMED).forGetter(MoraleBonusDefinition::id),
            Entry.CODEC.listOf().fieldOf("buildings").forGetter(MoraleBonusDefinition::buildings)
    ).apply(inst, MoraleBonusDefinition::new));

    public MoraleBonusDefinition withId(Identifier newId) {
        return new MoraleBonusDefinition(newId, this.buildings);
    }

    /** The entry for a building, if this file names it. */
    public Optional<Entry> entry(Identifier building) {
        for (Entry entry : this.buildings) {
            if (entry.building().equals(building)) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }
}
