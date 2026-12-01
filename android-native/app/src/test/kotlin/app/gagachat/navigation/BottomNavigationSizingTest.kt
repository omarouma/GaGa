package app.gagachat.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The five primary destinations remain available on compact Android screens. */
class BottomNavigationSizingTest {
    @Test fun smallPhonesUseCompactLabels() {
        assertTrue(useCompactBottomLabels(320f, 1f))
        assertTrue(useCompactBottomLabels(349f, 1f))
        assertFalse(useCompactBottomLabels(360f, 1f))
    }

    @Test fun accessibilityScaleKeepsNavigationTouchableWithoutCrowding() {
        assertTrue(useCompactBottomLabels(412f, 1.6f))
        assertTrue(useCompactBottomLabels(600f, 2f))
        assertFalse(useCompactBottomLabels(412f, 1.15f))
    }

    @Test fun fivePrimaryDestinationsShowBottomNavigation() {
        assertTrue(shouldShowBottomTabs(app.gagachat.feature.home.navigation.HomeRoutes.HOME, false))
        assertTrue(shouldShowBottomTabs(app.gagachat.feature.groups.GroupsRoutes.GROUPS, false))
        assertTrue(shouldShowBottomTabs(app.gagachat.feature.calls.navigation.CallRoutes.CALL_HISTORY, false))
        assertTrue(shouldShowBottomTabs(app.gagachat.feature.wallet.WalletRoutes.WALLET, false))
        assertTrue(shouldShowBottomTabs(app.gagachat.feature.settings.navigation.SettingsRoutes.SECURITY_HUB, false))
    }

    @Test fun todayAndProfileAreNotPrimaryTabs() {
        assertFalse(shouldShowBottomTabs(app.gagachat.feature.dailylife.DailyRoutes.HOME, false))
        assertFalse(shouldShowBottomTabs(app.gagachat.feature.profile.navigation.ProfileRoutes.PROFILE, false))
        assertFalse(shouldShowBottomTabs(app.gagachat.feature.profile.navigation.ProfileRoutes.profile("another-user"), false))
    }

    @Test fun keyboardHidesBottomNavigationAndPeopleRequestsKeepContextNavigation() {
        assertTrue(shouldShowBottomTabs(app.gagachat.feature.home.navigation.HomeRoutes.HOME, false))
        assertFalse(shouldShowBottomTabs(app.gagachat.feature.home.navigation.HomeRoutes.HOME, true))
        assertFalse(shouldShowBottomTabs("chat/room/123", false))
        assertTrue(shouldShowBottomTabs("people/requests", false))
        assertFalse(shouldShowBottomTabs("people/requests", true))
    }
}
