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
}
