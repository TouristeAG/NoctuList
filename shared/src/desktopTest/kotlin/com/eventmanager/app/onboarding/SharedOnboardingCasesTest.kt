package com.eventmanager.app.onboarding

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.boolean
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
    fun errorCodesMatch() {
        cases("errorCodes").forEach { assertEquals(it.str("code"), cleanErrorCode(it.str("raw"))) }
    }
}
