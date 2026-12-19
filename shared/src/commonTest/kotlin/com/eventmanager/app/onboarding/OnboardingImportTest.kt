package com.eventmanager.app.onboarding

import com.eventmanager.app.portal.FakeGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val ORG = "org-a"
private const val PEOPLE = OnboardingPaths.PEOPLE
private const val CONFIG = OnboardingPaths.CONFIG
private const val SOURCE_KEY = "$CONFIG/${OnboardingPaths.SOURCE}"
private const val INTAKE_KEY = "$CONFIG/${OnboardingPaths.INTAKE}"
private const val FIELDS_KEY = "$CONFIG/${OnboardingPaths.FIELDS}"
private const val FORM_1 = "GOOGLE_FORMS|form-1"

/** The project has no kotlinx-coroutines-test: the service's suspend calls run under [runBlocking], as in the Part 1 tests. */
class OnboardingImportTest {
    private val names = OnboardingDefaultNames(
        columns = listOf("Nouveaux", "Contactés", "En cours", "Comptes", "Intégrés"),
        checks = listOf("Visite", "Formation"),
        firstName = "Prénom",
        lastName = "Nom",
        email = "E-mail",
        phone = "Téléphone",
    )

    private val questions = listOf(
        OnboardingQuestion("first", "Prénom"),
        OnboardingQuestion("email", "E-mail"),
        OnboardingQuestion("phone", "Téléphone"),
    )

    private val linkedFields = defaultFields(names).map {
        when (it.id) {
            "f_first" -> it.copy(sourceKey = "first")
            "f_email" -> it.copy(sourceKey = "email")
            "f_phone" -> it.copy(sourceKey = "phone")
            else -> it
        }
    }

    private fun service(gateway: FakeGateway): OnboardingService {
        var counter = 0
        return OnboardingService(ORG, gateway, clock = { 1000L }, newId = { "n${++counter}" }, actor = { "Leo" })
    }

    private fun response(id: String, at: Long = 100L, vararg answers: Pair<String, String>) =
        RawResponse(id, at, answers.toList())

    private fun batch(
        vararg responses: RawResponse,
        sourceId: String = "form-1",
        kind: OnboardingSourceKind = OnboardingSourceKind.GOOGLE_FORMS,
        cursor: String = "c2",
    ) = ImportBatch(kind, sourceId, "Inscriptions", questions, responses.toList(), cursor)

    private fun cardId(responseId: String, sourceId: String = "form-1") =
        responseDocId(OnboardingSourceKind.GOOGLE_FORMS, sourceId, responseId)

    /** Board, linked fields, linked form `form-1` and an intake with cursor `c1`. */
    private fun FakeGateway.seedLinked() {
        docs["$CONFIG/${OnboardingPaths.BOARD}"] = boardToMap(defaultBoard(names), 1L)
        docs[FIELDS_KEY] = fieldsToMap(linkedFields, 1L)
        docs[SOURCE_KEY] = formSourceToMap(
            OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions", questions),
            1L,
        )
        docs[INTAKE_KEY] = intakeToMap(OnboardingIntake(cursor = "c1", lastCheckAt = 5L, sourceKey = FORM_1), 1L)
    }

    private suspend fun FakeGateway.pushAll() {
        push(PEOPLE)
        push(CONFIG)
    }

    private fun FakeGateway.stored(id: String): OnboardingPerson? = docs["$PEOPLE/$id"]?.let { personFromMap(id, it) }

    private fun FakeGateway.peopleDocs() = docs.keys.filter { it.startsWith("$PEOPLE/") }

    private suspend fun started(gateway: FakeGateway): OnboardingService {
        val service = service(gateway)
        service.start()
        gateway.pushAll()
        return service
    }

    private val lea = response("r1", 100L, "first" to "Léa", "email" to "lea@a.ch", "phone" to "079 111")

