package za.co.neroland.nerocolonies.entity.ai.profession;

/**
 * When a crop is ready to harvest. Pure. The Farmer's world side still asks the crop block
 * ({@code CropBlock#isMaxAge}), which is this rule for every vanilla crop and for a mod crop that
 * uses the same age property. What is replanted afterwards is {@code content/CropRules}.
 */
public final class HarvestRules {

    private HarvestRules() {
    }

    /** A crop is mature when its age has reached its maximum. A non-positive maximum is never mature. */
    public static boolean mature(int age, int maxAge) {
        return maxAge > 0 && age >= maxAge;
    }
}
