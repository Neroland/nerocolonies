package za.co.neroland.nerocolonies.content;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import za.co.neroland.nerocolonies.colony.duty.Duty;

/**
 * A job that a building gives the colony (since 1.15.0): which buildings, which {@link Duty kind} of job, and what
 * that job works with. Loaded from {@code data/<namespace>/nerocolonies/duties/<path>.json}, so a mod gives its
 * building a job with one file and no code. The trade that does the job opens places in the building by itself.
 *
 * @param trade      the trade that does it; the kind's own trade when left out
 * @param lootTable  {@code relics}: rolled once for each Neran that comes home
 * @param material   {@code robots}: what one repair uses up
 * @param deliveries {@code deliveries}: what each faction takes
 * @param jobs       {@code notices}: the pool the day's notices are drawn from
 * @param morale     morale points this job gives while it goes well, or empty for the kind's own number
 */
public record DutyDefinition(Identifier id, List<Identifier> buildings, Duty kind, Optional<Identifier> trade,
        Optional<Identifier> lootTable, Optional<ItemTarget> material, List<Delivery> deliveries, List<Job> jobs,
        Optional<Integer> morale) {

    public static final Identifier UNNAMED = Identifier.fromNamespaceAndPath("nerocolonies", "unnamed_duty");

    /**
     * One thing a faction takes.
     *
     * @param keep       how many of it always stay in colony storage
     * @param reputation what the colony's owner gains with the faction for one delivery
     */
    public record Delivery(Identifier faction, ItemTarget goods, int keep, int reputation) {

        static final Codec<Delivery> CODEC = RecordCodecBuilder.create(in -> in.group(
                Identifier.CODEC.fieldOf("faction").forGetter(Delivery::faction),
                ItemTarget.MAP_CODEC.forGetter(Delivery::goods),
                Codec.INT.optionalFieldOf("keep", 0).forGetter(Delivery::keep),
                Codec.INT.optionalFieldOf("reputation", 5).forGetter(Delivery::reputation)
        ).apply(in, Delivery::new));
    }

    /** One job the Nerans may ask for: bring this, get that. */
    public record Job(ItemTarget goods, List<ItemAmount> reward, int weight) {

        static final Codec<Job> CODEC = RecordCodecBuilder.create(in -> in.group(
                ItemTarget.MAP_CODEC.forGetter(Job::goods),
                ItemAmount.CODEC.listOf().fieldOf("reward").forGetter(Job::reward),
                Codec.INT.optionalFieldOf("weight", 1).forGetter(Job::weight)
        ).apply(in, Job::new));

        public Job {
            reward = List.copyOf(reward);
        }
    }

    private static final Codec<Duty> KIND = Codec.STRING.comapFlatMap(text -> {
        Duty duty = Duty.byId(text);
        return duty == null ? DataResult.error(() -> "'" + text + "' is not a kind of job")
                : DataResult.success(duty);
    }, Duty::id);

    /** Decodes everything but the id, which comes from the file path. */
    public static final Codec<DutyDefinition> CODEC = RecordCodecBuilder.create(in -> in.group(
            Identifier.CODEC.listOf().fieldOf("buildings").forGetter(DutyDefinition::buildings),
            KIND.fieldOf("kind").forGetter(DutyDefinition::kind),
            Identifier.CODEC.optionalFieldOf("trade").forGetter(DutyDefinition::trade),
            Identifier.CODEC.optionalFieldOf("loot_table").forGetter(DutyDefinition::lootTable),
            ItemTarget.CODEC.optionalFieldOf("material").forGetter(DutyDefinition::material),
            Delivery.CODEC.listOf().optionalFieldOf("deliveries", List.of()).forGetter(DutyDefinition::deliveries),
            Job.CODEC.listOf().optionalFieldOf("jobs", List.of()).forGetter(DutyDefinition::jobs),
            Codec.INT.optionalFieldOf("morale").forGetter(DutyDefinition::morale)
    ).apply(in, (buildings, kind, trade, loot, material, deliveries, jobs, morale) ->
            new DutyDefinition(UNNAMED, buildings, kind, trade, loot, material, deliveries, jobs, morale)));

    public DutyDefinition {
        buildings = List.copyOf(buildings);
        deliveries = List.copyOf(deliveries);
        jobs = List.copyOf(jobs);
    }

    public DutyDefinition withId(Identifier newId) {
        return new DutyDefinition(newId, this.buildings, this.kind, this.trade, this.lootTable, this.material,
                this.deliveries, this.jobs, this.morale);
    }

    public DutyDefinition withBuildings(List<Identifier> left) {
        return new DutyDefinition(this.id, left, this.kind, this.trade, this.lootTable, this.material,
                this.deliveries, this.jobs, this.morale);
    }

    /** The trade that does this job. */
    public Identifier worker() {
        return this.trade.orElseGet(this.kind::trade);
    }

    public int moralePoints() {
        return this.morale.orElseGet(this.kind::morale);
    }
}
