package za.co.neroland.nerocolonies.content;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.resources.Identifier;

import za.co.neroland.nerolandcore.energy.NeroEnergyStorage;

/**
 * The rules and arithmetic of <b>colony power sharing</b> (since 0.22.0). Pure: no registry, no server, no loader;
 * the endpoints are Neroland Core's plain {@link NeroEnergyStorage} interface, so every rule is unit-tested with
 * fake buffers. {@code colony/ColonyPower} is the world side.
 *
 * <h2>What is shared</h2>
 *
 * <p>A tending file may mark a machine rule as a power source ({@link TendingDefinition.Power}). Once a colony
 * cycle, the colony draws from each power source of its own finished buildings, up to the rule's {@code share},
 * and gives the energy to its consumers: the energy-taking blocks its other finished buildings' blueprints placed,
 * and its oxygen generators. The colony's total per cycle is capped by the server ({@code colonyPowerPerCycle}).
 *
 * <h2>Simulate, then commit</h2>
 *
 * <p>A cycle runs in up to {@link #MAX_ROUNDS} rounds, because a block hands over at most its own per-call rate.
 * Each round first asks every source what it could give and every consumer what it could take, without moving
 * anything ({@code simulate = true}); plans the smaller of the two (and the cap) as draws in source order and a
 * fair split over the consumers ({@link #split}); then extracts the draws for real, inserts the split for real,
 * and puts anything a consumer did not take back into the sources it came from, last source first. Energy is
 * never created: nothing is inserted that was not extracted. It is lost only if a source refuses to take back what
 * it just gave, which a storage block never does; any such remainder is counted as {@code stranded} so it shows.
 *
 * <h2>Fair and deterministic</h2>
 *
 * <p>Sources are drawn from in order (the colony's buildings in build order, then blueprint cell order) and
 * consumers are served by an even split (water-filling: a consumer that takes less than its even share leaves the
 * rest to the others), with the indivisible remainder going one unit at a time to the first consumers in order.
 * The same colony gives the same split on every server.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> energy amounts and block positions of the colony's own buildings; nothing
 * player-shaped.
 */
public final class PowerRules {

    /** The most rounds one colony cycle moves energy in. */
    public static final int MAX_ROUNDS = 20;

    /** The most energy-taking blocks of the colony's buildings one cycle considers. */
    public static final int MAX_CONSUMERS = 256;

    private PowerRules() {
    }

    // --- the guard ---------------------------------------------------------------------

    /** What a power access found at a position. */
    public enum Access {
        /** A block this colony placed (or a generator in its claim), loaded, the expected block, with energy. */
        OK,
        /** Not a block of a finished building this colony owns (nor a generator it tracks). */
        NOT_OWNED,
        /** Another dimension than the colony's. */
        OTHER_DIMENSION,
        /** The chunk is not loaded (sharing never loads one). */
        UNLOADED,
        /** Outside the colony's claim. */
        OUTSIDE_CLAIM,
        /** Something else stands there now. */
        WRONG_BLOCK,
        /** The block exposes no Neroland Core energy. */
        NO_ENERGY
    }

    /** The guard, in the order its checks run. Every check must pass for {@link Access#OK}. */
    public static Access access(boolean owned, boolean sameDimension, boolean loaded, boolean inClaim,
            boolean expectedBlock, boolean energy) {
        if (!owned) {
            return Access.NOT_OWNED;
        }
        if (!sameDimension) {
            return Access.OTHER_DIMENSION;
        }
        if (!loaded) {
            return Access.UNLOADED;
        }
        if (!inClaim) {
            return Access.OUTSIDE_CLAIM;
        }
        if (!expectedBlock) {
            return Access.WRONG_BLOCK;
        }
        return energy ? Access.OK : Access.NO_ENERGY;
    }

    // --- arithmetic --------------------------------------------------------------------

    /** The sum of the values, never negative entries counted. */
    public static long sum(long[] values) {
        long total = 0L;
        for (long value : values) {
            total += Math.max(0L, value);
        }
        return total;
    }

    /** Draws {@code want} from sources in order, each up to what it has available. */
    public static long[] draw(long want, long[] available) {
        long[] out = new long[available.length];
        long left = Math.max(0L, want);
        for (int i = 0; i < available.length && left > 0; i++) {
            long take = Math.min(left, Math.max(0L, available[i]));
            out[i] = take;
            left -= take;
        }
        return out;
    }

    /**
     * Splits {@code total} fairly over consumers that can take at most {@code rooms[j]} each: an even share to
     * every consumer that still has room, again and again until the total is placed or no one has room; an
     * indivisible remainder goes one unit at a time to the first consumers in order. Never more than a room, never
     * more than the total.
     */
    public static long[] split(long total, long[] rooms) {
        int n = rooms.length;
        long[] grants = new long[n];
        long left = Math.max(0L, total);
        while (left > 0) {
            int open = 0;
            for (int j = 0; j < n; j++) {
                if (Math.max(0L, rooms[j]) - grants[j] > 0) {
                    open++;
                }
            }
            if (open == 0) {
                break;
            }
            long even = left / open;
            if (even == 0) {
                for (int j = 0; j < n && left > 0; j++) {
                    if (Math.max(0L, rooms[j]) - grants[j] > 0) {
                        grants[j]++;
                        left--;
                    }
                }
                break;
            }
            for (int j = 0; j < n; j++) {
                long room = Math.max(0L, rooms[j]) - grants[j];
                if (room > 0) {
                    long give = Math.min(even, room);
                    grants[j] += give;
                    left -= give;
                }
            }
        }
        return grants;
    }

