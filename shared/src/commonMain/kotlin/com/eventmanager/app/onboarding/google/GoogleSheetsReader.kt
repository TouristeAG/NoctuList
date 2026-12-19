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

/**
 * One tab of a spreadsheet. [gid] null: the address named no tab, the first tab is read and its id is the one
 * kept. [sourceId] is what `onboardingConfig/source` stores for Google Sheets, only meaningful once [gid] is known:
 * store the `sourceId` of the batch [GoogleSheetsReader.read] returns, never the one of a pasted address.
 */
data class SheetRef(val spreadsheetId: String, val gid: Long?) {
    val sourceId: String get() = "$spreadsheetId:${gid ?: ""}"
}

private const val ID = "[A-Za-z0-9_-]{20,}"
private val ADDRESS_ID = Regex("/spreadsheets/(?:u/\\d+/)?d/($ID)")
private val BARE_ID = Regex("^$ID$")
private val FRAGMENT_GID = Regex("#gid=(\\d+)")
private val QUERY_GID = Regex("[?&]gid=(\\d+)")
private val SOURCE_ID = Regex("^($ID):(\\d+)$")

/**
 * The spreadsheet of a pasted address (`…/spreadsheets/d/{id}/…`, also `…/spreadsheets/u/{n}/d/{id}/…`) or a bare
 * id, null for anything else (the caller says `BAD_ADDRESS`). The tab is `#gid=`, else `?gid=` or `&gid=`, else
 * none (null gid). A gid too large for a Long makes the whole address null, never tab 0.
 */
fun parseSheetAddress(input: String): SheetRef? {
    val text = input.trim()
    val id = ADDRESS_ID.find(text)?.groupValues?.get(1)
        ?: text.takeIf { BARE_ID.matches(it) }
        ?: return null
    val gidText = (FRAGMENT_GID.find(text) ?: QUERY_GID.find(text))?.groupValues?.get(1)
        ?: return SheetRef(id, null)
    val gid = gidText.toLongOrNull() ?: return null
    return SheetRef(id, gid)
}

/** The reverse of [SheetRef.sourceId] for a stored, resolved source id; null for anything else. */
fun sheetRefOf(sourceId: String): SheetRef? {
    val m = SOURCE_ID.matchEntire(sourceId) ?: return null
    val gid = m.groupValues[2].toLongOrNull() ?: return null
    return SheetRef(m.groupValues[1], gid)
}

/**
 * The zone a time written without one is read in: the spreadsheet's own time zone ([timeZone], its
 * `properties.timeZone`) when Java knows it, else [fallback]. The server reads the same zone, so a card's
 * reception time does not depend on who imported it.
 */
fun sheetZone(timeZone: String?, fallback: ZoneId): ZoneId {
    if (timeZone.isNullOrBlank()) return fallback
    return try {
        ZoneId.of(timeZone)
    } catch (e: Exception) {
        fallback
    }
}

/**
 * Reads the response sheet of a linked Google Sheet into an import batch. Always the whole tab: the import is
 * idempotent, so no cursor is needed to read. The batch's `sourceId` names the tab actually read
 * (`{spreadsheetId}:{gid}`): when [SheetRef.gid] is null that is the first tab's own id. A gid that no tab has is
 * `NO_TAB`, never another tab. Response ids come from `sheetResponseIds`, with column A read a second time
 * unformatted. Times written without a zone are read in the spreadsheet's time zone ([sheetZone]), [zone] when
 * Google gives none or an unknown one. Logs carry the code and counts only.
 */
class GoogleSheetsReader(
    private val http: OnboardingHttp,
    private val zone: ZoneId,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun read(ref: SheetRef): ReadResult {
        if (!BARE_ID.matches(ref.spreadsheetId) || (ref.gid != null && ref.gid < 0)) return failed(BAD_ADDRESS)
        val base = "https://sheets.googleapis.com/v4/spreadsheets/${ref.spreadsheetId}"
        val metaReply = http.get("$base?fields=properties(title,timeZone),sheets.properties(sheetId,title)")
        if (metaReply.status !in 200..299) return failed(googleErrorCode(metaReply))
        val meta = parse(metaReply.body) as? JsonObject ?: return failed(BAD_SHAPE)
        val properties = meta["properties"] as? JsonObject
        val title = properties?.string("title").orEmpty()
        val readZone = sheetZone(properties?.string("timeZone"), zone)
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
        val tab = (if (ref.gid == null) tabs.firstOrNull() else tabs.firstOrNull { it.first == ref.gid })
            ?: return failed(NO_TAB)
        val resolved = SheetRef(ref.spreadsheetId, tab.first)

        val range = encode("'" + tab.second.replace("'", "''") + "'")
        val valuesReply = http.get("$base/values/$range?majorDimension=ROWS&valueRenderOption=FORMATTED_VALUE")
        if (valuesReply.status !in 200..299) return failed(googleErrorCode(valuesReply))
        val rows = rowsOf(valuesReply.body) { cell ->
            when (cell) {
                JsonNull -> ""
                is JsonPrimitive -> cell.content
                else -> return failed(BAD_SHAPE)
            }
        } ?: return failed(BAD_SHAPE)
        // A response sheet starts with a row of questions.
        if (rows.isEmpty() || rows[0].all { it.isBlank() }) return failed(BAD_SHAPE)

        // Column A again, unformatted, so ids do not move with the sheet's locale or date format.
        val serialReply = http.get(
            "$base/values/${encode("'" + tab.second.replace("'", "''") + "'!A:A")}" +
                "?majorDimension=ROWS&valueRenderOption=UNFORMATTED_VALUE&dateTimeRenderOption=SERIAL_NUMBER",
        )
        if (serialReply.status !in 200..299) return failed(googleErrorCode(serialReply))
        val columnA = rowsOf(serialReply.body) { cell -> (cell as? JsonPrimitive)?.takeUnless { it.isString }?.content }
            ?: return failed(BAD_SHAPE)
        val serials = (1 until rows.size).map { r -> columnA.getOrNull(r)?.firstOrNull() }

        val batch = tableBatch(OnboardingSourceKind.GOOGLE_SHEETS, resolved.sourceId, title, rows, readZone, serials)
            ?: return failed(BAD_SHAPE)
        AppLogger.d(TAG, "Read ${batch.responses.size} responses, ${batch.questions.size} questions")
        return ReadResult.Ok(batch)
    }

    private fun encode(range: String): String = URLEncoder.encode(range, "UTF-8").replace("+", "%20")

    /** The `values` rows of a values answer, each cell through [cell]; null when the answer has another shape. */
    private inline fun <T> rowsOf(body: String, cell: (JsonElement) -> T): List<List<T>>? {
        val values = parse(body) as? JsonObject ?: return null
        return when (val raw = values["values"]) {
            null, JsonNull -> emptyList()
            is JsonArray -> raw.map { row -> (row as? JsonArray ?: return null).map(cell) }
            else -> null
        }
    }

    private fun parse(body: String): JsonElement? = try {
        json.parseToJsonElement(body)
    } catch (e: Exception) {
        null
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun failed(code: String): ReadResult {
        AppLogger.w(TAG, "Read failed: $code")
        return ReadResult.Failed(code)
    }

    private companion object {
        const val BAD_SHAPE = "BAD_SHAPE"
        const val NO_TAB = "NO_TAB"
        const val BAD_ADDRESS = "BAD_ADDRESS"
    }
}
