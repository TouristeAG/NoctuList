package com.eventmanager.app.ui.navigation

import com.eventmanager.app.data.models.EnabledSpaces

/**
 * Top-level app destinations shared between Android and desktop shells.
 */
enum class AppRootDestination {
    SetupWizard,
    Welcome,
    AdminAuth,
    AdminSetup,
    AdminMain,
    Billeterie,
}

/** Onboarding gets index 6 so the stored indices 0..5 keep their meaning. */
enum class AdminTab(val index: Int) {
    Dashboard(0),
    Guests(1),
    Volunteers(2),
    Shifts(3),
    Benefits(4),
    Settings(5),
    Onboarding(6),
    /** Permanent and temporary guests; the Guest-List itself only shows who may enter. */
    Invites(7);

    companion object {
        fun fromIndex(index: Int): AdminTab = entries.firstOrNull { it.index == index } ?: Dashboard
    }
}

/**
 * Tabs in display order: Invité·e·s comes right after the Guest-List; Onboarding sits between
 * Benefits and Settings, and only when its space is on.
 */
fun adminTabsFor(spaces: EnabledSpaces): List<AdminTab> = buildList {
    add(AdminTab.Dashboard)
    add(AdminTab.Guests)
    add(AdminTab.Invites)
    add(AdminTab.Volunteers)
    add(AdminTab.Shifts)
    add(AdminTab.Benefits)
    if (spaces.onboarding) add(AdminTab.Onboarding)
    add(AdminTab.Settings)
}

/** The tab to show for [index]: Dashboard when that tab is not in [tabs]. */
fun visibleAdminTab(index: Int, tabs: List<AdminTab>): AdminTab =
    tabs.firstOrNull { it.index == index } ?: AdminTab.Dashboard

/** Neighbour of [current] in [tabs], wrapping when [wrap]; [current] itself at an end otherwise. */
fun adjacentAdminTab(current: AdminTab, tabs: List<AdminTab>, forward: Boolean, wrap: Boolean): AdminTab {
    if (tabs.isEmpty()) return current
    val position = tabs.indexOf(current)
    if (position < 0) return tabs.first()
    val next = if (forward) position + 1 else position - 1
    return when {
        next in tabs.indices -> tabs[next]
        wrap -> if (forward) tabs.first() else tabs.last()
        else -> current
    }
}

enum class BilleterieSection {
    Home,
    GuestList,
    Scanner,
    Pos,
    Settings
}

data class AppNavigationState(
    val destination: AppRootDestination = AppRootDestination.Welcome,
    val adminTab: AdminTab = AdminTab.Dashboard,
    val billeterieSection: BilleterieSection = BilleterieSection.Home,
    val showAdminAuth: Boolean = false,
    val showAdminSetup: Boolean = false,
)
