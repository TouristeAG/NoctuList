package com.eventmanager.app.ui.navigation

import com.eventmanager.app.data.models.EnabledSpaces
import kotlin.test.Test
import kotlin.test.assertEquals

class AdminTabsTest {

    private val spacesOff = EnabledSpaces(ticketing = true, pos = true, cloakroom = false, onboarding = false)
    private val spacesOn = spacesOff.copy(onboarding = true)
    private val tabsOff = adminTabsFor(spacesOff)
    private val tabsOn = adminTabsFor(spacesOn)

    @Test
    fun withTheSpaceOffTheSevenTabsKeepTodaysOrder() {
        assertEquals(
            listOf(
                AdminTab.Dashboard,
                AdminTab.Guests,
                AdminTab.Invites,
                AdminTab.Volunteers,
                AdminTab.Shifts,
                AdminTab.Benefits,
                AdminTab.Settings,
            ),
            tabsOff,
        )
    }

    @Test
    fun withTheSpaceOnOnboardingSitsBeforeSettings() {
        assertEquals(8, tabsOn.size)
        assertEquals(AdminTab.Onboarding, tabsOn[6])
        assertEquals(AdminTab.Settings, tabsOn.last())
    }

    @Test
    fun invitesComesRightAfterTheGuestList() {
        assertEquals(tabsOff.indexOf(AdminTab.Guests) + 1, tabsOff.indexOf(AdminTab.Invites))
        assertEquals(AdminTab.Invites, visibleAdminTab(7, tabsOff))
    }

    @Test
    fun anAbsentTabFallsBackToDashboard() {
        assertEquals(AdminTab.Dashboard, visibleAdminTab(6, tabsOff))
        assertEquals(AdminTab.Onboarding, visibleAdminTab(6, tabsOn))
        assertEquals(AdminTab.Settings, visibleAdminTab(5, tabsOff))
    }

    @Test
    fun neighboursFollowTheDisplayOrder() {
        assertEquals(AdminTab.Onboarding, adjacentAdminTab(AdminTab.Benefits, tabsOn, forward = true, wrap = false))
        assertEquals(AdminTab.Dashboard, adjacentAdminTab(AdminTab.Settings, tabsOn, forward = true, wrap = true))
        assertEquals(AdminTab.Settings, adjacentAdminTab(AdminTab.Settings, tabsOn, forward = true, wrap = false))
        assertEquals(AdminTab.Settings, adjacentAdminTab(AdminTab.Dashboard, tabsOn, forward = false, wrap = true))
        assertEquals(AdminTab.Dashboard, adjacentAdminTab(AdminTab.Dashboard, tabsOn, forward = false, wrap = false))
        assertEquals(AdminTab.Benefits, adjacentAdminTab(AdminTab.Onboarding, tabsOn, forward = false, wrap = false))
    }
}
