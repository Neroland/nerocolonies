package za.co.neroland.nerocolonies.colony.visitors;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerocolonies.colony.Colony;

/**
 * One visitor as the colony knows it (since 2.0.0). Everything about a visitor is here; the one who walks about is
 * only its body and is made again when needed. The id is the body's own entity id, never a player's.
 */
public final class Guest {

    public static final String NAME_KEYS = "neran.nerocolonies.name.";
    private static final int MOST_SEEN = 16;

    static final Codec<Guest> CODEC = RecordCodecBuilder.create(in -> in.group(
            Colony.UUID_CODEC.fieldOf("id").forGetter(g -> g.id),
            Codec.STRING.optionalFieldOf("name", "").forGetter(g -> g.name),
            Codec.STRING.optionalFieldOf("kind", "").forGetter(g -> g.kind.id()),
            Codec.STRING.optionalFieldOf("way", "").forGetter(g -> g.way.id()),
            Codec.LONG.fieldOf("came").forGetter(g -> g.came),
            Codec.LONG.fieldOf("leaves").forGetter(g -> g.leaves),
            Codec.LONG.fieldOf("next").forGetter(g -> g.next),
            Codec.INT.optionalFieldOf("joy", 30).forGetter(g -> g.joy),
            Codec.LONG.optionalFieldOf("day", -1L).forGetter(g -> g.day),
            Codec.INT.optionalFieldOf("visits", 0).forGetter(g -> g.visits),
            Codec.INT.optionalFieldOf("total", 0).forGetter(g -> g.total),
            Identifier.CODEC.listOf().optionalFieldOf("seen", List.of()).forGetter(g -> List.copyOf(g.seen)),
            Identifier.CODEC.optionalFieldOf("asks").forGetter(g -> Optional.ofNullable(g.asks)),
            Codec.BOOL.optionalFieldOf("asked", false).forGetter(g -> g.asked)
    ).apply(in, Guest::new));

    final UUID id;
    final String name;
    final VisitorKind kind;
    final VisitorWay way;
    final long came;
    long leaves;
    /** When the next visit is due. */
    long next;
    int joy;
    /** The day the last visit was on, and how many that day has had. */
    long day;
    int visits;
    int total;
    final List<Identifier> seen;
    /** The trade it offers while it waits for an answer, or null. */
    @Nullable
    Identifier asks;
    boolean asked;

    Guest(UUID id, int name, VisitorKind kind, VisitorWay way, long now, long stay, int joy) {
        this(id, NAME_KEYS + name, kind.id(), way.id(), now, now + stay, now + VisitorRules.VISIT_EVERY / 2, joy, -1L, 0,
                0, List.of(), Optional.empty(), false);
    }

    private Guest(UUID id, String name, String kind, String way, long came, long leaves, long next, int joy,
            long day, int visits, int total, List<Identifier> seen, Optional<Identifier> asks, boolean asked) {
        this.id = id;
        this.name = name.startsWith(NAME_KEYS) && name.length() < 40 ? name : NAME_KEYS + "0";
        VisitorKind known = VisitorKind.byId(kind);
        this.kind = known == null ? VisitorKind.TRAVELLER : known;
        this.way = VisitorWay.byId(way);
        this.came = came;
        this.leaves = Math.min(leaves, came + 8L * VisitorRules.DAY);
        this.next = next;
        this.joy = Math.clamp(joy, 0, VisitorRules.MAX_JOY);
        this.day = day;
        this.visits = visits;
        this.total = total;
        this.seen = new ArrayList<>(seen.size() > MOST_SEEN ? seen.subList(0, MOST_SEEN) : seen);
        this.asks = asks.orElse(null);
        this.asked = asked;
    }

    /** A number to answer with. */
    public int number() {
        return this.id.hashCode();
    }

    public UUID id() {
        return this.id;
    }

    /** The key of its name, out of the same pool the Nerans' names come from. */
    public String nameKey() {
        return this.name;
    }

    public VisitorKind kind() {
        return this.kind;
    }

    public VisitorWay way() {
        return this.way;
    }

    public int joy() {
        return this.joy;
    }

    public long leaves() {
        return this.leaves;
    }

    public int total() {
        return this.total;
    }

    @Nullable
    public Identifier asks() {
        return this.asks;
    }

    boolean saw(Identifier building) {
        return this.seen.contains(building);
    }

    /** Counts one visit. The only place that moves {@link #next} on, so that no visit counts twice. */
    void visited(@Nullable Identifier building, int joy, long when) {
        long today = when / VisitorRules.DAY;
        if (today != this.day) {
            this.day = today;
            this.visits = 0;
        }
        this.visits++;
        this.total++;
        this.next = when + VisitorRules.VISIT_EVERY;
        this.joy = Math.clamp(this.joy + joy, 0, VisitorRules.MAX_JOY);
        if (building != null && !this.seen.contains(building)) {
            if (this.seen.size() >= MOST_SEEN) {
                this.seen.remove(0);
            }
            this.seen.add(building);
        }
    }
}
