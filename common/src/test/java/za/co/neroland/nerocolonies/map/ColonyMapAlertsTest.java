package za.co.neroland.nerocolonies.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import net.minecraft.core.BlockPos;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerocolonies.colony.Colony;
import za.co.neroland.nerolandcore.link.LinkAlert;
import za.co.neroland.nerolandcore.map.MapAlert;

/** {@link ColonyMapAlerts}: the raise / clear rule and the alert's shape (a colony id, the beacon, no person). */
class ColonyMapAlertsTest {

    @Test
    void raisesOnArrivalAndClearsWhenTheLastEnemyLeaves() {
        assertEquals(ColonyMapAlerts.Change.RAISE, ColonyMapAlerts.change(0, 1));
        assertEquals(ColonyMapAlerts.Change.RAISE, ColonyMapAlerts.change(0, 3));
        assertEquals(ColonyMapAlerts.Change.NONE, ColonyMapAlerts.change(1, 2));
        assertEquals(ColonyMapAlerts.Change.NONE, ColonyMapAlerts.change(2, 1));
        assertEquals(ColonyMapAlerts.Change.NONE, ColonyMapAlerts.change(0, 0));
        assertEquals(ColonyMapAlerts.Change.CLEAR, ColonyMapAlerts.change(2, 0));
    }

    @Test
    void theAlertSitsOnTheBeaconAndNamesOnlyTheColony() {
        Colony colony = Colony.found(ColonyMapFixture.OWN_COLONY, "Harbour", ColonyMapFixture.HOME,
                new BlockPos(12, 70, -4), 32, ColonyMapFixture.OWNER, 0L);
        MapAlert alert = ColonyMapAlerts.alert(colony);
        assertEquals("enemy/" + ColonyMapFixture.OWN_COLONY, alert.id());
        assertEquals("nerocolonies", alert.moduleId());
        assertEquals(LinkAlert.Severity.CRITICAL, alert.severity());
        assertEquals(ColonyMapFixture.HOME, alert.dimension());
        assertEquals(12, alert.x());
        assertEquals(70, alert.y());
        assertEquals(-4, alert.z());
        assertEquals(MapAlert.MAX_TTL, alert.ttlSeconds());
        assertNotNull(alert.label());
        assertFalse(alert.id().contains(ColonyMapFixture.OWNER.toString()));
    }
}
