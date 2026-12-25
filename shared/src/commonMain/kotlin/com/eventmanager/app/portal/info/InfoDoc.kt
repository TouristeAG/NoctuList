package com.eventmanager.app.portal.info

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Paragraph alignment: left, center, right, justify. */
@Serializable
enum class InfoAlign { L, C, R, J }

@Serializable
enum class InfoList { NONE, BULLET, NUMBER }

/** A piece of text with one style. [size] is in px (16 is body text), [color] is `#rrggbb`. */
@Serializable
data class InfoRun(
    val text: String = "",
    val b: Boolean = false,
    val i: Boolean = false,
    val u: Boolean = false,
    val s: Boolean = false,
    val size: Int? = null,
    val color: String? = null,
    val link: String? = null,
) {
    fun sameStyle(other: InfoRun) =
        b == other.b && i == other.i && u == other.u && s == other.s &&
            size == other.size && color == other.color && link == other.link
}

/**
 * One block of the document: a paragraph ([t] = "p": [align], [list], [runs]) or a table
 * ([t] = "table": [header], relative column [widths], [rows] of cells).
 */
@Serializable
data class InfoBlock(
    val t: String = PARAGRAPH,
    val align: InfoAlign = InfoAlign.L,
    val list: InfoList = InfoList.NONE,
    val runs: List<InfoRun> = emptyList(),
    val header: Boolean = false,
    val widths: List<Float> = emptyList(),
    val rows: List<List<InfoCell>> = emptyList(),
) {
    val isTable: Boolean get() = t == TABLE

    /** No visible text: a paragraph of spaces, or a table whose cells hold none. */
    val isBlank: Boolean
        get() = if (isTable) rows.all { row -> row.all { cell -> cell.paras.all { it.isBlank } } }
        else runs.all { it.text.isBlank() }

    /** The plain text of a paragraph. */
    val text: String get() = runs.joinToString("") { it.text }

    companion object {
        const val PARAGRAPH = "p"
        const val TABLE = "table"
    }
}

/** A table cell: paragraphs only (no table inside a table). */
@Serializable
data class InfoCell(val paras: List<InfoBlock> = emptyList())

/** The volunteer benefits document as the editor saves it and the portal reads it. */
@Serializable
data class InfoDoc(val v: Int = 1, val blocks: List<InfoBlock> = emptyList()) {
    fun toJson(): String = json.encodeToString(this)

    fun isEmpty(): Boolean = blocks.all { it.isBlank }

    /**
     * Drops tables with no text and blank paragraphs at the start and end, drops empty runs and
     * merges neighbouring runs of the same style. Blank paragraphs between content stay (spacing).
     */
    fun cleaned(): InfoDoc = copy(blocks = cleanParagraphs(blocks.filter { !(it.isTable && it.isBlank) }.map(::cleanBlock)))

    companion object {
        /** Same ceiling as the certificate template: the synced setting and the published document. */
        const val MAX_JSON_CHARS = 400_000

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
            explicitNulls = false
        }

        /** Returns null when [text] is not a readable document. */
        fun parse(text: String): InfoDoc? =
            try {
                json.decodeFromString<InfoDoc>(text)
            } catch (_: Exception) {
                null
            }

        private fun cleanBlock(block: InfoBlock): InfoBlock =
            if (block.isTable) {
                block.copy(rows = block.rows.map { row -> row.map { InfoCell(cleanParagraphs(it.paras.map(::cleanBlock))) } })
            } else {
                block.copy(runs = mergeRuns(block.runs))
            }

        private fun cleanParagraphs(blocks: List<InfoBlock>): List<InfoBlock> {
            val first = blocks.indexOfFirst { !it.isBlank }
            if (first < 0) return emptyList()
            val last = blocks.indexOfLast { !it.isBlank }
            return blocks.subList(first, last + 1)
        }

        fun mergeRuns(runs: List<InfoRun>): List<InfoRun> {
            val out = ArrayList<InfoRun>(runs.size)
            for (run in runs) {
                if (run.text.isEmpty()) continue
                val last = out.lastOrNull()
                if (last != null && last.sameStyle(run)) out[out.lastIndex] = last.copy(text = last.text + run.text)
                else out += run
            }
            return out
        }
    }
}

/** Links a document may carry: web, e-mail and phone. Anything else (javascript:, file:) is dropped. */
object InfoLinks {
    private val allowed = Regex("""^(https?://[^\s<>"]+|mailto:[^\s<>"]+|tel:[0-9+() .-]+)$""", RegexOption.IGNORE_CASE)
    private const val MAX_CHARS = 2_000

    fun safe(url: String?): String? {
        val value = url?.trim() ?: return null
        if (value.isEmpty() || value.length > MAX_CHARS) return null
        return value.takeIf { allowed.matches(it) }
    }
}
