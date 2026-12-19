package com.eventmanager.app.onboarding

import com.eventmanager.app.onboarding.google.formsBatch
import com.eventmanager.app.onboarding.google.parseFormsForm
import com.eventmanager.app.onboarding.google.parseFormsResponses
import com.eventmanager.app.onboarding.google.sheetZone
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.long
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Runs the cases of webform/functions/test/onboarding-cases.json, shared with the server tests. */
class SharedOnboardingCasesTest {
    private fun casesFile(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "webform/functions/test/onboarding-cases.json")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("onboarding-cases.json not found above ${File("").absolutePath}")
    }

    private fun cases(name: String): List<JsonElement> {
        val list = Json.parseToJsonElement(casesFile().readText()).jsonObject.getValue(name).jsonArray
        assertTrue(list.isNotEmpty())
        return list
    }

    private fun JsonElement.str(key: String): String = jsonObject.getValue(key).jsonPrimitive.content

    @Test
    fun docIdsMatchTheSharedCases() {
        cases("docIds").forEach {
            val kind = OnboardingSourceKind.valueOf(it.str("kind"))
            assertEquals(it.str("id"), responseDocId(kind, it.str("sourceId"), it.str("responseId")))
        }
    }

    @Test
    fun rowHashesMatch() {
        cases("rowHashes").forEach {
            val cells = it.jsonObject.getValue("cells").jsonArray.map { c -> c.jsonPrimitive.content }
            assertEquals(it.str("hash"), rowHash(cells))
        }
    }

    @Test
    fun fieldIdsMatch() {
        cases("fieldIds").forEach { assertEquals(it.str("id"), questionFieldId(it.str("key"))) }
    }

    @Test
    fun timestampsMatch() {
        cases("timestamps").forEach {
            assertEquals(it.jsonObject.getValue("is").jsonPrimitive.boolean, isTimestamp(it.str("text")), it.str("text"))
        }
    }

    @Test
    fun tablesMatch() {
        cases("tables").forEachIndexed { i, it ->
            val rows = it.jsonObject.getValue("rows").jsonArray.map { r -> r.jsonArray.map { c -> c.jsonPrimitive.content } }
            val ids = it.jsonObject.getValue("ids").jsonArray.map { c -> c.jsonPrimitive.content }
            assertEquals(ids, tableResponseIds(rows), "table $i")
            assertEquals(it.jsonObject.getValue("timestamped").jsonPrimitive.boolean, tableIsTimestamped(rows), "table $i")
        }
    }

    @Test
    fun sheetIdsMatch() {
        cases("sheetIds").forEach {
            val o = it.jsonObject
            val rows = o.getValue("rows").jsonArray.map { r -> r.jsonArray.map { c -> c.jsonPrimitive.content } }
            val serials = o.getValue("serials").jsonArray.map { c -> if (c is JsonNull) null else c.jsonPrimitive.content }
            val ids = o.getValue("ids").jsonArray.map { c -> c.jsonPrimitive.content }
            assertEquals(ids, sheetResponseIds(rows, serials), it.str("note"))
        }
    }

    @Test
    fun errorCodesMatch() {
        cases("errorCodes").forEach { assertEquals(it.str("code"), cleanErrorCode(it.str("raw"))) }
    }

    private fun fieldsOf(case: JsonElement): List<OnboardingField> =
        case.jsonObject.getValue("fields").jsonArray.map {
            OnboardingField(
                it.str("id"), it.str("id"), OnboardingTarget.CUSTOM, false,
                it.jsonObject.getValue("active").jsonPrimitive.boolean, it.str("sourceKey"),
            )
        }

    private fun answersOf(case: JsonElement): List<Pair<String, String>> =
        case.jsonObject.getValue("answers").jsonArray.map { it.jsonArray[0].jsonPrimitive.content to it.jsonArray[1].jsonPrimitive.content }

    @Test
    fun labelsAreRecognisedLikeTheSharedCases() {
        cases("targets").forEach {
            assertEquals(OnboardingTarget.valueOf(it.str("target")), recogniseTarget(it.str("label")), it.str("label"))
        }
    }

    @Test
    fun answerValuesAreCleanedLikeTheSharedCases() {
        cases("answers").forEachIndexed { i, it ->
            val map = it.jsonObject.getValue("keyToField").jsonObject.mapValues { (_, v) -> v.jsonPrimitive.content }
            val expected = it.jsonObject.getValue("expected").jsonObject.mapValues { (_, v) -> v.jsonPrimitive.content }
            assertEquals(expected, answersToFields(answersOf(it), fieldsOf(it), map), "answers $i")
        }
    }

    @Test
    fun fieldsForSourceMatchesTheSharedCases() {
        cases("fields").forEachIndexed { i, it ->
            fun field(e: JsonElement) = OnboardingField(
                e.str("id"), e.str("label"), OnboardingTarget.valueOf(e.str("target")),
                e.jsonObject.getValue("primary").jsonPrimitive.boolean,
                e.jsonObject.getValue("active").jsonPrimitive.boolean, e.str("sourceKey"),
            )
            val current = it.jsonObject.getValue("fields").jsonArray.map(::field)
            val questions = it.jsonObject.getValue("questions").jsonArray.map { q ->
                OnboardingQuestion(q.jsonArray[0].jsonPrimitive.content, q.jsonArray[1].jsonPrimitive.content)
            }
            val detach = it.jsonObject.getValue("detach").jsonPrimitive.boolean
            // Without "adopt" the case is the link's (adoption on).
            val adopt = it.jsonObject["adopt"]?.jsonPrimitive?.boolean ?: true
            val expected = it.jsonObject.getValue("expected").jsonArray.map(::field)
            assertEquals(expected, fieldsForSource(current, questions, detach, adopt), "fields case $i")
        }
    }

    @Test
    fun visibleLabelsMatchTheSharedCases() {
        cases("visibleLabels").forEachIndexed { i, it ->
            assertEquals(it.str("expected"), visibleText(it.str("raw")), "visibleLabels $i")
        }
    }

    @Test
    fun newQuestionsMatchTheSharedCases() {
        fun questions(e: JsonElement) = e.jsonArray.map { q ->
            OnboardingQuestion(q.jsonArray[0].jsonPrimitive.content, q.jsonArray[1].jsonPrimitive.content)
        }
        cases("newQuestions").forEachIndexed { i, it ->
            val expected = it.jsonObject.getValue("expected").let { e -> if (e is JsonNull) null else questions(e) }
            val out = questionsWithNew(questions(it.jsonObject.getValue("current")), questions(it.jsonObject.getValue("incoming")))
            assertEquals(expected, out, "newQuestions $i")
        }
    }

    private fun comparable(value: Any?): Any? = when (value) {
        is Number -> value.toDouble()
        is Map<*, *> -> value.entries.associate { (k, v) -> k to comparable(v) }
        else -> value
    }

    private fun toPlain(element: JsonElement): Any? = when (element) {
        is JsonNull -> null
        is JsonObject -> element.entries.associate { (k, v) -> k to toPlain(v) }
        else -> {
            val p = element.jsonPrimitive
            when {
                p.isString -> p.content
                p.content == "true" || p.content == "false" -> p.boolean
                else -> p.doubleOrNull
            }
        }
    }

    @Test
    fun importedCardsMatchTheSharedCase() {
        cases("people").forEach {
            val kind = OnboardingSourceKind.valueOf(it.str("kind"))
            val batch = ImportBatch(kind, it.str("sourceId"), "", emptyList(), emptyList(), "")
            val response = RawResponse(it.str("responseId"), it.jsonObject.getValue("receivedAt").jsonPrimitive.long, answersOf(it))
            val now = it.jsonObject.getValue("now").jsonPrimitive.long
            val min = it.jsonObject.getValue("columnMin").let { v -> if (v is JsonNull) null else v.jsonPrimitive.doubleOrNull }
            val order = importOrder(now, it.jsonObject.getValue("index").jsonPrimitive.content.toInt(), min)
            val person = importedPerson(batch, response, fieldsOf(it), it.str("arrivalColumnId"), order, now)
            assertEquals(toPlain(it.jsonObject.getValue("expected")), comparable(personToMap(person)))
        }
    }

    @Test
    fun accountPatchesMatchTheSharedCases() {
        cases("accountPatches").forEach {
            val now = it.jsonObject.getValue("now").jsonPrimitive.long
            val patch = when (it.str("kind")) {
                "ACTIVE" -> activePatch(it.str("formId"), it.str("volunteerId"), now)
                "REFUSED" -> refusedPatch(it.str("formId"), now)
                else -> error("unknown kind ${it.str("kind")}")
            }
            assertEquals(toPlain(it.jsonObject.getValue("patch")), comparable(patch), it.str("kind"))
        }
    }

    @Test
    fun usableCursorsMatchTheSharedCases() {
        cases("intake").forEachIndexed { i, it ->
            val o = it.jsonObject
            val source = o.getValue("source").let { v ->
                if (v is JsonNull) null else OnboardingFormSource(OnboardingSourceKind.valueOf(v.str("kind")), v.str("sourceId"), "", emptyList())
            }
            @Suppress("UNCHECKED_CAST")
            val stored = o.getValue("intake").let { v -> if (v is JsonNull) null else toPlain(v) as Map<String, Any?> }
            val intake = stored?.let(::intakeFromMap)
            assertEquals(o.getValue("sourceKey").jsonPrimitive.content, onboardingSourceKey(source), "intake $i")
            assertEquals(o.getValue("cursor").jsonPrimitive.content, usableCursor(intake, source), "intake $i")
        }
    }

    @Test
    fun tablesBecomeBatchesLikeTheSharedCases() {
        cases("tableBatches").forEachIndexed { i, it ->
            val o = it.jsonObject
            val rows = o.getValue("rows").jsonArray.map { r -> r.jsonArray.map { c -> c.jsonPrimitive.content } }
            val batch = tableBatch(
                OnboardingSourceKind.valueOf(it.str("kind")), it.str("sourceId"), it.str("title"), rows,
                java.time.ZoneOffset.UTC,
            )
            val expected = o.getValue("expected")
            if (expected is JsonNull) {
                assertEquals(null, batch, "table batch $i")
                return@forEachIndexed
            }
            val e = expected.jsonObject
            batch!!
            assertEquals(
                e.getValue("questions").jsonArray.map { q -> OnboardingQuestion(q.jsonArray[0].jsonPrimitive.content, q.jsonArray[1].jsonPrimitive.content) },
                batch.questions, "table batch $i",
            )
            assertEquals(
                e.getValue("responses").jsonArray.map { r ->
                    RawResponse(r.str("id"), r.jsonObject.getValue("receivedAt").jsonPrimitive.long, answersOf(r))
                },
                batch.responses, "table batch $i",
            )
            assertEquals(e.str("cursor"), batch.cursor, "table batch $i")
            assertEquals(e.getValue("timestamped").jsonPrimitive.boolean, batch.timestamped, "table batch $i")
        }
    }

    @Test
    fun timestampsAreParsedLikeTheSharedCases() {
        cases("parsedTimestamps").forEach {
            val ms = it.jsonObject.getValue("ms").let { v -> if (v is JsonNull) null else v.jsonPrimitive.long }
            assertEquals(ms, parseTimestamp(it.str("text"), java.time.ZoneId.of(it.str("zone"))), it.str("text"))
        }
    }

    @Test
    fun sheetTimesAreReadInTheSheetZoneLikeTheSharedCases() {
        cases("sheetZones").forEach {
            val o = it.jsonObject
            val timeZone = o.getValue("timeZone").let { v -> if (v is JsonNull) null else v.jsonPrimitive.content }
            val zone = sheetZone(timeZone, java.time.ZoneOffset.UTC)
            assertEquals(o.getValue("ms").jsonPrimitive.long, parseTimestamp(it.str("text"), zone), it.str("note"))
        }
    }

    @Test
    fun formsBodiesBecomeBatchesLikeTheSharedCases() {
        cases("formsBatches").forEach {
            val o = it.jsonObject
            val note = it.str("note")
            val form = parseFormsForm(o.getValue("form"))
            val pages = o.getValue("pages").jsonArray.map { p -> parseFormsResponses(p) }
            val expected = o.getValue("expected")
            if (expected is JsonNull) {
                assertTrue(form == null || pages.any { p -> p == null }, note)
                return@forEach
            }
            val batch = formsBatch(it.str("formId"), form!!, pages.flatMap { p -> p!!.responses }, it.str("cursor"))
            val e = expected.jsonObject
            assertEquals(OnboardingSourceKind.GOOGLE_FORMS, batch.kind, note)
            assertEquals(it.str("formId"), batch.sourceId, note)
            assertEquals(e.str("title"), batch.title, note)
            assertEquals(
                e.getValue("questions").jsonArray.map { q -> OnboardingQuestion(q.jsonArray[0].jsonPrimitive.content, q.jsonArray[1].jsonPrimitive.content) },
                batch.questions, note,
            )
            assertEquals(
                e.getValue("responses").jsonArray.map { r ->
                    RawResponse(r.str("id"), r.jsonObject.getValue("receivedAt").jsonPrimitive.long, answersOf(r))
                },
                batch.responses, note,
            )
            assertEquals(e.str("cursor"), batch.cursor, note)
            assertTrue(batch.timestamped, note)
        }
    }
}
