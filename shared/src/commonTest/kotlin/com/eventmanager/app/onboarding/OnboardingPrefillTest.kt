package com.eventmanager.app.onboarding

import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.portal.ReviewReadiness
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OnboardingPrefillTest {
    private val fields = listOf(
        OnboardingField("f_first", "Prénom", OnboardingTarget.FIRST_NAME, true, true, ""),
        OnboardingField("f_last", "Nom", OnboardingTarget.LAST_NAME, true, true, ""),
        OnboardingField("f_full", "Nom complet", OnboardingTarget.FULL_NAME, false, true, ""),
        OnboardingField("f_email", "E-mail", OnboardingTarget.EMAIL, true, true, ""),
        OnboardingField("f_phone", "Téléphone", OnboardingTarget.PHONE, true, true, ""),
        OnboardingField("f_birth", "Naissance", OnboardingTarget.BIRTH_DATE, false, true, ""),
        OnboardingField("f_gender", "Genre", OnboardingTarget.GENDER, false, true, ""),
    )

    private fun person(values: Map<String, String>) = OnboardingPerson(
        id = "p1", status = OnboardingStatus.ACTIVE, columnId = "c", order = 0.0, seen = true,
        createdAt = 1L, archivedAt = 0L, lastModified = 1L, source = OnboardingSource(OnboardingSourceKind.MANUAL),
        fields = values, edited = emptySet(), checks = emptyMap(), note = "",
    )

    private val lea = person(
        mapOf(
            "f_first" to " Léa ", "f_last" to "Martin", "f_email" to " Lea.Martin@Example.ORG ", "f_phone" to "+41 79 555 01 42",
            "f_birth" to "12.03.2002", "f_gender" to "Femme",
        ),
    )

    private fun row(rows: List<PrefillRow>, field: PrefillField) = rows.single { it.field == field }

    @Test
    fun theDefaultSettingIsTheFourContactFields() {
        val four = setOf(PrefillField.FIRST_NAME, PrefillField.LAST_NAME, PrefillField.EMAIL, PrefillField.PHONE)
        assertEquals(four, DEFAULT_PREFILL_FIELDS)
        assertEquals(four, prefillFieldsFromSetting(""))
        assertEquals(four, prefillFieldsFromSetting("  "))
        assertEquals("FIRST_NAME,LAST_NAME,EMAIL,PHONE", prefillFieldsToSetting(DEFAULT_PREFILL_FIELDS))
        assertEquals(setOf(PrefillField.EMAIL, PrefillField.GENDER), prefillFieldsFromSetting("GENDER, EMAIL,SHOE_SIZE"))
        assertEquals("EMAIL,GENDER", prefillFieldsToSetting(setOf(PrefillField.GENDER, PrefillField.EMAIL)))
    }

    @Test
    fun anEmptyChoiceIsKept() {
        assertEquals("NONE", prefillFieldsToSetting(emptySet()))
        assertEquals(emptySet(), prefillFieldsFromSetting("NONE"))
        assertEquals(emptySet(), prefillFieldsFromSetting(prefillFieldsToSetting(emptySet())))
    }

    @Test
    fun aFullNameIsCutAtItsFirstSpace() {
        val rows = prefillRows(person(mapOf("f_full" to "Léa Anne Martin")), fields, DEFAULT_PREFILL_FIELDS)
        assertEquals("Léa", row(rows, PrefillField.FIRST_NAME).value)
        assertEquals("Anne Martin", row(rows, PrefillField.LAST_NAME).value)
        // Used only when both names are blank.
        val both = prefillRows(person(mapOf("f_first" to "Ana", "f_full" to "Léa Martin")), fields, DEFAULT_PREFILL_FIELDS)
        assertEquals("Ana", row(both, PrefillField.FIRST_NAME).value)
        assertNull(row(both, PrefillField.LAST_NAME).value)
        val draft = volunteerDraft(person(mapOf("f_full" to "Léa Martin")), fields)
        assertEquals("Léa", draft.firstName)
        assertEquals("Martin", draft.lastName)
    }

    @Test
    fun aSwissDateIsReadDayFirst() {
        assertEquals("2002-03-12", birthDateIso("12.03.2002"))
        assertEquals("2002-03-12", birthDateIso("12/03/2002"))
        assertEquals("2002-03-12", birthDateIso("12-3-2002"))
        assertEquals("2002-03-12", birthDateIso("2002-03-12"))
        assertEquals("2002-03-12", prefillValue(PrefillField.BIRTH_DATE, " 12.03.2002 "))
    }

    @Test
    fun aMonthFirstDateIsRecognisedOnlyWhenItCannotBeADay() {
        assertEquals("2002-03-25", birthDateIso("03/25/2002"))
        assertEquals("2002-12-03", birthDateIso("03/12/2002"))
        assertNull(birthDateIso("31.02.2002"))
        assertNull(birthDateIso("13/13/2002"))
    }

    @Test
    fun aDateWithoutAFullYearIsNotPrefilled() {
        assertNull(birthDateIso("12.03.02"))
        assertNull(birthDateIso("1899-12-31"))
        assertNull(birthDateIso("12.03.2999"))
        assertNull(birthDateIso("12 mars 2002"))
        assertNull(birthDateIso("12.03/2002"))
        assertNull(birthDateIso(""))
    }

    @Test
    fun aPlainGenderIsRecognised() {
        assertEquals(Gender.FEMALE, recogniseGender("Femme"))
        assertEquals(Gender.MALE, recogniseGender("homme"))
        assertEquals(Gender.FEMALE, recogniseGender("F"))
        assertEquals(Gender.NON_BINARY, recogniseGender("Non-binaire"))
        assertEquals(Gender.MALE, recogniseGender(" Männlich "))
        assertEquals(Gender.FEMALE, recogniseGender("Féminin"))
        assertEquals(Gender.OTHER, recogniseGender("Autre"))
        assertEquals(Gender.FEMALE, recogniseGender("女"))
        assertEquals("FEMALE", prefillValue(PrefillField.GENDER, "Mme"))
    }

    @Test
    fun aGenderWithMoreWordsIsNotGuessed() {
        assertNull(recogniseGender("Femme cis"))
        assertNull(recogniseGender("F / H"))
        assertNull(recogniseGender("Je préfère ne pas le dire"))
        assertNull(recogniseGender(""))
    }

    @Test
    fun anInvalidPhoneIsShownButNotSent() {
        val rows = prefillRows(person(mapOf("f_phone" to "appelle-moi")), fields, DEFAULT_PREFILL_FIELDS)
        val phone = row(rows, PrefillField.PHONE)
        assertEquals("appelle-moi", phone.shown)
        assertNull(phone.value)
        assertFalse(phone.checked)
        assertFalse("phone" in prefillMap(rows))
    }

    @Test
    fun onlyCheckedRowsWithAValueAreSent() {
        val rows = prefillRows(lea, fields, DEFAULT_PREFILL_FIELDS)
        assertEquals(PrefillField.entries, rows.map { it.field })
        assertTrue(row(rows, PrefillField.FIRST_NAME).checked)
        assertFalse(row(rows, PrefillField.BIRTH_DATE).checked)
        assertEquals("2002-03-12", row(rows, PrefillField.BIRTH_DATE).value)
        assertEquals("12.03.2002", row(rows, PrefillField.BIRTH_DATE).shown)
        assertEquals(
            mapOf("firstName" to "Léa", "lastName" to "Martin", "email" to "lea.martin@example.org", "phone" to "+41 79 555 01 42"),
            prefillMap(rows),
        )
        val all = prefillRows(lea, fields, PrefillField.entries.toSet())
        assertEquals("FEMALE", prefillMap(all)["gender"])
        assertEquals("2002-03-12", prefillMap(all)["dateOfBirth"])
        assertEquals(emptyMap(), prefillMap(prefillRows(lea, fields, emptySet())))
        val unchecked = prefillRows(lea, fields, DEFAULT_PREFILL_FIELDS).map { if (it.field == PrefillField.EMAIL) it.copy(checked = false) else it }
        assertFalse("email" in prefillMap(unchecked))
    }

    @Test
    fun anEmailIsLowerCasedLikeThePage() {
        assertEquals("lea.martin@example.org", prefillValue(PrefillField.EMAIL, " Lea.Martin@Example.ORG "))
        assertNull(prefillValue(PrefillField.EMAIL, "lea at example"))
        assertNull(prefillValue(PrefillField.FIRST_NAME, "<b>"))
        assertNull(prefillValue(PrefillField.FIRST_NAME, "  "))
    }

    @Test
    fun aDraftCarriesWhatTheCardKnows() {
        assertEquals(
            VolunteerDraft("Léa", "Martin", "lea.martin@example.org", "+41 79 555 01 42", "2002-03-12", Gender.FEMALE),
            volunteerDraft(lea, fields),
        )
        assertEquals(VolunteerDraft("", "", "", "", "", null), volunteerDraft(person(emptyMap()), fields))
        val loose = volunteerDraft(person(mapOf("f_first" to "Léa", "f_birth" to "printemps 2002", "f_gender" to "Femme cis")), fields)
        assertEquals("", loose.dateOfBirthIso)
        assertNull(loose.gender)
    }

    @Test
    fun theNoticeSaysWhyValidationIsOff() {
        assertEquals(ReviewNotice.WILL_WAIT, reviewNotice(true, ReviewReadiness.READY))
        assertEquals(ReviewNotice.SITE_OUTDATED, reviewNotice(true, ReviewReadiness.SITE_OUTDATED))
        assertEquals(ReviewNotice.RULES_OUTDATED, reviewNotice(true, ReviewReadiness.RULES_OUTDATED))
        assertEquals(ReviewNotice.UNKNOWN, reviewNotice(true, ReviewReadiness.UNKNOWN))
        // Not checked yet: the link would be made without validation.
        assertEquals(ReviewNotice.UNKNOWN, reviewNotice(true, null))
        // The setting off wins over every answer.
        ReviewReadiness.entries.forEach { assertEquals(ReviewNotice.OFF, reviewNotice(false, it)) }
        assertEquals(ReviewNotice.OFF, reviewNotice(false, null))
    }

    @Test
    fun aCorrectedValueBecomesUsableAndChecked() {
        val rows = prefillRows(person(mapOf("f_first" to "Léa", "f_birth" to "printemps 2002")), fields, DEFAULT_PREFILL_FIELDS)
        assertNull(row(rows, PrefillField.BIRTH_DATE).value)
        assertFalse(row(rows, PrefillField.BIRTH_DATE).checked)
        val fixed = row(withCorrection(rows, PrefillField.BIRTH_DATE, " 12.03.2002 "), PrefillField.BIRTH_DATE)
        assertEquals(" 12.03.2002 ", fixed.shown)
        assertEquals("2002-03-12", fixed.value)
        assertTrue(fixed.checked)
        // A field with no answer on the card can be filled in too.
        val email = row(withCorrection(rows, PrefillField.EMAIL, "Lea@Example.org"), PrefillField.EMAIL)
        assertEquals("lea@example.org", email.value)
        assertTrue(email.checked)
    }

    @Test
    fun aCorrectionThatIsStillWrongStaysUnchecked() {
        val rows = prefillRows(lea, fields, DEFAULT_PREFILL_FIELDS)
        assertTrue(row(rows, PrefillField.PHONE).checked)
        val wrong = row(withCorrection(rows, PrefillField.PHONE, "appelle-moi"), PrefillField.PHONE)
        assertEquals("appelle-moi", wrong.shown)
        assertNull(wrong.value)
        assertFalse(wrong.checked)
        assertFalse(prefillMap(withCorrection(rows, PrefillField.PHONE, "appelle-moi")).containsKey("phone"))
    }

    @Test
    fun correctingOneRowLeavesTheOthers() {
        val rows = prefillRows(lea, fields, DEFAULT_PREFILL_FIELDS)
        val corrected = withCorrection(rows, PrefillField.FIRST_NAME, "Léane")
        assertEquals(rows.size, corrected.size)
        assertEquals(rows.map { it.field }, corrected.map { it.field })
        assertEquals("Léane", row(corrected, PrefillField.FIRST_NAME).value)
        assertEquals(rows.filter { it.field != PrefillField.FIRST_NAME }, corrected.filter { it.field != PrefillField.FIRST_NAME })
    }

    private fun fieldName(field: PrefillField): String = when (field) {
        PrefillField.FIRST_NAME -> "Prénom"
        PrefillField.LAST_NAME -> "Nom"
        PrefillField.EMAIL -> "E-mail"
        PrefillField.PHONE -> "Téléphone"
        PrefillField.BIRTH_DATE -> "Date de naissance"
        PrefillField.GENDER -> "Genre"
    }

    @Test
    fun theSummaryNamesTheChosenFieldsInOrder() {
        assertEquals(
            "Prénom, nom, e-mail, téléphone",
            prefillSummary(DEFAULT_PREFILL_FIELDS, ::fieldName, "Aucun champ choisi"),
        )
        assertEquals(
            "Nom, genre",
            prefillSummary(setOf(PrefillField.GENDER, PrefillField.LAST_NAME), ::fieldName, "Aucun champ choisi"),
        )
    }

    @Test
    fun anEmptyChoiceHasItsOwnLine() {
        assertEquals("Aucun champ choisi", prefillSummary(emptySet(), ::fieldName, "Aucun champ choisi"))
    }
}