    @Test
    fun aResponseBecomesOneCardHoweverOftenItIsImported() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)

        val first = service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false)
        assertEquals(ImportResult(1, 0, 0, 0), first)
        gateway.push(PEOPLE)
        val second = service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false)
        assertEquals(ImportResult(0, 0, 1, 0), second)
        assertEquals(listOf("$PEOPLE/${cardId("r1")}"), gateway.peopleDocs())
        val card = gateway.stored(cardId("r1"))!!
        assertEquals("Léa", card.fields["f_first"])
        assertEquals(OnboardingSourceKind.GOOGLE_FORMS, card.source.kind)
        assertEquals("c_new", card.columnId)
    }

    @Test
    fun aDeletedResponseNeverComesBack() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false)
        gateway.push(PEOPLE)
        assertTrue(service.delete(cardId("r1")))
        gateway.push(PEOPLE)

        val again = service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false)

        assertEquals(0, again.created)
        assertEquals(OnboardingStatus.DELETED.name, gateway.docs["$PEOPLE/${cardId("r1")}"]!!["status"])
    }

    @Test
    fun tombstonesCountAsKnown() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val gone = importedPerson(batch(lea), lea, linkedFields, "c_new", -1.0, 500L)
        gateway.docs["$PEOPLE/${gone.id}"] = tombstoneMap(gone, 600L)
        gateway.docs["$PEOPLE/other"] = personToMap(gone.copy(id = "other"))
        val service = started(gateway)

        assertEquals(setOf(gone.id, "other"), service.knownIds())
        assertEquals(listOf("other"), service.people.value.map { it.id })
        val writesBefore = gateway.writes.size
        assertEquals(ImportResult(0, 0, 1, 0), service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false))
        assertEquals(writesBefore, gateway.writes.size)
    }

    @Test
    fun twoDevicesImportingAtOnceMakeOneCard() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val one = service(gateway).apply { start() }
        gateway.pushAll()
        // FakeGateway keeps one listener per collection: the second device gets its own snapshot here.
        val two = service(gateway).apply { start() }
        gateway.pushAll()

        assertEquals(ImportResult(1, 0, 0, 0), one.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false))
        assertEquals(ImportResult(0, 0, 1, 0), two.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false))
        assertEquals(1, gateway.peopleDocs().size)
    }

    @Test
    fun newCardsLandOnTopOfArrivalNewestFirst() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val existing = importedPerson(batch(lea), lea, linkedFields, "c_new", -5.0, 500L).copy(id = "old")
        gateway.docs["$PEOPLE/old"] = personToMap(existing)
        val service = started(gateway)
        val older = response("r1", 100L, "first" to "Léa")
        val newer = response("r2", 200L, "first" to "Tom")

        // Given newest first on purpose: the service sorts them by arrival.
        val result = service.importBatch(batch(newer, older), ImportMode.NEW_ONLY, recordCheck = false)

        assertEquals(2, result.created)
        val olderOrder = gateway.stored(cardId("r1"))!!.order
        val newerOrder = gateway.stored(cardId("r2"))!!.order
        assertTrue(newerOrder < olderOrder)
        assertTrue(olderOrder < -5.0)
    }

    @Test
    fun theCardIsCreatedWithEveryKeyTheRulesAskFor() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)

        service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false)

        val (key, data) = gateway.payloads.single { it.first.startsWith("$PEOPLE/") }
        assertEquals("$PEOPLE/${cardId("r1")}", key)
        assertTrue(data.keys.containsAll(listOf("schema", "status", "columnId", "createdAt")))
        assertEquals(OnboardingStatus.ACTIVE.name, data["status"])
        assertEquals("c_new", data["columnId"])
    }

    @Test
    fun reimportUpdatesOnlyUneditedFields() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val base = importedPerson(batch(lea), lea, linkedFields, "c_new", -1.0, 500L)
        val card = base.copy(
            columnId = "c_contacted",
            edited = setOf("f_email"),
            fields = base.fields + ("f_email" to "fixed@a.ch"),
            note = "Rappeler",
            checks = mapOf("k_visit" to OnboardingMark(true, 600L, "Leo")),
        )
        gateway.docs["$PEOPLE/${card.id}"] = personToMap(card)
        val service = started(gateway)
        val changed = response("r1", 100L, "first" to "Léa", "email" to "new@a.ch", "phone" to "079 222")

        val result = service.importBatch(batch(changed), ImportMode.REIMPORT, recordCheck = false)

        assertEquals(ImportResult(0, 1, 0, 0), result)
        val stored = gateway.stored(card.id)!!
        assertEquals("079 222", stored.fields["f_phone"])
        assertEquals("fixed@a.ch", stored.fields["f_email"])
        assertEquals("Léa", stored.fields["f_first"])
        assertEquals("c_contacted", stored.columnId)
        assertEquals("Rappeler", stored.note)
        assertEquals(true, stored.checks["k_visit"]?.on)
        val data = gateway.payloads.last().second
        assertEquals(setOf("fields", "lastModified"), data.keys)
        assertEquals(mapOf("f_phone" to "079 222"), data["fields"])
    }

    @Test
    fun reimportEmptiesAnAnswerThatWasRemoved() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val card = importedPerson(batch(lea), lea, linkedFields, "c_new", -1.0, 500L)
        gateway.docs["$PEOPLE/${card.id}"] = personToMap(card)
        val service = started(gateway)
        val withoutPhone = response("r1", 100L, "first" to "Léa", "email" to "lea@a.ch")

        val result = service.importBatch(batch(withoutPhone), ImportMode.REIMPORT, recordCheck = false)

        assertEquals(1, result.updated)
        assertEquals(mapOf("f_phone" to ""), gateway.payloads.last().second["fields"])
        assertEquals("", gateway.stored(card.id)!!.fields["f_phone"].orEmpty())
    }

    @Test
    fun reimportWritesNothingWhenNothingChanged() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val card = importedPerson(batch(lea), lea, linkedFields, "c_new", -1.0, 500L)
        gateway.docs["$PEOPLE/${card.id}"] = personToMap(card)
        val service = started(gateway)

        val result = service.importBatch(batch(lea), ImportMode.REIMPORT, recordCheck = false)

        assertEquals(ImportResult(0, 0, 0, 0), result)
        assertTrue(gateway.writes.isEmpty())
    }

    /** Another device deleted the card after this one's snapshot: its answers are not written back into it. */
    @Test
    fun reimportLeavesACardDeletedMeanwhileAlone() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val card = importedPerson(batch(lea), lea, linkedFields, "c_new", -1.0, 500L)
        gateway.docs["$PEOPLE/${card.id}"] = personToMap(card)
        val other = response("r2", 150L, "first" to "Tom", "phone" to "079 1")
        val otherCard = importedPerson(batch(other), other, linkedFields, "c_new", -1.0, 500L)
        gateway.docs["$PEOPLE/${otherCard.id}"] = personToMap(otherCard)
        val service = started(gateway)
        assertEquals(2, service.people.value.size)
        // Deleted on the server, not yet in this device's snapshot; and a second card purged altogether.
        gateway.docs["$PEOPLE/${card.id}"] = tombstoneMap(card, 700L)
        gateway.docs.remove("$PEOPLE/${otherCard.id}")
        val changed = response("r1", 100L, "first" to "Léa", "email" to "new@a.ch", "phone" to "079 222")
        val changedOther = response("r2", 150L, "first" to "Tom", "phone" to "079 2")

        val result = service.importBatch(batch(changed, changedOther), ImportMode.REIMPORT, recordCheck = false)

        assertEquals(0, result.updated)
        assertEquals(0, result.failed)
        assertTrue(gateway.writes.none { it.endsWith(card.id) || it.endsWith(otherCard.id) }, gateway.writes.toString())
        assertEquals(OnboardingStatus.DELETED.name, gateway.docs["$PEOPLE/${card.id}"]!!["status"])
        assertNull(gateway.docs["$PEOPLE/${otherCard.id}"])
    }

    /** A card that cannot be read again from the server is not written: it counts as failed. */
    @Test
    fun reimportDoesNotWriteACardItCannotReadAgain() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val card = importedPerson(batch(lea), lea, linkedFields, "c_new", -1.0, 500L)
        gateway.docs["$PEOPLE/${card.id}"] = personToMap(card)
        val service = started(gateway)
        gateway.failServerReads = true
        val changed = response("r1", 100L, "first" to "Léa", "email" to "new@a.ch", "phone" to "079 222")

        val result = service.importBatch(batch(changed), ImportMode.REIMPORT, recordCheck = false)

        assertEquals(ImportResult(0, 0, 0, 1), result)
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun reimportCreatesWhatIsMissingAndSkipsTombstones() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val gone = response("r2", 150L, "first" to "Tom")
        val goneCard = importedPerson(batch(gone), gone, linkedFields, "c_new", -1.0, 500L)
        gateway.docs["$PEOPLE/${goneCard.id}"] = tombstoneMap(goneCard, 600L)
        val service = started(gateway)

        val result = service.importBatch(batch(lea, gone), ImportMode.REIMPORT, recordCheck = false)

        assertEquals(ImportResult(1, 0, 1, 0), result)
        assertNotNull(gateway.stored(cardId("r1")))
        assertEquals(OnboardingStatus.DELETED.name, gateway.docs["$PEOPLE/${goneCard.id}"]!!["status"])
    }

    @Test
    fun aCheckIsRecordedWithTheNewCursor() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)

        service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = true)

        val intake = intakeFromMap(gateway.docs[INTAKE_KEY]!!)!!
        assertEquals(OnboardingIntake("c2", 1000L, OnboardingCheckBy.DEVICE, 1, "", FORM_1), intake)
    }

    /**
     * A write refused on this device (offline, update lock, a moment's error) is this device's problem: the shared
     * intake is left as it was, cursor included, so the next check reads the same responses again and the other
     * devices keep the last good state.
     */
    @Test
    fun aFailedWriteLeavesTheIntakeAsItWas() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        gateway.deniedPaths += "$PEOPLE/${cardId("r1")}"
        val service = started(gateway)
        val before = gateway.docs[INTAKE_KEY]

        val result = service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = true)

        assertEquals(1, result.failed)
        assertEquals(before, gateway.docs[INTAKE_KEY])
        assertEquals("c1", intakeFromMap(gateway.docs[INTAKE_KEY]!!)!!.cursor)
    }

    @Test
    fun aCheckFailureKeepsTheCursorAndCleansTheCode() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)

        assertTrue(service.recordCheckFailure("HTTP_403 forbidden"))

        val intake = intakeFromMap(gateway.docs[INTAKE_KEY]!!)!!
        assertEquals("c1", intake.cursor)
        assertEquals("HTTP_403", intake.lastErrorCode)
        assertEquals(1000L, intake.lastCheckAt)
        assertEquals(0, intake.lastCheckCount)
        assertEquals(OnboardingCheckBy.DEVICE, intake.lastCheckBy)
    }

    @Test
    fun aBatchOfAnotherFormIsIgnored() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)

        val result = service.importBatch(batch(lea, sourceId = "form-2"), ImportMode.NEW_ONLY, recordCheck = true)

        assertEquals(ImportResult(0, 0, 0, 0), result)
        assertTrue(gateway.writes.isEmpty())
        val sheets = batch(lea, kind = OnboardingSourceKind.GOOGLE_SHEETS)
        assertEquals(ImportResult(0, 0, 0, 0), service.importBatch(sheets, ImportMode.REIMPORT, recordCheck = true))
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun aBatchReadBeforeAnotherFormWasLinkedIsIgnored() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        val oldRead = batch(lea)

        // The new form is linked on this device; its snapshot has not come back yet.
        assertTrue(service.linkSource(batch(sourceId = "form-2")))
        val writesBefore = gateway.writes.size
        val result = service.importBatch(oldRead, ImportMode.NEW_ONLY, recordCheck = true)

        assertEquals(ImportResult(0, 0, 0, 0), result)
        assertEquals(writesBefore, gateway.writes.size)
    }

    @Test
    fun aCsvBatchIsNotComparedWithTheLinkedForm() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        val csv = batch(lea, kind = OnboardingSourceKind.CSV, sourceId = "")

        assertEquals(1, service.importBatch(csv, ImportMode.NEW_ONLY, recordCheck = false).created)
        assertNotNull(gateway.stored(responseDocId(OnboardingSourceKind.CSV, "", "r1")))
    }

    @Test
    fun nothingIsImportedBeforeTheBoardIsLoaded() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = service(gateway)
        assertEquals(ImportResult(0, 0, 0, 0), service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = true))
        service.start()
        gateway.push(PEOPLE)
        assertEquals(ImportResult(0, 0, 0, 0), service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = true))
        assertFalse(service.recordCheckFailure("X"))
        gateway.push(CONFIG)
        service.stop()
        assertEquals(ImportResult(0, 0, 0, 0), service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = true))
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun theConfigFlowsFollowTheListenerAndStopResetsThem() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        gateway.docs["$CONFIG/${OnboardingPaths.SERVER}"] =
            mapOf("schema" to 1L, "lastModified" to 1L, "runAt" to 900L, "account" to "srv@x", "hook" to true)
        val service = started(gateway)

        assertEquals("form-1", service.source.value?.sourceId)
        assertEquals("c1", service.intake.value?.cursor)
        assertEquals(OnboardingServerInfo(900L, "srv@x", true), service.server.value)
        service.stop()
        assertNull(service.source.value)
        assertNull(service.intake.value)
        assertNull(service.server.value)
        assertTrue(service.knownIds().isEmpty())
    }

    @Test
    fun linkingWritesFieldsThenSourceAndForgetsTheCursor() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        val newQuestions = listOf(OnboardingQuestion("mail", "Adresse e-mail"), OnboardingQuestion("why", "Pourquoi nous ?"))
        val link = ImportBatch(OnboardingSourceKind.GOOGLE_SHEETS, "sheet:0", "Réponses", newQuestions, listOf(lea), "x", timestamped = false)

        assertTrue(service.linkSource(link))

        assertEquals(listOf(FIELDS_KEY, SOURCE_KEY, INTAKE_KEY), gateway.writes)
        val fields = fieldsFromMap(gateway.docs[FIELDS_KEY]!!)!!
        assertEquals("", fields.single { it.id == "f_first" }.sourceKey)
        assertEquals("", fields.single { it.id == "f_phone" }.sourceKey)
        assertEquals("mail", fields.single { it.id == "f_email" }.sourceKey)
        assertTrue(fields.none { it.id == questionFieldId("mail") })
        assertEquals("why", fields.single { it.id == questionFieldId("why") }.sourceKey)
        assertEquals(
            OnboardingFormSource(OnboardingSourceKind.GOOGLE_SHEETS, "sheet:0", "Réponses", newQuestions, timestamped = false),
            formSourceFromMap(gateway.docs[SOURCE_KEY]!!),
        )
        val intake = intakeFromMap(gateway.docs[INTAKE_KEY]!!)!!
        assertEquals("", intake.cursor)
        assertEquals("", intake.lastErrorCode)
        assertTrue(gateway.peopleDocs().isEmpty())
    }

    @Test
    fun theSourceIsNotWrittenWhenTheFieldsCannotBeSaved() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        gateway.deniedPaths += FIELDS_KEY
        val service = started(gateway)

        assertFalse(service.linkSource(batch(sourceId = "form-2")))
        assertEquals("form-1", formSourceFromMap(gateway.docs[SOURCE_KEY]!!)!!.sourceId)
        assertTrue(gateway.writes.isEmpty())
    }

    private val otherForm = ImportBatch(
        OnboardingSourceKind.GOOGLE_FORMS,
        "form-2",
        "Autre",
        listOf(OnboardingQuestion("size", "Taille de t-shirt")),
        emptyList(),
        "",
    )

    @Test
    fun aRefusedSourceWriteLeavesTheFieldsAsTheyWere() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        gateway.deniedPaths += SOURCE_KEY
        val service = started(gateway)

        assertFalse(service.linkSource(otherForm))
        // The fields were detached for form-2, then put back: form-1 keeps its question keys.
        assertEquals(linkedFields, fieldsFromMap(gateway.docs[FIELDS_KEY]!!))
        assertEquals("form-1", formSourceFromMap(gateway.docs[SOURCE_KEY]!!)!!.sourceId)
        assertEquals(1, service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false).created)
    }

    @Test
    fun aRefusedSourceWriteLeavesNoFieldsDocumentWhereThereWasNone() = runBlocking<Unit> {
        val gateway = FakeGateway().apply {
            seedLinked()
            docs.remove(FIELDS_KEY)
        }
        gateway.deniedPaths += SOURCE_KEY
        val service = started(gateway)
        service.ensureDefaults(names)

        assertFalse(service.linkSource(otherForm))
        assertFalse(FIELDS_KEY in gateway.docs)
    }

    @Test
    fun aCallerCancelledDuringTheSourceWriteLeavesTheNewFormWhole() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        val job = launch { service.linkSource(otherForm) }
        gateway.afterWrite = { key -> if (key == SOURCE_KEY) job.cancel() }
        job.join()
        gateway.afterWrite = null

        // Never the new form with the old form's fields: the whole link went through.
        assertEquals("form-2", formSourceFromMap(gateway.docs[SOURCE_KEY]!!)!!.sourceId)
        assertTrue(fieldsFromMap(gateway.docs[FIELDS_KEY]!!)!!.any { it.sourceKey == "size" })
        assertEquals("GOOGLE_FORMS|form-2", intakeFromMap(gateway.docs[INTAKE_KEY]!!)!!.sourceKey)
    }

    @Test
    fun aRefusedRestoreHasItsOwnAnswer() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        gateway.deniedPaths += SOURCE_KEY
        val service = started(gateway)
        gateway.afterWrite = { key -> if (key == FIELDS_KEY) gateway.deniedPaths += FIELDS_KEY }
        assertEquals(LinkWrite.FIELDS_UNSURE, service.linkSourceWrite(otherForm))
        gateway.afterWrite = null
        gateway.deniedPaths -= FIELDS_KEY
        assertEquals(LinkWrite.REFUSED, service.linkSourceWrite(otherForm))
    }

    @Test
    fun linkingIsRefusedWhileTheFieldsAreLocked() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        gateway.docs[FIELDS_KEY] = mapOf("schema" to 99L, "lastModified" to 1L)
        val service = started(gateway)
        assertTrue(service.fieldsLocked.value)

        assertFalse(service.linkSource(batch(sourceId = "form-2")))
        assertFalse(service.unlinkSource())
        assertTrue(gateway.writes.isEmpty())
        assertTrue(gateway.deleted.isEmpty())
    }

    @Test
    fun unlinkingTurnsEveryFieldIntoAManualOne() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        gateway.docs["${OnboardingPaths.PRIVATE}/${OnboardingPaths.WEBHOOK}"] = mapOf("schema" to 1L)
        val service = started(gateway)

        assertTrue(service.unlinkSource())

        val fields = fieldsFromMap(gateway.docs[FIELDS_KEY]!!)!!
        assertEquals(linkedFields.map { it.id }, fields.map { it.id })
        assertTrue(fields.all { it.sourceKey.isEmpty() })
        assertNull(gateway.docs[SOURCE_KEY])
        assertTrue(SOURCE_KEY in gateway.deleted)
        assertTrue("${OnboardingPaths.PRIVATE}/${OnboardingPaths.WEBHOOK}" in gateway.deleted)
    }

    private fun FakeGateway.linkElsewhere(sourceId: String) {
        docs[SOURCE_KEY] = formSourceToMap(
            OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, sourceId, "Autre", questions),
            1L,
        )
    }

    @Test
    fun anUnlinkWhoseSnapshotCameFirstDoesNotBlockTheNextForm() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        // The local snapshot without a source fires before unlinkSource returns.
        gateway.afterWrite = { key -> if (key == SOURCE_KEY) gateway.push(CONFIG) }
        assertTrue(service.unlinkSource())
        gateway.afterWrite = null

        // Another admin links form-3 on their device.
        gateway.linkElsewhere("form-3")
        gateway.push(CONFIG)

        assertEquals(1, service.importBatch(batch(lea, sourceId = "form-3"), ImportMode.NEW_ONLY, recordCheck = false).created)
    }

    @Test
    fun aLinkThatFailedHalfwayFollowsTheNextFormLinkedElsewhere() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        gateway.deniedPaths += INTAKE_KEY
        val service = started(gateway)
        gateway.afterWrite = { key -> if (key == SOURCE_KEY) gateway.push(CONFIG) }
        assertFalse(service.linkSource(batch(sourceId = "form-2")))
        gateway.afterWrite = null

        gateway.linkElsewhere("form-3")
        gateway.push(CONFIG)

        assertEquals(ImportResult(0, 0, 0, 0), service.importBatch(batch(lea, sourceId = "form-2"), ImportMode.NEW_ONLY, recordCheck = false))
        assertEquals(1, service.importBatch(batch(lea, sourceId = "form-3"), ImportMode.NEW_ONLY, recordCheck = false).created)
    }

    @Test
    fun aCheckOfTheOldFormFinishingDuringTheLinkIsIgnored() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        var during: ImportResult? = null
        // The old form's check completes while the link waits on its first write.
        gateway.afterWrite = { key ->
            if (key == FIELDS_KEY && during == null) during = service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = true)
        }

        assertTrue(service.linkSource(batch(sourceId = "form-2")))

        assertEquals(ImportResult(0, 0, 0, 0), during)
        assertEquals(listOf(FIELDS_KEY, SOURCE_KEY, INTAKE_KEY), gateway.writes)
        val intake = intakeFromMap(gateway.docs[INTAKE_KEY]!!)!!
        assertEquals("", intake.cursor)
        assertEquals("GOOGLE_FORMS|form-2", intake.sourceKey)
    }

    @Test
    fun aCursorOfTheOldFormIsNotUsableOnceAnotherIsLinked() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        assertEquals("c1", usableCursor(service.intake.value, service.source.value))

        // form-2 linked elsewhere; its intake reset never arrived.
        gateway.linkElsewhere("form-2")
        gateway.push(CONFIG)

        assertEquals("c1", service.intake.value?.cursor)
        assertEquals("", usableCursor(service.intake.value, service.source.value))
    }

    @Test
    fun aRecordedCheckMarksItsCursorWithTheForm() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        gateway.docs[INTAKE_KEY] = intakeToMap(OnboardingIntake(cursor = "c1"), 1L)
        val service = started(gateway)
        assertEquals("", usableCursor(service.intake.value, service.source.value))

        service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = true)
        gateway.push(CONFIG)
        assertEquals("c2", usableCursor(service.intake.value, service.source.value))

        assertTrue(service.recordCheckFailure("HTTP_500"))
        gateway.push(CONFIG)
        assertEquals(FORM_1, service.intake.value?.sourceKey)
    }

    @Test
    fun aCancelledLinkLeavesTheOldFormImporting() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        // The settings dialog is dismissed while the link waits on its fields write.
        gateway.afterWrite = { key -> if (key == FIELDS_KEY) throw CancellationException("dismissed") }
        assertFailsWith<CancellationException> { service.linkSource(batch(sourceId = "form-2")) }
        assertFailsWith<CancellationException> { service.unlinkSource() }
        gateway.afterWrite = null
        gateway.push(CONFIG)

        assertEquals("form-1", service.source.value?.sourceId)
        assertEquals(1, service.importBatch(batch(lea), ImportMode.NEW_ONLY, recordCheck = false).created)
    }

    @Test
    fun twoLinksBackToBackEndWithTheSecondForm() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        val gate = CompletableDeferred<Unit>()
        var firstFieldsWrite = true
        gateway.afterWrite = { key ->
            if (key == FIELDS_KEY && firstFieldsWrite) {
                firstFieldsWrite = false
                gate.await()
            }
        }
        val third = ImportBatch(
            OnboardingSourceKind.GOOGLE_FORMS, "form-3", "Bénévoles",
            listOf(OnboardingQuestion("why", "Pourquoi nous ?")), emptyList(), "",
        )

        val first = async { service.linkSource(batch(sourceId = "form-2")) }
        yield()
        val second = async { service.linkSource(third) }
        yield()
        gate.complete(Unit)

        assertTrue(first.await())
        assertTrue(second.await())
        assertEquals("form-3", formSourceFromMap(gateway.docs[SOURCE_KEY]!!)!!.sourceId)
        assertEquals("GOOGLE_FORMS|form-3", intakeFromMap(gateway.docs[INTAKE_KEY]!!)!!.sourceKey)
        val fields = fieldsFromMap(gateway.docs[FIELDS_KEY]!!)!!
        assertEquals(setOf("why"), fields.map { it.sourceKey }.filter { it.isNotEmpty() }.toSet())
    }

    private fun csvBatch(vararg rows: List<String>) =
        tableBatch(OnboardingSourceKind.CSV, "", "inscrits.csv", rows.toList(), java.time.ZoneOffset.UTC)!!

    private val csvRows = arrayOf(
        listOf("Prénom", "E-mail", "Allergies"),
        listOf("Léa", "lea@a.ch", "noix"),
        listOf("Tom", "tom@a.ch", ""),
    )

    @Test
    fun aCsvImportedTwiceAddsNobody() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)

        val first = service.importCsv(csvBatch(*csvRows))
        assertEquals(ImportResult(2, 0, 0, 0), first)
        gateway.pushAll()
        val second = service.importCsv(csvBatch(*csvRows))
        assertEquals(ImportResult(0, 0, 2, 0), second)
        assertEquals(2, gateway.peopleDocs().size)

        val lea = gateway.stored(responseDocId(OnboardingSourceKind.CSV, "", rowHash(csvRows[1])))!!
        assertEquals("Léa", lea.fields["f_first"])
        assertEquals("lea@a.ch", lea.fields["f_email"])
        assertEquals("noix", lea.fields[questionFieldId("Allergies")])
        assertEquals(OnboardingSourceKind.CSV, lea.source.kind)
        val stored = fieldsFromMap(gateway.docs[FIELDS_KEY]!!)!!
        assertTrue(stored.any { it.id == questionFieldId("Allergies") })
    }

    @Test
    fun aCsvDoesNotTouchTheLinkedFormNorItsCursor() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        val source = gateway.docs[SOURCE_KEY]
        val intake = gateway.docs[INTAKE_KEY]

        assertEquals(ImportResult(2, 0, 0, 0), service.importCsv(csvBatch(*csvRows)))

        assertEquals(source, gateway.docs[SOURCE_KEY])
        assertEquals(intake, gateway.docs[INTAKE_KEY])
    }

    @Test
    fun aCsvWhoseFieldsCannotBeSavedImportsNothing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        gateway.docs[FIELDS_KEY] = mapOf("schema" to 99L)
        gateway.push(CONFIG)

        assertNull(service.importCsv(csvBatch(*csvRows)))
        assertEquals(emptyList(), gateway.peopleDocs())
    }

    @Test
    fun aCsvBeforeTheBoardHasLoadedDoesNothing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = service(gateway)
        val before = gateway.docs[FIELDS_KEY]

        assertEquals(ImportResult(0, 0, 0, 0), service.importCsv(csvBatch(*csvRows)))
        service.start()
        assertEquals(ImportResult(0, 0, 0, 0), service.importCsv(csvBatch(*csvRows)))
        assertEquals(before, gateway.docs[FIELDS_KEY])
        assertEquals(emptyList(), gateway.peopleDocs())
    }

    @Test
    fun correctingOneCellOfARowAddsExactlyOneCard() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        service.importCsv(csvBatch(*csvRows))
        gateway.pushAll()
        val corrected = arrayOf(csvRows[0], listOf("Léa", "lea@a.ch", "arachides"), csvRows[2])

        assertEquals(ImportResult(1, 0, 1, 0), service.importCsv(csvBatch(*corrected)))
        assertEquals(3, gateway.peopleDocs().size)
    }

    private val minuteRows = arrayOf(
        listOf("Horodateur", "Prénom"),
        listOf("12/12/2026 14:02", "Léa"),
    )

    @Test
    fun theSameMinuteTimestampedFileTwiceCreatesNothing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        assertEquals(ImportResult(1, 0, 0, 0), service.importCsv(csvBatch(*minuteRows)))
        gateway.pushAll()
        assertEquals(ImportResult(0, 0, 1, 0), service.importCsv(csvBatch(*minuteRows)))
        assertEquals(1, gateway.peopleDocs().size)
    }

    @Test
    fun twoFilesWithTheSameMinuteAndDifferentPeopleMakeTwoCards() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        service.importCsv(csvBatch(*minuteRows))
        gateway.pushAll()
        val other = arrayOf(minuteRows[0], listOf("12/12/2026 14:02", "Tom"))

        assertEquals(ImportResult(1, 0, 0, 0), service.importCsv(csvBatch(*other)))
        assertEquals(2, gateway.peopleDocs().size)
    }

    // The reception link (Task 12)

    private val hookPath = "${OnboardingPaths.PRIVATE}/${OnboardingPaths.WEBHOOK}"
    private val token = "Tok3n".padEnd(32, 'x')
    private val token2 = "Other".padEnd(32, 'y')

    private fun FakeGateway.seedBoardOnly() {
        docs["$CONFIG/${OnboardingPaths.BOARD}"] = boardToMap(defaultBoard(names), 1L)
    }

    private fun FakeGateway.seedHook(questions: List<OnboardingQuestion>, fields: List<OnboardingField>) {
        seedBoardOnly()
        docs[FIELDS_KEY] = fieldsToMap(fields, 1L)
        docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.WEBHOOK, "hook", "", questions), 1L)
        docs[hookPath] = mapOf("schema" to 1L, "lastModified" to 1L, "token" to token, "createdAt" to 1L)
    }

    private fun FakeGateway.source(): OnboardingFormSource? = docs[SOURCE_KEY]?.let(::formSourceFromMap)

    private fun FakeGateway.fields(): List<OnboardingField>? = docs[FIELDS_KEY]?.let(::fieldsFromMap)

    @Test
    fun creatingTheLinkStoresATokenAndLinksIt() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedBoardOnly() }
        val service = started(gateway)
        service.ensureDefaults(names)

        assertTrue(service.createWebhook(token))

        val stored = gateway.docs.getValue(hookPath)
        assertEquals(token, stored["token"])
        assertEquals(1L, stored["schema"])
        assertTrue(stored.containsKey("createdAt") && stored.containsKey("lastModified"))
        assertEquals(OnboardingFormSource(OnboardingSourceKind.WEBHOOK, "hook", "", emptyList()), gateway.source())
        assertEquals("WEBHOOK|hook", intakeFromMap(gateway.docs.getValue(INTAKE_KEY))!!.sourceKey)
        // The server answers every delivery with an error while no fields document exists: the link writes the defaults.
        assertEquals(defaultFields(names), gateway.fields())
        // The token is written first: a link without a token never exists.
        assertTrue(gateway.writes.indexOf(hookPath) < gateway.writes.indexOf(SOURCE_KEY))
        gateway.push(CONFIG)
        assertEquals(token, service.webhookToken())
    }

    @Test
    fun theLinkIsNotCreatedBeforeTheDefaultFieldsAreKnown() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedBoardOnly() }
        val service = started(gateway)

        assertFalse(service.createWebhook(token))
        assertTrue(gateway.writes.isEmpty())
        assertFalse(service.createWebhook("short"))
    }

    @Test
    fun aNewLinkKeepsTheQuestions() = runBlocking<Unit> {
        val received = listOf(OnboardingQuestion("question_a", "Prénom"), OnboardingQuestion("question_b", "Ville"))
        val fields = fieldsForSource(defaultFields(names), received, detachMissing = true)
        val gateway = FakeGateway().apply { seedHook(received, fields) }
        val service = started(gateway)
        service.ensureDefaults(names)
        val sourceBefore = gateway.docs.getValue(SOURCE_KEY)

        assertTrue(service.createWebhook(token2))

        assertEquals(token2, gateway.docs.getValue(hookPath)["token"])
        assertEquals(sourceBefore, gateway.docs.getValue(SOURCE_KEY))
        assertEquals(fields, gateway.fields())
        assertEquals(listOf(hookPath), gateway.writes)
    }

    @Test
    fun aNewLinkWritesTheFieldsWhenNoneAreStored() = runBlocking<Unit> {
        val gateway = FakeGateway().apply {
            seedBoardOnly()
            docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.WEBHOOK, "hook", "", emptyList()), 1L)
        }
        val service = started(gateway)
        service.ensureDefaults(names)

        assertTrue(service.createWebhook(token2))

        assertEquals(defaultFields(names), gateway.fields())
    }

    @Test
    fun aRefusedTokenLinksNothing() = runBlocking<Unit> {
        val gateway = FakeGateway().apply {
            seedLinked()
            deniedPaths += hookPath
        }
        val service = started(gateway)
        service.ensureDefaults(names)
        val before = gateway.docs.toMap()

        assertFalse(service.createWebhook(token))

        assertEquals(before, gateway.docs.toMap())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun aTokenThatCannotBeReadIsNull() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedHook(emptyList(), defaultFields(names)) }
        val service = started(gateway)
        assertEquals(token, service.webhookToken())
        gateway.docs[hookPath] = mapOf("schema" to 1L, "token" to "short")
        assertNull(service.webhookToken())
        gateway.deniedReads += hookPath
        assertNull(service.webhookToken())
        gateway.deniedReads.clear()
        gateway.docs.remove(hookPath)
        assertNull(service.webhookToken())
    }

    @Test
    fun newQuestionsBecomeFieldsWithoutDetachingTheOthers() = runBlocking<Unit> {
        // Linked with Prénom adopted; then the form gains "Ville" and a check stored its answer under its question id.
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        service.ensureDefaults(names)
        val withVille = questions + OnboardingQuestion("ville", "Ville\u202E")
        gateway.docs[SOURCE_KEY] = formSourceToMap(
            OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions", withVille),
            2L,
        )
        gateway.push(CONFIG)

        assertTrue(service.syncFieldsWithSource())

        val fields = gateway.fields()!!
        assertEquals(linkedFields, fields.take(linkedFields.size))
        val ville = fields.last()
        assertEquals(questionFieldId("ville"), ville.id)
        assertEquals("Ville", ville.label)
        assertEquals("ville", ville.sourceKey)
        // Nothing to do the second time.
        gateway.push(CONFIG)
        val writes = gateway.writes.size
        assertTrue(service.syncFieldsWithSource())
        assertEquals(writes, gateway.writes.size)
    }

    @Test
    fun aSyncNeverAdoptsAFreeDefaultField() = runBlocking<Unit> {
        // "Nom" was not in the form when it was linked: the default "Nom" field is free. A check then stored the
        // answers to the new question "Nom" under its own question id: adopting f_last would hide them.
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        service.ensureDefaults(names)
        val withNom = questions + OnboardingQuestion("nom", "Nom")
        gateway.docs[SOURCE_KEY] = formSourceToMap(
            OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions", withNom),
            2L,
        )
        gateway.push(CONFIG)
        val stored = importedPerson(batch(), response("r9", 1L, "nom" to "Martin"), linkedFields, "c_new", -1.0, 1L)
        assertEquals("Martin", stored.fields[questionFieldId("nom")])

        assertTrue(service.syncFieldsWithSource())

        val fields = gateway.fields()!!
        assertEquals("", fields.first { it.id == "f_last" }.sourceKey)
        val nom = fields.first { it.sourceKey == "nom" }
        assertEquals(questionFieldId("nom"), nom.id)
        // f_last keeps LAST_NAME: the new field does not take it.
        assertEquals(OnboardingTarget.CUSTOM, nom.target)
    }

    @Test
    fun aSyncWaitsForTheDefaultFields() = runBlocking<Unit> {
        val gateway = FakeGateway().apply {
            seedBoardOnly()
            docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "", questions), 1L)
        }
        val service = started(gateway)

        assertFalse(service.syncFieldsWithSource())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun aCheckAddsTheFormsNewQuestionsToTheSource() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        val newer = ImportBatch(
            OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions",
            listOf(OnboardingQuestion("first", "Ton prénom"), OnboardingQuestion("ville", "Ville")) + questions,
            emptyList(), "",
        )

        assertTrue(service.addNewQuestions(newer))

        assertEquals(questions + OnboardingQuestion("ville", "Ville"), gateway.source()!!.questions)
        // Another form's batch adds nothing.
        gateway.push(CONFIG)
        val writes = gateway.writes.size
        assertFalse(service.addNewQuestions(newer.copy(sourceId = "form-2", questions = listOf(OnboardingQuestion("z", "Z")))))
        assertEquals(writes, gateway.writes.size)
        // Nothing new: nothing written.
        assertTrue(service.addNewQuestions(newer))
        assertEquals(writes, gateway.writes.size)
    }

    @Test
    fun receivedFieldsWithoutAnswersAreRemovedWithTheirQuestions() = runBlocking<Unit> {
        val received = listOf(
            OnboardingQuestion("question_a", "Prénom"),
            OnboardingQuestion("spam1", "Spam 1"),
            OnboardingQuestion("ville", "Ville"),
        )
        val fields = fieldsForSource(defaultFields(names), received, detachMissing = true) +
            OnboardingField("f_manual", "Taille", OnboardingTarget.CUSTOM, false, true, "")
        val gateway = FakeGateway().apply { seedHook(received, fields) }
        val card = importedPerson(
            ImportBatch(OnboardingSourceKind.WEBHOOK, "hook", "", received, emptyList(), ""),
            RawResponse("x1", 1L, listOf("question_a" to "Léa", "ville" to "Bulle")),
            fields, "c_new", -1.0, 1L,
        )
        gateway.docs["$PEOPLE/${card.id}"] = personToMap(card)
        val service = started(gateway)

        assertEquals(1, service.removeUnusedReceivedFields())

        assertEquals(fields.filter { it.sourceKey != "spam1" }, gateway.fields())
        assertEquals(received.filter { it.key != "spam1" }, gateway.source()!!.questions)
    }

    @Test
    fun forgettingTheQuestionsKeepsTheFieldsThatHoldAnswers() = runBlocking<Unit> {
        val received = listOf(OnboardingQuestion("question_a", "Prénom"), OnboardingQuestion("spam1", "Spam 1"))
        val fields = fieldsForSource(defaultFields(names), received, detachMissing = true)
        val gateway = FakeGateway().apply { seedHook(received, fields) }
        val service = started(gateway)

        assertTrue(service.forgetWebhookQuestions())

        assertEquals(emptyList(), gateway.source()!!.questions)
        // f_first (adopted, a default field) stays linked; the junk field without an answer is gone.
        assertEquals(fields.filter { it.sourceKey != "spam1" }, gateway.fields())
    }

    @Test
    fun forgettingIsOnlyForTheReceptionLink() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        assertFalse(service.forgetWebhookQuestions())
        assertNull(service.removeUnusedReceivedFields())
        assertTrue(gateway.writes.isEmpty())
    }

    // Fix round 1

    @Test
    fun aSyncLeavesTheReceptionLinkToTheServer() = runBlocking<Unit> {
        // The hook wrote the questions, then (another transaction) the fields with Prénom adopted. A device sees the
        // questions first: writing its stale fields without adoption would make Prénom a question field for good.
        val received = listOf(OnboardingQuestion("question_a", "Prénom"), OnboardingQuestion("ville", "Ville"))
        val gateway = FakeGateway().apply { seedHook(emptyList(), defaultFields(names)) }
        val service = started(gateway)
        service.ensureDefaults(names)
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.WEBHOOK, "hook", "", received), 2L)
        gateway.push(CONFIG)

        assertFalse(fieldsNeedSync(service.fields.value, service.source.value))
        assertFalse(service.syncFieldsWithSource())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun aSyncStartsFromTheServersFieldsNotFromTheSnapshot() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        service.ensureDefaults(names)
        val withVille = questions + OnboardingQuestion("ville", "Ville")
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions", withVille), 2L)
        gateway.push(CONFIG)
        // Another device added a field the listener has not shown here yet.
        val taille = OnboardingField("f_taille", "Taille", OnboardingTarget.CUSTOM, false, true, "")
        gateway.docs[FIELDS_KEY] = fieldsToMap(linkedFields + taille, 2L)

        assertTrue(service.syncFieldsWithSource())

        val fields = gateway.fields()!!
        assertEquals(linkedFields + taille, fields.take(linkedFields.size + 1))
        assertEquals("ville", fields.last().sourceKey)
    }

    @Test
    fun aSyncWritesNothingWhenTheServerCannotBeRead() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        service.ensureDefaults(names)
        val withVille = questions + OnboardingQuestion("ville", "Ville")
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions", withVille), 2L)
        gateway.push(CONFIG)
        gateway.failServerReads = true

        assertFalse(service.syncFieldsWithSource())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun aSyncIsDroppedWhenAnotherFormWasLinkedMeanwhile() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        service.ensureDefaults(names)
        val withVille = questions + OnboardingQuestion("ville", "Ville")
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions", withVille), 2L)
        gateway.push(CONFIG)
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-2", "Autre", questions), 3L)

        assertFalse(service.syncFieldsWithSource())
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun newQuestionsAreNotWrittenOverAnotherForm() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        // Another device linked form-2; this device's listener still shows form-1.
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-2", "Autre", questions), 2L)
        val before = gateway.docs[SOURCE_KEY]
        val newer = ImportBatch(
            OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions",
            questions + OnboardingQuestion("ville", "Ville"), emptyList(), "",
        )

        assertFalse(service.addNewQuestions(newer))

        assertEquals(before, gateway.docs[SOURCE_KEY])
        assertTrue(gateway.writes.isEmpty())
    }

    @Test
    fun newQuestionsAreAddedToTheServersList() = runBlocking<Unit> {
        val gateway = FakeGateway().apply { seedLinked() }
        val service = started(gateway)
        // Another device already added "age"; the listener here has not shown it.
        val withAge = questions + OnboardingQuestion("age", "Âge")
        gateway.docs[SOURCE_KEY] = formSourceToMap(OnboardingFormSource(OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions", withAge), 2L)
        val newer = ImportBatch(
            OnboardingSourceKind.GOOGLE_FORMS, "form-1", "Inscriptions",
            questions + OnboardingQuestion("ville", "Ville"), emptyList(), "",
        )

        assertTrue(service.addNewQuestions(newer))

        assertEquals(withAge + OnboardingQuestion("ville", "Ville"), gateway.source()!!.questions)
    }
}
