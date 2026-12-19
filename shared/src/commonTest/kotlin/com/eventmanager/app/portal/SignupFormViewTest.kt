package com.eventmanager.app.portal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SignupFormViewTest {
    private fun doc(status: String?, extra: Map<String, Any?> = emptyMap()): Map<String, Any?> =
        mapOf<String, Any?>(
            "formId" to "f",
            "holderType" to "VOLUNTEER",
            "createdAt" to 100L,
            "expiresAtMillis" to 200L,
        ) + (if (status == null) emptyMap() else mapOf("status" to status)) + extra

    @Test
    fun aRulesProbeIsNotAForm() {
        assertNull(signupFormViewFromMap(VolunteerSignupForm.RULES_PROBE, doc("PROBE")))
        assertNull(signupFormViewFromMap("f1", doc(null)))
        assertNull(signupFormViewFromMap("f1", doc(null, mapOf("status" to 5L))))
        val form = assertNotNull(signupFormViewFromMap("f1", doc("OPEN")))
        assertEquals("f1", form.formId)
        assertEquals("OPEN", form.status)
        assertEquals(100L, form.createdAt)
        assertEquals(200L, form.expiresAtMillis)
    }

    @Test
    fun aGuestFormIsMarked() {
        assertTrue(signupFormViewFromMap("f1", doc("OPEN", mapOf("holderType" to "GUEST")))!!.guest)
        assertFalse(signupFormViewFromMap("f1", doc("OPEN"))!!.guest)
        assertFalse(signupFormViewFromMap("f1", doc("OPEN", mapOf("holderType" to "guest")))!!.guest)
        assertFalse(signupFormViewFromMap("f1", doc("OPEN") - "holderType")!!.guest)
    }

    @Test
    fun anEmptiedPrefillReadsAsNoPrefill() {
        assertEquals(SIGNUP_PREFILL_KEYS, emptiedPrefill().keys)
        assertTrue(emptiedPrefill().values.all { it.isEmpty() })
        assertFalse(hasPrefilledValue(emptiedPrefill()))
        assertEquals(emptyMap(), signupFormViewFromMap("f1", doc("REFUSED", mapOf("prefill" to emptiedPrefill())))!!.prefill)
        val partly = signupFormViewFromMap("f1", doc("OPEN", mapOf("prefill" to mapOf("firstName" to "Léa", "email" to " "))))!!
        assertEquals(mapOf("firstName" to "Léa"), partly.prefill)
        assertTrue(hasPrefilledValue(mapOf("firstName" to "", "email" to "lea@example.org")))
        assertFalse(hasPrefilledValue(null))
    }

    @Test
    fun prefillKeepsKnownKeysOnly() {
        val form = signupFormViewFromMap(
            "f1",
            doc(
                "OPEN",
                mapOf(
                    "prefill" to mapOf(
                        "firstName" to "Léa", "lastName" to "Martin", "email" to "lea@example.org", "phone" to "+41795550142",
                        "dateOfBirth" to "2002-03-12", "gender" to "FEMALE", "city" to "Genève", "nickname" to 5L,
                    ),
                    "reviewRequired" to "true",
                    "onboardingPersonId" to "p1",
                ),
            ),
        )!!
        assertEquals(setOf("firstName", "lastName", "email", "phone", "dateOfBirth", "gender"), form.prefill.keys)
        assertEquals("Léa", form.prefill["firstName"])
        assertFalse(form.reviewRequired)
        assertEquals("p1", form.onboardingPersonId)
        assertTrue(signupFormViewFromMap("f1", doc("REVIEW", mapOf("reviewRequired" to true)))!!.reviewRequired)
        assertEquals(emptyMap(), signupFormViewFromMap("f1", doc("OPEN", mapOf("prefill" to listOf("firstName", "Léa"))))!!.prefill)
        val answered = signupFormViewFromMap(
            "f1",
            doc(
                "REVIEW",
                mapOf(
                    "prefill" to mapOf("firstName" to 3L),
                    "submittedUid" to "uid-1", "email" to "lea@example.org", "firstName" to "Léa", "lastName" to "Martin",
                    "phone" to "+41795550142", "dateOfBirth" to "2002-03-12", "gender" to "FEMALE",
                    "photoPath" to "orgs/o/portalSignupPhotos/f1.jpg", "submittedAt" to "300", "reviewedAt" to 400.0, "refusedAt" to 500L,
                ),
            ),
        )!!
        assertEquals(emptyMap(), answered.prefill)
        assertEquals("uid-1", answered.uid)
        assertEquals("lea@example.org", answered.email)
        assertEquals("FEMALE", answered.gender)
        assertEquals("orgs/o/portalSignupPhotos/f1.jpg", answered.photoPath)
        assertEquals(300L, answered.submittedAt)
        assertEquals(400L, answered.reviewedAt)
        assertEquals(500L, answered.refusedAt)
    }

    @Test
    fun theQueueHoldsVolunteerFormsInReviewOldestFirst() {
        fun view(id: String, status: String, submittedAt: Long, guest: Boolean = false) = signupFormViewFromMap(
            id,
            doc(status, mapOf("submittedAt" to submittedAt, "holderType" to if (guest) "GUEST" else "VOLUNTEER")),
        )!!
        val forms = listOf(
            view("late", "REVIEW", 30L),
            view("guest", "REVIEW", 5L, guest = true),
            view("done", "SUBMITTED", 1L),
            view("early", "REVIEW", 10L),
            view("open", "OPEN", 0L),
        )
        assertEquals(listOf("early", "late"), reviewQueue(forms).map { it.formId })
    }
}
