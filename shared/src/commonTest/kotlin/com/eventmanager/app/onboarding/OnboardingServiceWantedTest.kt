package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingServiceWantedTest {

    @Test
    fun wantedInTheAdminArea() {
        assertTrue(onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "org1"))
    }

    @Test
    fun notWantedAfterLeavingToWelcomeWhileThePanelFlagIsStillTrue() {
        assertFalse(onboardingServiceWanted(adminPanelActive = true, adminOnScreen = false, spaceEnabled = true, orgId = "org1"))
    }

    @Test
    fun wantedAgainAfterReEntry() {
        val left = onboardingServiceWanted(adminPanelActive = true, adminOnScreen = false, spaceEnabled = true, orgId = "org1")
        val back = onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "org1")
        assertFalse(left)
        assertTrue(back)
    }

    @Test
    fun notWantedWhenThePanelIsOffTheSpaceIsOffOrTheOrgIsUnknown() {
        assertFalse(onboardingServiceWanted(adminPanelActive = false, adminOnScreen = true, spaceEnabled = true, orgId = "org1"))
        assertFalse(onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = false, orgId = "org1"))
        assertFalse(onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "  "))
    }

    @Test
    fun notWantedWhileAnOrganisationSwitchWaitsForTheAdmin() {
        assertFalse(onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "org2", reauthPending = true))
    }

    @Test
    fun wantedOnTheNewOrganisationAfterTheAdminAuthenticated() {
        assertTrue(onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "org2", reauthPending = false))
    }

    @Test
    fun wantedOnThePreviousOrganisationAfterACancel() {
        val pending = onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "org2", reauthPending = true)
        val back = onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "org1", reauthPending = false)
        assertFalse(pending)
        assertTrue(back)
    }
}
