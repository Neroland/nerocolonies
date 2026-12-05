package za.co.neroland.nerocolonies.colony;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** How many sites a colony keeps going, when the next building may start, and who works where. */
class ConcurrentBuildsTest {

    @Test
    @DisplayName("One site per Builder, at least one, at most the cap and never past the hard ceiling")
    void allowedSites() {
        assertEquals(1, ConcurrentBuilds.allowedSites(0, 3), "no Builder still builds one at a time");
        assertEquals(1, ConcurrentBuilds.allowedSites(1, 3));
        assertEquals(2, ConcurrentBuilds.allowedSites(2, 3));
        assertEquals(3, ConcurrentBuilds.allowedSites(5, 3), "the cap holds");
        assertEquals(1, ConcurrentBuilds.allowedSites(5, 0), "a cap below one is one");
        assertEquals(ConcurrentBuilds.MAX_SITES, ConcurrentBuilds.allowedSites(50, 50));
    }

    @Test
    @DisplayName("A build counts as started once a cell has been worked")
    void started() {
        assertFalse(ConcurrentBuilds.started(0, 100));
        assertTrue(ConcurrentBuilds.started(1, 100));
        assertFalse(ConcurrentBuilds.started(0, 0));
    }

    @Test
    @DisplayName("The next building starts only with room for a site and every build ahead of it started")
    void mayStartAnother() {
        assertTrue(ConcurrentBuilds.mayStartAnother(List.of(), 1), "an idle colony always starts one");
        assertFalse(ConcurrentBuilds.mayStartAnother(List.of(true), 1), "one Builder: one site");
        assertTrue(ConcurrentBuilds.mayStartAnother(List.of(true), 2));
        assertFalse(ConcurrentBuilds.mayStartAnother(List.of(false), 2), "the build ahead has not started");
        assertFalse(ConcurrentBuilds.mayStartAnother(List.of(true, false), 3));
        assertTrue(ConcurrentBuilds.mayStartAnother(List.of(true, true), 3));
        assertFalse(ConcurrentBuilds.mayStartAnother(List.of(true, true, true), 3), "all sites taken");
    }

    @Test
    @DisplayName("Builders are spread over the sites in turn")
    void spread() {
        assertEquals(0, ConcurrentBuilds.siteFor(0, 2));
        assertEquals(1, ConcurrentBuilds.siteFor(1, 2));
        assertEquals(0, ConcurrentBuilds.siteFor(2, 2));
        assertEquals(0, ConcurrentBuilds.siteFor(4, 1));
        assertEquals(-1, ConcurrentBuilds.siteFor(0, 0));
    }
}
