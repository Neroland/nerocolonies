package za.co.neroland.nerocolonies.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BeaconLightTest {

    @Test
    void theAlarmComesFirst() {
        assertEquals(BeaconLight.ALARM, BeaconLight.of(true, false, true, 0, 5));
    }

    @Test
    void anythingThePlayerHasToSeeToIsAmber() {
        assertEquals(BeaconLight.HELP, BeaconLight.of(false, false, false, 9, 5));
        assertEquals(BeaconLight.HELP, BeaconLight.of(false, true, true, 9, 5));
        assertEquals(BeaconLight.HELP, BeaconLight.of(false, true, false, 0, 5));
    }

    @Test
    void anEmptyColonyNeedsNoFood() {
        assertEquals(BeaconLight.CALM, BeaconLight.of(false, true, false, 0, 0));
        assertEquals(BeaconLight.CALM, BeaconLight.of(false, true, false, 1, 5));
    }
}
