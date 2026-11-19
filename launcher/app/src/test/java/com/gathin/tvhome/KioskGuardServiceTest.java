package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class KioskGuardServiceTest {
    private static final int NEVER_DISMISSED = -1;

    @Test public void everythingGrantedNeverShows() {
        assertFalse(KioskGuardService.shouldShowPanel(7, NEVER_DISMISSED, false, false));
    }

    @Test public void aMissingPermissionShowsOncePerProcess() {
        assertTrue(KioskGuardService.shouldShowPanel(1, NEVER_DISMISSED, false, false));
        assertFalse(KioskGuardService.shouldShowPanel(1, NEVER_DISMISSED, true, false));
    }

    @Test public void comingBackFromASettingsScreenShowsAgain() {
        assertTrue(KioskGuardService.shouldShowPanel(1, NEVER_DISMISSED, true, true));
    }

    @Test public void aDismissedStateStaysAwayAcrossRestarts() {
        assertFalse(KioskGuardService.shouldShowPanel(1, 1, false, false));
        assertFalse(KioskGuardService.shouldShowPanel(1, 1, true, true));
    }

    @Test public void aChangedStateShowsAgain() {
        // dismissed with only the helper on; then the helper was turned off
        assertTrue(KioskGuardService.shouldShowPanel(0, 1, false, false));
    }
}
