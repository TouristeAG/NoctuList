package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnboardingFormCodecTest {
    private val source = OnboardingFormSource(
        kind = OnboardingSourceKind.GOOGLE_FORMS,
        sourceId = "form-1",
        title = "Inscriptions",
        questions = listOf(OnboardingQuestion("a", "Prénom"), OnboardingQuestion("b", "Email")),
        timestamped = false,
    )

    private fun map(vararg extra: Pair<String, Any?>): Map<String, Any?> =
        formSourceToMap(source, 1L) + extra

    @Test
    fun aSourceRoundTrips() {
        assertEquals(source, formSourceFromMap(formSourceToMap(source, 5L)))
    }

    @Test
    fun whatIsNotALinkedFormIsNull() {
        assertNull(formSourceFromMap(map("kind" to "MANUAL")))
        assertNull(formSourceFromMap(map("kind" to "CSV")))
        assertNull(formSourceFromMap(map("kind" to "TYPEFORM")))
        assertNull(formSourceFromMap(map("schema" to 2L)))
        assertNull(formSourceFromMap(map() - "schema"))
        for (kind in listOf("GOOGLE_FORMS", "GOOGLE_SHEETS", "WEBHOOK")) {
            assertNull(formSourceFromMap(map("kind" to kind, "sourceId" to " ")))
        }
    }

    @Test
    fun questionsAreCleanedAndCapped() {
        val many = (1..70).map { mapOf("key" to "k$it", "label" to "L$it") }
        assertEquals(60, formSourceFromMap(map("questions" to many))!!.questions.size)
        val long = formSourceFromMap(map("questions" to listOf(mapOf("key" to "k", "label" to "x".repeat(300)))))!!
        assertEquals(200, long.questions.single().label.length)
        val odd = listOf(
            mapOf("key" to " ", "label" to "blank"),
            mapOf("key" to "k", "label" to "first"),
            mapOf("key" to "k", "label" to "second"),
        )
        val cleaned = formSourceFromMap(map("questions" to odd))!!.questions
        assertEquals(listOf(OnboardingQuestion("k", "first")), cleaned)
    }

    @Test
    fun questionKeysAreTrimmedBeforeTheyAreKept() {
        val raw = listOf(mapOf("key" to "  k\u00A0", "label" to "x"), mapOf("key" to "k", "label" to "y"))
        assertEquals(listOf(OnboardingQuestion("k", "x")), formSourceFromMap(map("questions" to raw))!!.questions)
    }

    @Test
    fun anIntakeRoundTripsAndToleratesDamage() {
        val intake = OnboardingIntake("5:abc", 1234L, OnboardingCheckBy.SERVER, 3, "NO_ACCESS", "GOOGLE_SHEETS|s:0")
        assertEquals(intake, intakeFromMap(intakeToMap(intake, 9L)))
        val damaged = intakeFromMap(
            mapOf(
                "schema" to 1L, "lastCheckAt" to 1700000000000.0, "lastCheckBy" to "ROBOT",
                "lastCheckCount" to -4L, "lastErrorCode" to "NO_ACCESS: léa@x",
            ),
        )!!
        assertEquals(1700000000000L, damaged.lastCheckAt)
        assertEquals(OnboardingCheckBy.DEVICE, damaged.lastCheckBy)
        assertEquals(0, damaged.lastCheckCount)
        assertEquals("NO_ACCESS", damaged.lastErrorCode)
        assertEquals("", damaged.sourceKey)
    }

    @Test
    fun theSourceKeyIsKindAndSourceId() {
        assertEquals("GOOGLE_SHEETS|s:0", onboardingSourceKey(OnboardingSourceKind.GOOGLE_SHEETS, "s:0"))
        val source = OnboardingFormSource(OnboardingSourceKind.WEBHOOK, "hook", "", emptyList())
        assertEquals("WEBHOOK|hook", onboardingSourceKey(source))
        assertEquals("", onboardingSourceKey(null))
    }

    @Test
    fun theServerIsAliveForFortyFiveMinutes() {
        val now = 10_000_000_000L
        val min = 60_000L
        assertTrue(serverAlive(OnboardingServerInfo(now - 44 * min, "a", true), now))
        assertTrue(serverAlive(OnboardingServerInfo(now - 45 * min, "a", true), now))
        assertTrue(serverAlive(OnboardingServerInfo(now + 5 * min, "a", true), now))
        assertFalse(serverAlive(OnboardingServerInfo(now - 46 * min, "a", true), now))
        assertFalse(serverAlive(null, now))
    }

    @Test
    fun theServerNoteIsReadWithoutTrustingItsTypes() {
        val full = serverInfoFromMap(
            mapOf(
                "schema" to 1L, "lastModified" to 5L, "runAt" to 900L, "account" to "srv@x", "hook" to false,
                "checkCode" to "NO_ACCESS", "checkKey" to "GOOGLE_FORMS|f", "checkAt" to 800.0, "failedWriteRuns" to 3L,
            ),
        )
        assertEquals(OnboardingServerInfo(900L, "srv@x", false, "NO_ACCESS", "GOOGLE_FORMS|f", 800L, 3), full)
        // Absent hook: not known (an older server, or a probe that never got an answer).
        val bare = serverInfoFromMap(mapOf("schema" to 1L, "runAt" to 900L))!!
        assertNull(bare.hook)
        assertEquals(OnboardingServerInfo(900L, "", null), bare)
        val damaged = serverInfoFromMap(
            mapOf(
                "schema" to 1L, "runAt" to "soon", "account" to 4L, "hook" to "true", "checkCode" to listOf("NO_ACCESS"),
                "checkKey" to 7L, "checkAt" to mapOf("x" to 1), "failedWriteRuns" to -2L,
            ),
        )!!
        assertEquals(OnboardingServerInfo(0L, "", null, "", "", 0L, 0), damaged)
        assertEquals(Int.MAX_VALUE, serverInfoFromMap(mapOf("schema" to 1L, "failedWriteRuns" to 1e12))!!.failedWriteRuns)
        assertNull(serverInfoFromMap(mapOf("schema" to 2L, "runAt" to 900L)))
    }
}
