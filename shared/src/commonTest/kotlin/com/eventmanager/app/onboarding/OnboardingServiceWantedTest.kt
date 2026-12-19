package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test
    fun aSwitchFromNoScopedOrganisationIsPendingAndGoesBackToWelcome() {
        // The admin was not scoped to any organisation: nothing to restore, the switch still waits.
        val state = AdminOrgSwitchState.started(authOrg = "  ")
        assertTrue(state.pending)
        assertFalse(state.restoresAdminArea)
        assertFalse(onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "org2", reauthPending = state.pending))
    }

    @Test
    fun aSwitchFromAScopedOrganisationRestoresIt() {
        val state = AdminOrgSwitchState.started(authOrg = " org1 ")
        assertTrue(state.pending)
        assertTrue(state.restoresAdminArea)
        assertEquals("org1", state.orgToRestore)
    }

    @Test
    fun anAbandonedSwitchIsNoLongerPending() {
        val cleared = AdminOrgSwitchState.started(authOrg = "").cleared()
        assertFalse(cleared.pending)
        assertTrue(onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "org2", reauthPending = cleared.pending))
    }

    @Test
    fun cancellingWithNothingToRestoreLeavesTheAdminArea() {
        assertEquals(AdminOrgSwitchCancel.LEAVE_AREA, AdminOrgSwitchState.started(authOrg = "").cancel())
    }

    @Test
    fun cancellingWithAnOrganisationToRestoreRestoresItAndStaysPending() {
        val state = AdminOrgSwitchState.started(authOrg = "org1")
        assertEquals(AdminOrgSwitchCancel.RESTORE, state.cancel())
        val restoring = state.restoring()
        assertTrue(restoring.pending)
        assertFalse(onboardingServiceWanted(adminPanelActive = true, adminOnScreen = true, spaceEnabled = true, orgId = "org2", reauthPending = restoring.pending))
    }

    @Test
    fun aSecondCancelDuringARestoreIsIgnored() {
        val restoring = AdminOrgSwitchState.started(authOrg = "org1").restoring()
        assertEquals(AdminOrgSwitchCancel.IGNORE, restoring.cancel())
    }
}
