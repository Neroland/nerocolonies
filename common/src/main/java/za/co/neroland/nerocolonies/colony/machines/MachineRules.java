package za.co.neroland.nerocolonies.colony.machines;

import org.jetbrains.annotations.Nullable;

/**
 * The pure rules of tagged machines (since 1.14.0): who may be tagged, how many Engineers they need and what a
 * machine says about itself. Unit-tested.
 */
public final class MachineRules {

    /** Tagged machines one Engineer of a Planning Hall looks after. */
    public static final int MACHINES_PER_ENGINEER = 8;

    private MachineRules() {
    }

    /** What a tagged machine is doing, for the screen, the tag's light, the command and the app. */
    public enum Status {
        /** Items move, or nothing is needed right now. */
        WORKING("working"),
        /** It wants something colony storage cannot spare. */
        WAITING("waiting"),
        /** It has products, and colony storage has no room for them. */
        STORAGE_FULL("storage_full"),
        /** Nothing is set up yet. */
        NOT_SET_UP("not_set_up"),
        /** Its chunk is not loaded. */
        ASLEEP("asleep"),
        /** Tagged machines are switched off on this server. */
        OFF("off");

        private final String key;

        Status(String key) {
            this.key = key;
        }

        /** The name used in language keys and by the companion app. */
        public String key() {
            return this.key;
        }

        /** The colour of the light on the tag. */
        public Light light() {
            return switch (this) {
                case WORKING -> Light.GREEN;
                case WAITING, STORAGE_FULL -> Light.AMBER;
                case NOT_SET_UP, ASLEEP, OFF -> Light.OFF;
            };
        }
    }

    public enum Light {
        OFF, GREEN, AMBER
    }

    /** Works out the status, the most pressing first. */
    public static Status status(boolean enabled, boolean loaded, boolean setUp, boolean short_, boolean outputStuck) {
        if (!enabled) {
            return Status.OFF;
        }
        if (!setUp) {
            return Status.NOT_SET_UP;
        }
        if (!loaded) {
            return Status.ASLEEP;
        }
        if (outputStuck) {
            return Status.STORAGE_FULL;
        }
        return short_ ? Status.WAITING : Status.WORKING;
    }

    /** Engineer places a Planning Hall opens for the colony's tagged machines, before the trade's own limit. */
    public static int engineers(int tagged) {
        return tagged <= 0 ? 0 : (tagged + MACHINES_PER_ENGINEER - 1) / MACHINES_PER_ENGINEER;
    }

    /** What the tag found where the player used it. */
    public record Site(boolean enabled, boolean ownColony, boolean mayManage, boolean mayTouch, boolean machine,
            boolean refused, boolean tended, boolean tagged, int count, int cap) {
    }

    /** Why a machine cannot be tagged, as the end of a language key, or null when it can. */
    @Nullable
    public static String refusal(Site site) {
        if (!site.enabled()) {
            return "off";
        }
        if (!site.ownColony()) {
            return "no_colony";
        }
        if (!site.mayManage()) {
            return "not_allowed";
        }
        if (!site.mayTouch()) {
            return "protected";
        }
        if (site.refused()) {
            return "not_this_block";
        }
        if (!site.machine()) {
            return "no_machine";
        }
        if (site.tended()) {
            return "building";
        }
        if (!site.tagged() && site.count() >= site.cap()) {
            return "too_many";
        }
        return null;
    }

    /**
     * Whether a stack in a tagged machine is a product. Everything the machine was not given is one. Fuel is one
     * too when it lies where the machine itself would not accept it: charcoal in a furnace that burns charcoal.
     */
    public static boolean product(boolean input, boolean fuel, boolean slotAccepts) {
        return !input && (!fuel || !slotAccepts);
    }
}
