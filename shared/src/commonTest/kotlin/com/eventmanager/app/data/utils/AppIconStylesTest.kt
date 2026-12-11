package com.eventmanager.app.data.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppIconStylesTest {
    private val all = listOf("sunset_light", "sunset_dark", "blue_dark", "paper", "ink", "orange_full")

    @Test
    fun choosingAnotherIconTurnsTheDefaultOff() {
        val plan = AppIconStyles.planSwitch("blue_dark", enabledNow = setOf("sunset_light"), all = all)
        assertEquals(listOf("blue_dark"), plan.enable)
        assertEquals(listOf("sunset_light"), plan.disable)
    }

    @Test
    fun aPhoneShowingTwoIconsIsRepaired() {
        val plan = AppIconStyles.planSwitch("blue_dark", enabledNow = setOf("sunset_light", "blue_dark"), all = all)
        assertTrue(plan.enable.isEmpty())
        assertEquals(listOf("sunset_light"), plan.disable)
    }

    @Test
    fun nothingChangesWhenTheStateIsAlreadyRight() {
        assertTrue(AppIconStyles.planSwitch("paper", enabledNow = setOf("paper"), all = all).isEmpty)
    }

    @Test
    fun aPhoneWithNoIconGetsOneBack() {
        val plan = AppIconStyles.planSwitch("ink", enabledNow = emptySet(), all = all)
        assertEquals(listOf("ink"), plan.enable)
        assertTrue(plan.disable.isEmpty())
    }

    @Test
    fun anUnknownIconFallsBackToTheDefault() {
        val plan = AppIconStyles.planSwitch("gone", enabledNow = setOf("ink"), all = AppIconStyles.ALL_ICON_STYLES)
        assertEquals(listOf(AppIconStyles.DEFAULT), plan.enable)
        assertEquals(listOf("ink"), plan.disable)
    }

    @Test
    fun oldKeysBecomeTheIconThatReusesTheirLauncherEntry() {
        assertEquals("sunset_light", AppIconStyles.migrate("white"))
        assertEquals("sunset_dark", AppIconStyles.migrate("black"))
        assertEquals("violet_light", AppIconStyles.migrate("pink"))
        assertEquals("blue_dark", AppIconStyles.migrate("blue_dark"))
        assertEquals(AppIconStyles.DEFAULT, AppIconStyles.migrate("never existed"))
    }

    @Test
    fun siblingFollowsSystemBrightness() {
        assertEquals("blue_dark", AppIconStyles.siblingFor("blue_light", dark = true))
        assertEquals("blue_light", AppIconStyles.siblingFor("blue_dark", dark = false))
        assertEquals("ink", AppIconStyles.siblingFor("paper", dark = true))
        assertEquals("orange_full", AppIconStyles.siblingFor("orange_full", dark = true))
    }
}
