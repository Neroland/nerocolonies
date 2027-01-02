package za.co.neroland.nerocolonies.colony.school;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;

/**
 * What the School knows of one Neran (since 2.0.0): its leanings as a child, its talent, the trade it is to
 * learn, what it knows of trades it does not work in now, and what it is a master of.
 *
 * <p>Nothing here is about a player. The name is the key of a generated name from the language file, and empty for
 * a Neran a player has named: that name stays on the Neran.
 */
public final class Pupil {

    /** More trades than there are is a broken file. */
    private static final int MOST_TRADES = 64;
    private static final String NAME_KEYS = "neran.nerocolonies.name.";

    static final Codec<Pupil> CODEC = RecordCodecBuilder.create(in -> in.group(
            UUIDUtil.CODEC.fieldOf("neran").forGetter(p -> p.neran),
            Codec.STRING.optionalFieldOf("name", "").forGetter(p -> p.name),
            Codec.BOOL.optionalFieldOf("child", false).forGetter(p -> p.child),
            Identifier.CODEC.optionalFieldOf("talent").forGetter(p -> Optional.ofNullable(p.talent)),
            Identifier.CODEC.optionalFieldOf("wish").forGetter(p -> Optional.ofNullable(p.wish)),
            Identifier.CODEC.optionalFieldOf("trade").forGetter(p -> Optional.ofNullable(p.trade)),
            Codec.INT.optionalFieldOf("level", 1).forGetter(p -> p.level),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).optionalFieldOf("lean", Map.of())
                    .forGetter(p -> Map.copyOf(p.lean)),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).optionalFieldOf("known", Map.of())
                    .forGetter(p -> Map.copyOf(p.known)),
            Identifier.CODEC.listOf().optionalFieldOf("masteries", List.of())
                    .forGetter(p -> p.masteries.stream().sorted(Comparator.comparing(Identifier::toString)).toList()),
            Codec.INT.optionalFieldOf("lessons", 0).forGetter(p -> p.lessons),
            Codec.LONG.optionalFieldOf("lesson_at", 0L).forGetter(p -> p.lessonAt),
            Codec.LONG.optionalFieldOf("visit_at", 0L).forGetter(p -> p.visitAt),
            Codec.LONG.optionalFieldOf("seen", 0L).forGetter(p -> p.seen)
    ).apply(in, Pupil::new));

    UUID neran;
    String name;
    boolean child;
    @Nullable
    Identifier talent;
    @Nullable
    Identifier wish;
    /** The trade and level it had when last seen, for the page while it is away. */
    @Nullable
    Identifier trade;
    int level;
    final Map<Identifier, Integer> lean = new HashMap<>();
    final Map<Identifier, Integer> known = new HashMap<>();
    final Set<Identifier> masteries = new LinkedHashSet<>();
    int lessons;
    long lessonAt;
    long visitAt;
    long seen;

    Pupil(UUID neran, long now) {
        this.neran = neran;
        this.name = "";
        this.level = 1;
        // The first day's lesson and visit are still to come.
        this.lessonAt = now - 24_000L;
        this.visitAt = now - 24_000L;
        this.seen = now;
    }

    private Pupil(UUID neran, String name, boolean child, Optional<Identifier> talent, Optional<Identifier> wish,
            Optional<Identifier> trade, int level, Map<Identifier, Integer> lean, Map<Identifier, Integer> known,
            List<Identifier> masteries, int lessons, long lessonAt, long visitAt, long seen) {
        this.neran = neran;
        this.name = generated(name);
        this.child = child;
        this.talent = talent.orElse(null);
        this.wish = wish.orElse(null);
        this.trade = trade.orElse(null);
        this.level = Math.max(1, level);
        fill(this.lean, lean);
        fill(this.known, known);
        masteries.stream().limit(MOST_TRADES).forEach(this.masteries::add);
        this.lessons = Math.max(0, lessons);
        this.lessonAt = lessonAt;
        this.visitAt = visitAt;
        this.seen = seen;
    }

    private static void fill(Map<Identifier, Integer> to, Map<Identifier, Integer> from) {
        from.entrySet().stream().filter(e -> e.getValue() > 0).limit(MOST_TRADES)
                .forEach(e -> to.put(e.getKey(), e.getValue()));
    }

    /** A name as it may be kept: the key of a generated one, or nothing. */
    static String generated(String name) {
        return name.startsWith(NAME_KEYS) && name.length() <= 64 ? name : "";
    }

    public UUID neran() {
        return this.neran;
    }

    @Nullable
    public Identifier talent() {
        return this.talent;
    }

    @Nullable
    public Identifier wish() {
        return this.wish;
    }

    /** How many lessons it has had. */
    public int lessons() {
        return this.lessons;
    }

    public boolean master(@Nullable Identifier trade) {
        return trade != null && this.masteries.contains(trade);
    }

    /** Whether anything is written here that would be missed. */
    boolean worthKeeping() {
        return this.talent != null || this.wish != null || !this.lean.isEmpty() || !this.known.isEmpty()
                || !this.masteries.isEmpty() || this.lessons > 0;
    }

    void leanTowards(Identifier trade, int points) {
        if (this.lean.size() < MOST_TRADES || this.lean.containsKey(trade)) {
            this.lean.merge(trade, points, Integer::sum);
        }
    }
}
