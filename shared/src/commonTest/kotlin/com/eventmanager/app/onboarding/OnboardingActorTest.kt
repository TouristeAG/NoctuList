package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals

class OnboardingActorTest {

    @Test
    fun nullIsEmpty() {
        assertEquals("", actorName(null))
    }

    @Test
    fun blankIsEmpty() {
        assertEquals("", actorName("  "))
    }

    @Test
    fun spacesAreTrimmedAndCollapsed() {
        assertEquals("Léa Martin", actorName("  Léa   Martin "))
    }

    @Test
    fun aLongNameIsCutTo60() {
        val result = actorName("a".repeat(100))
        assertEquals(60, result.length)
        assertEquals("a".repeat(60), result)
    }

    @Test
    fun tabsAndLineBreaksBecomeOneSpace() {
        assertEquals("Léa Martin", actorName("Léa\t\n Martin\r\n"))
    }

    @Test
    fun nonBreakingSpacesAreCollapsedToo() {
        assertEquals("Léa Martin", actorName("\u00A0Léa\u00A0\u2007\u202FMartin\u202F"))
        assertEquals("", actorName("\u00A0\u2007\u202F"))
    }

    @Test
    fun theCutNeverSplitsASurrogatePair() {
        val name = "a".repeat(59) + "\uD83D\uDE00" + "b"
        val result = actorName(name)
        assertEquals("a".repeat(59), result)
        val whole = "a".repeat(58) + "\uD83D\uDE00" + "b"
        assertEquals("a".repeat(58) + "\uD83D\uDE00", actorName(whole))
    }
}
