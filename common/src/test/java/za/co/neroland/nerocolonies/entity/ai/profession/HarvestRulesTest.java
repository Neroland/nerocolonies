package za.co.neroland.nerocolonies.entity.ai.profession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.content.CropRules;

/** A crop is harvested only at its last age, and replanting stays on the colony-crop rules. */
class HarvestRulesTest {

    @Test
    @DisplayName("only a crop at its maximum age is mature")
    void mature() {
        assertFalse(HarvestRules.mature(0, 7));
        assertFalse(HarvestRules.mature(6, 7));
        assertTrue(HarvestRules.mature(7, 7));
        assertTrue(HarvestRules.mature(8, 7));
        assertFalse(HarvestRules.mature(3, 0));
        assertFalse(HarvestRules.mature(0, -1));
    }

    @Test
    @DisplayName("a harvested food crop is replanted; a resource crop off its ring is not")
    void replant() {
        assertEquals(CropRules.Replant.SAME, CropRules.replant(false, false, false, false));
        assertEquals(CropRules.Replant.NONE, CropRules.replant(true, false, true, false));
        assertEquals(CropRules.Replant.RESOURCE, CropRules.replant(false, true, false, true));
        assertEquals(CropRules.Replant.SAME, CropRules.replant(true, true, true, true));
    }
}
