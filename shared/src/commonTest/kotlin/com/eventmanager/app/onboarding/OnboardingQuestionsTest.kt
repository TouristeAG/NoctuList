package com.eventmanager.app.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingQuestionsTest {
    private val names = OnboardingDefaultNames(
        columns = listOf("Nouveaux"), checks = listOf("Appelé"),
        firstName = "Prénom", lastName = "Nom", email = "E-mail", phone = "Téléphone",
    )
    private val defaults = defaultFields(names)

    private fun q(key: String, label: String) = OnboardingQuestion(key, label)

    @Test
    fun labelsAreRecognised() {
        val cases = mapOf(
            "Adresse e-mail" to OnboardingTarget.EMAIL,
            "Numéro de téléphone" to OnboardingTarget.PHONE,
            "Date de naissance" to OnboardingTarget.BIRTH_DATE,
            "Quel âge as-tu ?" to OnboardingTarget.AGE,
            "Genre" to OnboardingTarget.GENDER,
            "Prénom" to OnboardingTarget.FIRST_NAME,
            "Nom de famille" to OnboardingTarget.LAST_NAME,
            "Nom et prénom" to OnboardingTarget.FULL_NAME,
            "Full name" to OnboardingTarget.FULL_NAME,
            "Name" to OnboardingTarget.FULL_NAME,
            "First name" to OnboardingTarget.FIRST_NAME,
            "Apellidos" to OnboardingTarget.LAST_NAME,
            "姓名" to OnboardingTarget.FULL_NAME,
            "电子邮件" to OnboardingTarget.EMAIL,
        )
        cases.forEach { (label, target) -> assertEquals(target, recogniseTarget(label), label) }
    }

    @Test
    fun otherLabelsAreFree() {
        listOf("Quels postes t'intéressent ?", "Message", "Comment as-tu entendu parler de notre nom ?", "", "  ")
            .forEach { assertEquals(OnboardingTarget.CUSTOM, recogniseTarget(it), it) }
    }

    @Test
    fun theDefaultFieldsAdoptTheRecognisedQuestions() {
        val out = fieldsForSource(
            defaults,
            listOf(q("k1", "Prénom"), q("k2", "Nom"), q("k3", "Adresse e-mail"), q("k4", "Téléphone"), q("k5", "Quels postes t'intéressent ?")),
            true,
        )
        assertEquals(5, out.size)
        assertEquals(listOf("k1", "k2", "k3", "k4"), out.take(4).map { it.sourceKey })
        assertEquals(defaults.map { it.id }, out.take(4).map { it.id })
        assertEquals(defaults.map { it.label }, out.take(4).map { it.label })
        val fifth = out[4]
        assertEquals(questionFieldId("k5"), fifth.id)
        assertEquals(OnboardingTarget.CUSTOM, fifth.target)
        assertTrue(fifth.active)
        assertFalse(fifth.primary)
    }

    @Test
    fun aSecondEmailQuestionIsAFreeField() {
        val out = fieldsForSource(defaults, listOf(q("a", "E-mail"), q("b", "Autre e-mail")), true)
        assertEquals("a", out.first { it.id == "f_email" }.sourceKey)
        val extra = out.last()
        assertEquals(questionFieldId("b"), extra.id)
        assertEquals(OnboardingTarget.CUSTOM, extra.target)
        assertFalse(extra.primary)
    }

    @Test
    fun aRecognisedQuestionWithoutADefaultFieldGetsANewPrimaryField() {
        val out = fieldsForSource(emptyList(), listOf(q("b", "Date de naissance")), true)
        assertEquals(1, out.size)
        assertEquals(OnboardingTarget.BIRTH_DATE, out[0].target)
        assertTrue(out[0].primary)
        assertEquals("Date de naissance", out[0].label)
    }

    @Test
    fun changingTheFormDetachesWhatIsGone() {
        val first = fieldsForSource(defaults, listOf(q("k1", "Prénom"), q("k5", "Message")), true)
        val second = fieldsForSource(first, listOf(q("z1", "Ville")), true)
        first.forEach { old ->
            val now = second.first { it.id == old.id }
            assertEquals(old.label, now.label)
            assertEquals("", now.sourceKey)
        }
        assertEquals("z1", second.last().sourceKey)
    }

    @Test
    fun addingOnlyNeverDetaches() {
        val first = fieldsForSource(defaults, listOf(q("k1", "Prénom")), true)
        val second = fieldsForSource(first, listOf(q("z1", "Ville")), false)
        assertEquals("k1", second.first { it.id == "f_first" }.sourceKey)
    }

    @Test
    fun linkingTwiceChangesNothing() {
        val qs = listOf(q("k1", "Prénom"), q("k2", "E-mail"), q("k5", "Message"))
        val once = fieldsForSource(defaults, qs, true)
        assertEquals(once, fieldsForSource(once, qs, true))
    }

    @Test
    fun aQuestionThatComesBackFindsItsOldField() {
        val a = fieldsForSource(defaults, listOf(q("k5", "Message")), true)
        val gone = fieldsForSource(a, listOf(q("k6", "Ville")), true)
        val back = fieldsForSource(gone, listOf(q("k5", "Message")), true)
        assertEquals("k5", back.first { it.id == questionFieldId("k5") }.sourceKey)
        assertEquals(1, back.count { it.id == questionFieldId("k5") })
    }

    @Test
    fun aSixtyFirstFieldIsNeverAdded() {
        val many = (1..70).map { q("k$it", "Question $it") }
        val out = fieldsForSource(defaults, many, true)
        assertEquals(OnboardingLimits.FIELDS, out.size)
    }

    @Test
    fun keysAreTrimmedLikeTheIdRules() {
        val out = fieldsForSource(emptyList(), listOf(q("\u00A0k1 ", "Message")), true)
        assertEquals("k1", out[0].sourceKey)
        assertEquals(questionFieldId("k1"), out[0].id)
    }

    @Test
    fun linkingAnotherFormWithTheSameLabelsReusesTheDefaultFields() {
        val a = fieldsForSource(defaults, listOf(q("k1", "Prénom"), q("k2", "Nom"), q("k3", "E-mail")), true)
        val b = fieldsForSource(a, listOf(q("z1", "Prénom"), q("z2", "Nom"), q("z3", "E-mail")), true)
        assertEquals(a.size, b.size)
        assertEquals("z1", b.first { it.id == "f_first" }.sourceKey)
        assertEquals("z2", b.first { it.id == "f_last" }.sourceKey)
        assertEquals("z3", b.first { it.id == "f_email" }.sourceKey)
        assertEquals(b, fieldsForSource(b, listOf(q("z1", "Prénom"), q("z2", "Nom"), q("z3", "E-mail")), true))
    }

    @Test
    fun wrongRecognitionsAreAvoided() {
        listOf(
            "Nom de l'association", "Nom de scène", "Nom du représentant", "Genre musical", "Nombre de places",
            "Lieu de naissance", "As-tu un ordinateur portable ?", "Es-tu mobile ?",
        ).forEach { assertEquals(OnboardingTarget.CUSTOM, recogniseTarget(it), it) }
    }
}
