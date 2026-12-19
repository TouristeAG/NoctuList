package com.eventmanager.app.onboarding.google

import com.eventmanager.app.data.sync.AppLogger
import com.eventmanager.app.onboarding.OnboardingSourceKind
import com.eventmanager.app.onboarding.tableBatch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URLEncoder
import java.time.ZoneId

private const val TAG = "OnboardingSheets"

/** One tab of a spreadsheet. [sourceId] is what `onboardingConfig/source` stores for Google Sheets. */
data class SheetRef(val spreadsheetId: String, val gid: Long) {
    val sourceId: String get() = "$spreadsheetId:$gid"
}

private const val ID = "[A-Za-z0-9_-]{20,}"
private val ADDRESS_ID = Regex("/spreadsheets/d/($ID)")
private val BARE_ID = Regex("^$ID$")
private val FRAGMENT_GID = Regex("#gid=(\\d+)")
private val QUERY_GID = Regex("[?&]gid=(\\d+)")
private val SOURCE_ID = Regex("^($ID):(\\d+)$")

/**
 * The spreadsheet of a pasted address (`…/spreadsheets/d/{id}/…`) or a bare id, null for anything else.
 * The tab is `#gid=`, else `?gid=` or `&gid=`, else 0.
 */
fun parseSheetAddress(input: String): SheetRef? {
    val text = input.trim()
    val id = ADDRESS_ID.find(text)?.groupValues?.get(1)
        ?: text.takeIf { BARE_ID.matches(it) }
        ?: return null
    val gid = (FRAGMENT_GID.find(text) ?: QUERY_GID.find(text))?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    return SheetRef(id, gid)
}

/** The reverse of [SheetRef.sourceId]. */
fun sheetRefOf(sourceId: String): SheetRef? {
    val m = SOURCE_ID.matchEntire(sourceId) ?: return null
    val gid = m.groupValues[2].toLongOrNull() ?: return null
    return SheetRef(m.groupValues[1], gid)
}

/**
 * Reads the response sheet of a linked Google Sheet into an import batch. Always the whole tab: the import is
 * idempotent, so no cursor is needed to read. Logs carry the code and counts only.
 */
class GoogleSheetsReader(
    private val http: OnboardingHttp,
    private val clock: () -> Long,
    private val zone: ZoneId,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun read(ref: SheetRef): ReadResult {
        val base = "https://sheets.googleapis.com/v4/spreadsheets/${ref.spreadsheetId}"
        val metaReply = http.get("$base?fields=properties.title,sheets.properties(sheetId,title)")
        if (metaReply.status !in 200..299) return failed(googleErrorCode(metaReply))
        val meta = parse(metaReply.body) as? JsonObject ?: return failed(BAD_SHAPE)
        val title = (meta["properties"] as? JsonObject)?.string("title").orEmpty()
        val tabs = (meta["sheets"] as? JsonArray ?: return failed(BAD_SHAPE)).map { sheet ->
            val props = (sheet as? JsonObject)?.get("properties") as? JsonObject ?: return failed(BAD_SHAPE)
            val sheetId = when (val raw = props["sheetId"]) {
                null -> 0L // A default value may be left out of the JSON.
                is JsonPrimitive -> raw.takeUnless { it.isString }?.content?.toLongOrNull() ?: return failed(BAD_SHAPE)
                else -> return failed(BAD_SHAPE)
            }
            val tabTitle = props.string("title") ?: return failed(BAD_SHAPE)
            sheetId to tabTitle
        }
        val tab = tabs.firstOrNull { it.first == ref.gid }
            ?: tabs.firstOrNull()?.takeIf { ref.gid == 0L }
            ?: return failed(NOT_FOUND)

        val range = URLEncoder.encode("'" + tab.second.replace("'", "''") + "'", "UTF-8").replace("+", "%20")
        val valuesReply = http.get("$base/values/$range?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE")
        if (valuesReply.status !in 200..299) return failed(googleErrorCode(valuesReply))
        val values = parse(valuesReply.body) as? JsonObject ?: return failed(BAD_SHAPE)
        val rows = when (val raw = values["values"]) {
            null, JsonNull -> emptyList()
            is JsonArray -> raw.map { row -> cells(row) ?: return failed(BAD_SHAPE) }
            else -> return failed(BAD_SHAPE)
        }
        // A response sheet starts with a row of questions.
        if (rows.isEmpty() || rows[0].all { it.isBlank() }) return failed(BAD_SHAPE)
        val batch = tableBatch(OnboardingSourceKind.GOOGLE_SHEETS, ref.sourceId, title, rows, clock(), zone)
            ?: return failed(BAD_SHAPE)
        AppLogger.d(TAG, "Read ${batch.responses.size} responses, ${batch.questions.size} questions")
        return ReadResult.Ok(batch)
    }

    private fun parse(body: String): JsonElement? = try {
        json.parseToJsonElement(body)
    } catch (e: Exception) {
        null
    }

    /** A row of formatted values; null when it is not a list of plain values. */
    private fun cells(row: JsonElement): List<String>? {
        val array = row as? JsonArray ?: return null
        return array.map { cell ->
            when (cell) {
                JsonNull -> ""
                is JsonPrimitive -> cell.content
                else -> return null
            }
        }
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun failed(code: String): ReadResult {
        AppLogger.w(TAG, "Read failed: $code")
        return ReadResult.Failed(code)
    }

    private companion object {
        const val BAD_SHAPE = "BAD_SHAPE"
        const val NOT_FOUND = "NOT_FOUND"
    }
}
