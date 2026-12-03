package za.co.neroland.nerocolonies.colony;

/**
 * The pure rules of an animal pen: which animals a Beastkeeper may herd, breed and cull, and when.
 * The behaviour ({@code entity/ai/profession/PenWork}) reads the facts off the world and asks here, so
 * every decision is unit-tested without a level.
 *
 * <p>An animal is only ever herded, bred or culled if it is a kind in {@code nerocolonies:penned}, not
 * tamed, not one of the colony's guardians, not on a lead, not named and not being ridden. A pen holds
 * at most {@link WorkSites#penCap(int)} head of a kind (young included). Culling takes one grown
 * animal of a kind that is <b>over</b> that cap, and never leaves fewer than {@value #MIN_ADULTS}
 * grown animals of the kind. A Rancher at the same building shears and milks the grown animals the
 * colony may handle ({@link #mayTend}), at most one milking per {@value #MILK_COOLDOWN} ticks.
 *
 * <p><b>Privacy (POPIA/GDPR):</b> nothing player-shaped. Counts and flags only.
 */
public final class PenRules {

    /** A kind is never culled below this many grown animals. */
    public static final int MIN_ADULTS = 2;

    private PenRules() {
    }

    /** The facts about one animal that decide whether the colony may handle it at all. */
    public record Animal(boolean penned, boolean tamable, boolean guardian, boolean leashed, boolean named,
            boolean ridden) {

        /** Whether the colony may handle this animal: a penned kind, nobody's pet, guardian or mount. */
        public boolean handled() {
            return this.penned && !this.tamable && !this.guardian && !this.leashed && !this.named && !this.ridden;
        }
    }

    /**
     * Whether an animal may be herded into the pen: handled, inside the claim, outside the pen, within
     * the herding range, and its kind under the pen's cap.
     *
     * @param inPen how many of its kind are already inside the pen (young included)
     */
    public static boolean mayHerd(Animal animal, boolean inClaim, boolean insidePen, boolean inRange, int inPen,
            int cap) {
        return animal.handled() && inClaim && !insidePen && inRange && inPen < cap;
    }

    /** Whether a kind may be bred in the pen: under the cap (young included). */
    public static boolean mayBreed(int inPen, int cap) {
        return inPen < cap;
    }

    /** Whether a kind is over the cap, and has enough grown animals, for one to be culled. */
    public static boolean cullDue(int adults, int young, int cap) {
        return adults + young > cap && adults - 1 >= MIN_ADULTS;
    }

    /** Whether one animal of a kind that is due a cull may be the one: handled, grown. */
    public static boolean mayCull(Animal animal, boolean baby) {
        return animal.handled() && !baby;
    }

    // --- the Rancher ---------------------------------------------------------------

    /** Ticks between two milkings by one Rancher (a work round). */
    public static final long MILK_COOLDOWN = 600L;

    /**
     * Whether a Rancher may tend (shear or milk) an animal in the pen: one the colony may handle at all
     * ({@link Animal#handled()}: a penned kind, not tamed, not a guardian, not on a lead, not named, not
     * ridden) and grown. The Rancher never kills anything.
     */
    public static boolean mayTend(Animal animal, boolean baby) {
        return animal.handled() && !baby;
    }

    /**
     * Whether a Rancher's next milking is due: never milked, the clock went back (a new world), or at least
     * {@link #MILK_COOLDOWN} ticks since the last one.
     *
     * @param last when this Rancher last milked, or {@link WorkAccounting#NEVER}
     */
    public static boolean milkDue(long last, long now) {
        return last == WorkAccounting.NEVER || now < last || now - last >= MILK_COOLDOWN;
    }

    /** How close (blocks) a herded animal must be to the gate for it to be opened. */
    public static final int GATE_REACH = 4;

    /** Whether the gate should stand open: a herded animal is within {@link #GATE_REACH} blocks of it. */
    public static boolean gateOpen(boolean herding, double animalDistanceSqr) {
        return herding && animalDistanceSqr <= (double) GATE_REACH * GATE_REACH;
    }
}
