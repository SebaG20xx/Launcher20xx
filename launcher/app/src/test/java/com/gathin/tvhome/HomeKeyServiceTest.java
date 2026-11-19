package com.gathin.tvhome;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HomeKeyServiceTest {
    private static final long SOON = 45_000L;

    @Test public void aTapIsAShortPress() {
        assertTrue(HomeKeyService.isShortPress(1_000, 1_120, 400));
    }

    @Test public void holdingPastTheTimeoutIsALongPress() {
        assertFalse(HomeKeyService.isShortPress(1_000, 1_400, 400));
        assertFalse(HomeKeyService.isShortPress(1_000, 3_000, 400));
    }

    @Test public void firstBindOfANewBootProbes() {
        assertTrue(HomeKeyService.firstBindAfterBoot(12, 11, SOON));
        assertTrue(HomeKeyService.firstBindAfterBoot(1, -1, SOON));
    }

    @Test public void aRebindInTheSameBootDoesNot() {
        assertFalse(HomeKeyService.firstBindAfterBoot(12, 12, SOON));
    }

    @Test public void aBindLongAfterBootDoesNot() {
        assertFalse(HomeKeyService.firstBindAfterBoot(12, 11, HomeKeyService.BOOT_WINDOW_MS));
    }

    @Test public void noBootCountMeansNoProbe() {
        assertFalse(HomeKeyService.firstBindAfterBoot(-1, -1, SOON));
    }

    private static final String TV = "com.mediatek.wwtv.tvcenter";

    @Test public void liveTvBeforeAnyKeyGoesHome() {
        assertTrue(HomeKeyService.powerOnRedirect(TV, TV, SOON, HomeKeyService.BOOT_WINDOW_MS));
    }

    @Test public void otherAppsAndInputsAreLeftAlone() {
        assertFalse(HomeKeyService.powerOnRedirect(TV, "com.netflix.ninja", SOON, HomeKeyService.BOOT_WINDOW_MS));
        assertFalse(HomeKeyService.powerOnRedirect(TV, null, SOON, HomeKeyService.BOOT_WINDOW_MS));
    }

    @Test public void afterAKeyOrTheWindowLiveTvStays() {
        assertFalse(HomeKeyService.powerOnRedirect(TV, TV, SOON, 0));
        assertFalse(HomeKeyService.powerOnRedirect(TV, TV, HomeKeyService.BOOT_WINDOW_MS, HomeKeyService.BOOT_WINDOW_MS));
    }

    @Test public void offMeansNothing() {
        assertFalse(HomeKeyService.powerOnRedirect("", TV, SOON, HomeKeyService.BOOT_WINDOW_MS));
    }

    @Test public void alwaysGoesHomeAfterScreenOnUntilAKey() {
        assertTrue(HomeKeyService.stillArmed(SOON, SOON + HomeKeyService.SCREEN_ON_WINDOW_MS));
        assertFalse(HomeKeyService.stillArmed(SOON, 0));
    }

    private static final Set<String> INSTALLED_HOMES = new HashSet<>(Arrays.asList(
            "com.tivo.hydra.app", "com.google.android.apps.tv.launcherx", "com.android.tv.settings",
            "com.android.settings", "com.gathin.tvhome"));

    @Test public void aSinglePackageStaysOnePackage() {
        assertEquals(Collections.singleton("com.tivo.hydra.app"),
                HomeKeyService.redirectPackages("com.tivo.hydra.app", INSTALLED_HOMES, "com.gathin.tvhome"));
    }

    @Test public void aCommaListIsSplitAndTrimmed() {
        assertEquals(new HashSet<>(Arrays.asList("com.tivo.hydra.app", "com.google.android.tvlauncher")),
                HomeKeyService.redirectPackages(" com.tivo.hydra.app , com.google.android.tvlauncher,", INSTALLED_HOMES,
                        "com.gathin.tvhome"));
    }

    @Test public void aStarTakesEveryOtherHomeButNeverSettingsOrItself() {
        assertEquals(new HashSet<>(Arrays.asList("com.tivo.hydra.app", "com.google.android.apps.tv.launcherx")),
                HomeKeyService.redirectPackages("*", INSTALLED_HOMES, "com.gathin.tvhome"));
    }

    @Test public void anEmptyValueRedirectsNothing() {
        assertTrue(HomeKeyService.redirectPackages("", INSTALLED_HOMES, "com.gathin.tvhome").isEmpty());
    }
}