    /** What is left of a per-cycle allowance after {@code used}. */
    public static long left(long allowance, long used) {
        return Math.max(0L, allowance - Math.max(0L, used));
    }

    // --- the gallery label -------------------------------------------------------------------

    /** One power source on a gallery label: the block and its share per colony cycle. */
    public record Share(Identifier block, long share) {
    }

    /**
     * What a gallery label says about a building's tending file: the blocks tended for items, and the power
     * sources with their shares, each in the file's rule order.
     */
    public record Label(List<Identifier> tended, List<Share> power) {

        public static final Label NONE = new Label(List.of(), List.of());

        /** Label lines this adds (one for tended machines, one for power), at most two. */
        public int lines() {
            return (this.tended.isEmpty() ? 0 : 1) + (this.power.isEmpty() ? 0 : 1);
        }
    }

    /** The gallery label parts of a tending file. Pure. */
    public static Label label(TendingDefinition file) {
        List<Identifier> tended = new ArrayList<>();
        List<Share> power = new ArrayList<>();
        for (TendingDefinition.Machine machine : file.machines()) {
            if (machine.tended()) {
                tended.add(machine.block());
            }
            if (machine.powerSource()) {
                power.add(new Share(machine.block(), machine.share()));
            }
        }
        return new Label(List.copyOf(tended), List.copyOf(power));
    }

    // --- one cycle -----------------------------------------------------------------------

    /**
     * What one cycle moved.
     *
     * @param delivered   energy the consumers took
     * @param stranded    energy extracted that neither a consumer nor its source took back (normally 0)
     * @param perSource   net energy each source gave, in source order
     * @param perConsumer energy each consumer took, in consumer order
     * @param rounds      rounds that moved anything
     */
    public record Outcome(long delivered, long stranded, long[] perSource, long[] perConsumer, int rounds) {

        /** How many consumers took any energy. */
        public int consumersReached() {
            int count = 0;
            for (long taken : this.perConsumer) {
                if (taken > 0) {
                    count++;
                }
            }
            return count;
        }
    }

    /**
     * Runs one colony cycle of sharing: up to {@link #MAX_ROUNDS} rounds of simulate, plan, commit and give back.
     *
     * @param sources   the colony's power sources, in order
     * @param shares    each source's allowance this cycle (its rule's share), same order
     * @param consumers the consumers, in order (none of them a source)
     * @param cap       the colony's allowance this cycle, over all sources
     */
    public static Outcome share(List<NeroEnergyStorage> sources, long[] shares, List<NeroEnergyStorage> consumers,
            long cap) {
        int ns = sources.size();
        int nc = consumers.size();
        long[] perSource = new long[ns];
        long[] perConsumer = new long[nc];
        long delivered = 0L;
        long stranded = 0L;
        int rounds = 0;
        if (ns == 0 || nc == 0 || cap <= 0) {
            return new Outcome(0L, 0L, perSource, perConsumer, 0);
        }
        for (int round = 0; round < MAX_ROUNDS; round++) {
            long capLeft = left(cap, delivered);
            if (capLeft <= 0) {
                break;
            }
            // 1. Simulate: what could each source give, what could each consumer take.
            long[] available = new long[ns];
            for (int i = 0; i < ns; i++) {
                long allowance = Math.min(left(i < shares.length ? shares[i] : 0L, perSource[i]), capLeft);
                available[i] = allowance <= 0 ? 0L
                        : Math.min(allowance, Math.max(0L, sources.get(i).extract(allowance, true)));
            }
            long[] rooms = new long[nc];
            for (int j = 0; j < nc; j++) {
                rooms[j] = Math.min(capLeft, Math.max(0L, consumers.get(j).insert(capLeft, true)));
            }
            long planned = Math.min(Math.min(sum(available), sum(rooms)), capLeft);
            if (planned <= 0) {
                break;
            }
            // 2. Commit the draws.
            long[] draws = draw(planned, available);
            long[] taken = new long[ns];
            long pool = 0L;
            for (int i = 0; i < ns; i++) {
                if (draws[i] > 0) {
                    taken[i] = Math.min(draws[i], Math.max(0L, sources.get(i).extract(draws[i], false)));
                    pool += taken[i];
                }
            }
            // 3. Commit the split of what was actually drawn.
            long[] grants = split(pool, rooms);
            long put = 0L;
            for (int j = 0; j < nc; j++) {
                if (grants[j] > 0) {
                    long accepted = Math.min(grants[j], Math.max(0L, consumers.get(j).insert(grants[j], false)));
                    perConsumer[j] += accepted;
                    put += accepted;
                }
            }
            // 4. Give back what no consumer took, last source first, never more than a source gave.
            long back = pool - put;
            for (int i = ns - 1; i >= 0 && back > 0; i--) {
                if (taken[i] > 0) {
                    long returned = Math.min(Math.min(back, taken[i]),
                            Math.max(0L, sources.get(i).insert(Math.min(back, taken[i]), false)));
                    taken[i] -= returned;
                    back -= returned;
                }
            }
            stranded += back;
            for (int i = 0; i < ns; i++) {
                perSource[i] += taken[i];
            }
            delivered += put;
            if (put <= 0) {
                break;
            }
            rounds++;
        }
        return new Outcome(delivered, stranded, perSource, perConsumer, rounds);
    }
}
