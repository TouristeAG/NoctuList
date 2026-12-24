package com.eventmanager.app.ui.components.richdoc

import com.eventmanager.app.portal.info.InfoAlign
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoCell
import com.eventmanager.app.portal.info.InfoDoc
import com.eventmanager.app.portal.info.InfoLinks
import com.eventmanager.app.portal.info.InfoList
import com.eventmanager.app.portal.info.InfoRun
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Turns what another app put on the clipboard into document blocks: the formatting a reader sees
 * (headings, bold, italic, underline, strike, sizes, colours, lists, links, alignment, tables) is
 * kept; fonts, backgrounds, images and Word's hidden styles are dropped.
 */
object RichPaste {
    /** Sizes the editor offers, in px. 16 is body text and is stored as "no size". */
    val SIZE_GRID: List<Int> = listOf(12, 14, 16, 18, 20, 24, 28, 32)
    const val BODY_PX = 16

    fun fromHtml(html: String): List<InfoBlock> {
        val doc = HtmlTokens.parse(html)
        val converter = Converter(wordBodyPx(doc.styleCss), flattenTables = false)
        converter.walkChildren(doc.root, Inline(), Ctx())
        converter.finishPara()
        return finalize(converter.blocks, exact = false)
    }

    /**
     * The editor's own HTML, read back as it is: sizes stay absolute (16 is stored as no size) and
     * every blank paragraph stays, so a segment can be cut and joined again without changing.
     */
    internal fun fromEditorHtml(html: String): List<InfoBlock> {
        val doc = HtmlTokens.parse(html)
        val converter = Converter(bodyPx = null, flattenTables = true)
        converter.walkChildren(doc.root, Inline(), Ctx())
        converter.finishPara()
        return finalize(converter.blocks, exact = true)
    }

    /**
     * Plain text, most often copied from a PDF: lines of one paragraph are joined again (a line
     * shorter than 60 % of the longest one ends its paragraph), a blank line or a bullet or "1."
     * starts a new block. Text whose lines are all short (under 50 characters) or longer than a
     * page line (over 130) keeps its lines.
     */
    fun fromPlainText(text: String): List<InfoBlock> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            .map { it.replace('\u00A0', ' ').replace('\t', ' ').trim() }
        val longest = lines.maxOfOrNull { it.length } ?: 0
        // PDF lines are bounded by the page width; much longer lines are paragraphs already.
        val reflow = longest in 50..130
        val shortLimit = longest * 0.6
        val out = ArrayList<InfoBlock>()
        var buf: StringBuilder? = null
        var kind = InfoList.NONE
        var lastWasShort = true
        fun flush() {
            val t = buf?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) out += InfoBlock(list = kind, runs = listOf(InfoRun(t)))
            buf = null
            kind = InfoList.NONE
        }
        for (line in lines) {
            if (line.isEmpty()) {
                flush()
                lastWasShort = true
                continue
            }
            val marker = listMarker(line)
            val current = buf
            when {
                marker != null -> {
                    flush()
                    buf = StringBuilder(marker.second)
                    kind = marker.first
                }
                current != null && reflow && !lastWasShort -> {
                    if (current.endsWith("-") && line.first().isLowerCase()) {
                        current.setLength(current.length - 1)
                        current.append(line)
                    } else {
                        current.append(' ').append(line)
                    }
                }
                else -> {
                    flush()
                    buf = StringBuilder(line)
                }
            }
            lastWasShort = !reflow || line.length < shortLimit
        }
        flush()
        return out
    }

    private val bulletLine = Regex("""^[•◦▪·*–\-]\s+(.+)$""")
    private val numberLine = Regex("""^\(?(\d{1,3}|[a-z])[.)]\s+(.+)$""")

    private fun listMarker(line: String): Pair<InfoList, String>? {
        bulletLine.find(line)?.let { return InfoList.BULLET to it.groupValues[1] }
        numberLine.find(line)?.let { return InfoList.NUMBER to it.groupValues[2] }
        return null
    }

    /** Word keeps the body size in `p.MsoNormal {font-size:12.0pt}`; runs without an inline size get it. */
    private fun wordBodyPx(css: String): Double? {
        val rule = Regex("""p\.MsoNormal[^{]*\{([^}]*)\}""", RegexOption.IGNORE_CASE).find(css) ?: return null
        return CssValues.fontPx(HtmlTokens.declarations(rule.groupValues[1])["font-size"], BODY_PX.toDouble())
    }

    // ---- intermediate, mutable document ------------------------------------------------------

    private class MRun(
        val text: String,
        val b: Boolean,
        val i: Boolean,
        val u: Boolean,
        val s: Boolean,
        var px: Double?,
        val color: String?,
        val link: String?,
    )

    private class MPara(
        var align: InfoAlign,
        var list: InfoList,
        val heading: Int,
        /** A blank one survives only when the source wrote it on purpose (an empty `p`, a `<br>`). */
        val keepBlank: Boolean,
    ) {
        val runs = ArrayList<MRun>()
        var wordList = false
        var marker: StringBuilder? = null
        var usedByInnerP = false
        val blank: Boolean get() = runs.all { it.text.isBlank() }
    }

    private class MTable(val header: Boolean, val widths: List<Float>, val rows: List<List<List<MPara>>>)

    private data class Inline(
        val b: Boolean = false,
        val i: Boolean = false,
        val u: Boolean = false,
        val s: Boolean = false,
        val px: Double? = null,
        val color: String? = null,
        val link: String? = null,
        val inLink: Boolean = false,
        val ignore: Boolean = false,
    )

    private data class Ctx(
        val align: InfoAlign = InfoAlign.L,
        val list: InfoList = InfoList.NONE,
        val inLi: Boolean = false,
    )

    private const val TITLE = 10
    private const val SUBTITLE = 11

    private val skipped = setOf(
        "head", "img", "svg", "video", "audio", "iframe", "object", "embed", "canvas", "picture",
        "input", "button", "select", "textarea", "script", "style", "map", "hr", "meta", "link",
        "v:shape", "v:imagedata", "o:wrapblock", "w:sdtpr",
    )
    private val paragraphLike = setOf(
        "p", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "pre", "center", "dt", "dd",
        "address", "caption", "figcaption",
    )
    private val divLike = setOf(
        "div", "section", "article", "main", "header", "footer", "nav", "aside", "figure", "body",
        "html", "form", "fieldset", "dl", "tbody", "thead", "tfoot", "tr", "td", "th",
    )

    private class Converter(val bodyPx: Double?, val flattenTables: Boolean) {
        val blocks = ArrayList<Any>()
        var cur: MPara? = null

        fun walkChildren(node: HtmlNode, inline: Inline, ctx: Ctx) {
            for (child in node.children) {
                when (child) {
                    is String -> addText(child, inline, ctx)
                    is HtmlNode -> walk(child, inline, ctx)
                }
            }
        }

        fun walk(node: HtmlNode, parentInline: Inline, ctx: Ctx) {
            val name = node.name
            val css = node.css
            if (name in skipped) return
            if (css["display"]?.lowercase() == "none" || css["mso-hide"]?.lowercase() == "all") return
            val inline = applyInline(node, parentInline)
            when (name) {
                "br" -> lineBreak(ctx)
                "table" -> {
                    finishPara()
                    if (flattenTables) flattenTable(node, inline, ctx) else buildTable(node, inline, ctx)?.let { blocks += it }
                }
                "ul", "ol" -> {
                    finishPara()
                    walkChildren(node, inline, ctx.copy(list = if (name == "ol") InfoList.NUMBER else InfoList.BULLET, inLi = false))
                    finishPara()
                }
                "li" -> {
                    finishPara()
                    val kind = listKind(css["list-style-type"]) ?: ctx.list.takeIf { it != InfoList.NONE } ?: InfoList.BULLET
                    val align = alignOf(node) ?: ctx.align
                    begin(MPara(align, kind, 0, keepBlank = false))
                    walkChildren(node, inline, ctx.copy(align = align, inLi = true))
                    finishPara()
                }
                in paragraphLike -> paragraph(node, inline, ctx)
                in divLike -> {
                    finishPara()
                    walkChildren(node, inline, ctx.copy(align = alignOf(node) ?: ctx.align))
                    finishPara()
                }
                else -> walkChildren(node, inline, ctx)
            }
        }

        private fun paragraph(node: HtmlNode, inline: Inline, ctx: Ctx) {
            val align = alignOf(node) ?: if (node.name == "center") InfoAlign.C else ctx.align
            val open = cur
            // Google Docs and LibreOffice wrap the text of a list item in a <p>: it stays the item.
            if (ctx.inLi && open != null && open.blank && !open.usedByInnerP) {
                open.usedByInnerP = true
                alignOf(node)?.let { open.align = it }
                walkChildren(node, inline, ctx.copy(align = align))
                return
            }
            finishPara()
            val para = MPara(align, InfoList.NONE, headingOf(node), keepBlank = node.name == "p")
            val msoList = node.css["mso-list"]
            if (msoList != null && !msoList.contains("ignore", ignoreCase = true) && !msoList.equals("none", ignoreCase = true)) {
                para.wordList = true
                para.marker = StringBuilder()
            }
            begin(para)
            walkChildren(node, inline, ctx.copy(align = align, inLi = false))
            finishPara()
        }

        private fun begin(para: MPara) {
            finishPara()
            cur = para
        }

        fun finishPara() {
            val para = cur ?: return
            cur = null
            if (para.wordList) para.list = markerKind(para.marker?.toString().orEmpty())
            val last = para.runs.lastOrNull()
            if (last != null && last.text.endsWith(' ')) {
                val trimmed = last.text.trimEnd()
                para.runs[para.runs.lastIndex] = MRun(trimmed, last.b, last.i, last.u, last.s, last.px, last.color, last.link)
            }
            if (para.blank && !para.keepBlank) return
            if (para.blank) para.runs.clear()
            blocks += para
        }

        private fun lineBreak(ctx: Ctx) {
            val para = cur
            if (para == null) {
                blocks += MPara(ctx.align, InfoList.NONE, 0, keepBlank = true)
                return
            }
            if (para.blank) {
                // <p><br></p>: an empty line the author typed.
                cur = null
                para.runs.clear()
                blocks += MPara(para.align, InfoList.NONE, para.heading, keepBlank = true)
                return
            }
            finishPara()
            cur = MPara(para.align, InfoList.NONE, para.heading, keepBlank = false)
        }

        private fun addText(raw: String, inline: Inline, ctx: Ctx) {
            if (inline.ignore) {
                cur?.marker?.append(raw)
                return
            }
            var text = raw.replace('\u00A0', ' ').replace(whitespace, " ")
            if (text.isEmpty()) return
            var para = cur
            if (para == null) {
                if (text.isBlank()) return
                para = MPara(ctx.align, InfoList.NONE, 0, keepBlank = false)
                cur = para
            }
            val previous = para.runs.lastOrNull()
            if (previous == null || previous.text.endsWith(' ')) text = text.trimStart()
            if (text.isEmpty()) return
            para.runs += MRun(
                text = text,
                b = inline.b,
                i = inline.i,
                u = inline.u && !inline.inLink,
                s = inline.s,
                px = inline.px ?: bodyPx,
                color = if (inline.inLink) null else inline.color,
                link = inline.link,
            )
        }

        private fun applyInline(node: HtmlNode, parent: Inline): Inline {
            val name = node.name
            val css = node.css
            val weight = css["font-weight"]?.lowercase()
            val bold = when {
                weight != null -> weight == "bold" || weight == "bolder" || (weight.toIntOrNull() ?: 0) >= 600
                else -> parent.b || name == "b" || name == "strong"
            }
            val style = css["font-style"]?.lowercase()
            val italic = when {
                style != null -> style == "italic" || style == "oblique"
                else -> parent.i || name == "i" || name == "em" || name == "cite" || name == "dfn" || name == "var"
            }
            val decoration = (css["text-decoration"] ?: css["text-decoration-line"])?.lowercase().orEmpty()
            val underline = parent.u || name == "u" || name == "ins" || "underline" in decoration
            val strike = parent.s || name == "s" || name == "strike" || name == "del" || "line-through" in decoration
            val px = CssValues.fontPx(css["font-size"], parent.px ?: BODY_PX.toDouble())
                ?: if (name == "font") CssValues.fontTagPx(node.attrs["size"]) else null
            val colorSpec = css["color"] ?: if (name == "font") node.attrs["color"] else null
            val link = if (name == "a") InfoLinks.safe(node.attrs["href"]) else parent.link
            return Inline(
                b = bold,
                i = italic,
                u = underline,
                s = strike,
                px = px ?: parent.px,
                color = if (colorSpec != null) RichColors.normalize(colorSpec) else parent.color,
                link = link,
                inLink = parent.inLink || name == "a",
                ignore = parent.ignore || css["mso-list"]?.contains("ignore", ignoreCase = true) == true,
            )
        }

        // ---- tables ------------------------------------------------------------------------

        private fun rowsOf(table: HtmlNode): List<Pair<HtmlNode, Boolean>> {
            val rows = ArrayList<Pair<HtmlNode, Boolean>>()
            fun collect(node: HtmlNode, inHead: Boolean) {
                for (child in node.elements()) {
                    when (child.name) {
                        "tr" -> rows += child to inHead
                        "thead" -> collect(child, true)
                        "tbody", "tfoot" -> collect(child, inHead)
                    }
                }
            }
            collect(table, false)
            return rows
        }

        private fun cellsOf(row: HtmlNode) = row.elements().filter { it.name == "td" || it.name == "th" }

        private fun convertCell(cell: HtmlNode, inline: Inline, ctx: Ctx): List<MPara> {
            val sub = Converter(bodyPx, flattenTables = true)
            sub.walkChildren(cell, applyInline(cell, inline), Ctx(align = alignOf(cell) ?: ctx.align))
            sub.finishPara()
            return sub.blocks.filterIsInstance<MPara>()
        }

        private fun span(value: String?) = value?.trim()?.toIntOrNull()?.coerceIn(1, 50) ?: 1

        private fun buildTable(node: HtmlNode, inline: Inline, ctx: Ctx): MTable? {
            val rows = rowsOf(node)
            if (rows.isEmpty()) return null
            val pending = HashMap<Int, Int>()
            val grid = ArrayList<MutableList<List<MPara>>>()
            for ((tr, _) in rows) {
                val out = ArrayList<List<MPara>>()
                var col = 0
                fun fillPending() {
                    while ((pending[col] ?: 0) > 0) {
                        out += emptyList<MPara>()
                        pending[col] = pending.getValue(col) - 1
                        col++
                    }
                }
                for (cell in cellsOf(tr)) {
                    fillPending()
                    val rowSpan = span(cell.attrs["rowspan"])
                    val colSpan = span(cell.attrs["colspan"])
                    out += convertCell(cell, inline, ctx)
                    if (rowSpan > 1) pending[col] = rowSpan - 1
                    col++
                    repeat(colSpan - 1) {
                        out += emptyList<MPara>()
                        if (rowSpan > 1) pending[col] = rowSpan - 1
                        col++
                    }
                }
                val lastPending = pending.filterValues { it > 0 }.keys.maxOrNull() ?: -1
                while (col <= lastPending) {
                    out += emptyList<MPara>()
                    if ((pending[col] ?: 0) > 0) pending[col] = pending.getValue(col) - 1
                    col++
                }
                grid += out
            }
            val columns = grid.maxOf { it.size }
            if (columns == 0) return null
            grid.forEach { while (it.size < columns) it += emptyList<MPara>() }
            val (firstRow, firstInHead) = rows.first()
            val header = firstInHead || cellsOf(firstRow).let { cells -> cells.isNotEmpty() && cells.all { it.name == "th" } }
            return MTable(header, widthsOf(node, firstRow, columns), grid)
        }

        private fun widthsOf(table: HtmlNode, firstRow: HtmlNode, columns: Int): List<Float> {
            val cols = ArrayList<HtmlNode>()
            fun collectCols(node: HtmlNode) {
                for (child in node.elements()) {
                    if (child.name == "col") cols += child else if (child.name == "colgroup") collectCols(child)
                }
            }
            collectCols(table)
            fun widthOf(n: HtmlNode): Double? = CssValues.lengthNumber(n.attrs["width"]) ?: CssValues.lengthNumber(n.css["width"])
            val fromCols = cols.map(::widthOf)
            val fromRow = cellsOf(firstRow).let { cells ->
                if (cells.any { span(it.attrs["colspan"]) > 1 }) emptyList() else cells.map(::widthOf)
            }
            val raw = when {
                fromCols.size == columns && fromCols.all { (it ?: 0.0) > 0.0 } -> fromCols.map { it!! }
                fromRow.size == columns && fromRow.all { (it ?: 0.0) > 0.0 } -> fromRow.map { it!! }
                else -> List(columns) { 1.0 }
            }
            val total = raw.sum()
            return raw.map { (it / total).toFloat() }
        }

        /** A table inside a cell: one line per row, cells side by side. */
        private fun flattenTable(node: HtmlNode, inline: Inline, ctx: Ctx) {
            for ((tr, _) in rowsOf(node)) {
                val runs = ArrayList<MRun>()
                for ((index, cell) in cellsOf(tr).withIndex()) {
                    val paras = convertCell(cell, inline, ctx)
                    if (index > 0 && runs.isNotEmpty()) runs += MRun(" · ", false, false, false, false, null, null, null)
                    paras.forEachIndexed { p, para ->
                        if (p > 0) runs += MRun(" ", false, false, false, false, null, null, null)
                        runs += para.runs
                    }
                }
                if (runs.any { it.text.isNotBlank() }) {
                    blocks += MPara(ctx.align, InfoList.NONE, 0, keepBlank = false).also { it.runs += runs }
                }
            }
        }
    }

    private val whitespace = Regex("""[\t\r\n\u000C ]+""")
    private val numberMarker = Regex("""^\(?([0-9]{1,3}|[a-zA-Z]{1,2}|[ivxlcdmIVXLCDM]{1,6})[.)]$""")

    private fun markerKind(marker: String): InfoList =
        if (numberMarker.matches(marker.replace('\u00A0', ' ').trim())) InfoList.NUMBER else InfoList.BULLET

    private fun listKind(type: String?): InfoList? = when (type?.trim()?.lowercase()) {
        null, "" -> null
        "disc", "circle", "square", "none" -> InfoList.BULLET
        else -> InfoList.NUMBER
    }

    private fun alignOf(node: HtmlNode): InfoAlign? = when ((node.css["text-align"] ?: node.attrs["align"])?.trim()?.lowercase()) {
        "center" -> InfoAlign.C
        "right", "end" -> InfoAlign.R
        "justify" -> InfoAlign.J
        "left", "start" -> InfoAlign.L
        else -> null
    }

    private fun headingOf(node: HtmlNode): Int {
        val cls = node.attrs["class"].orEmpty()
        return when {
            cls.contains("MsoTitle", ignoreCase = true) -> TITLE
            cls.contains("MsoSubtitle", ignoreCase = true) -> SUBTITLE
            node.name.length == 2 && node.name[0] == 'h' -> node.name[1].digitToIntOrNull() ?: 0
            else -> 0
        }
    }

    private fun headingMinPx(level: Int): Int? = when (level) {
        TITLE -> 28
        1 -> 24
        2, SUBTITLE -> 20
        3 -> 18
        4, 5, 6 -> BODY_PX
        else -> null
    }

    fun snap(px: Double): Int = SIZE_GRID.minWith(compareBy<Int> { abs(it - px) }.thenBy { it })

    // ---- final pass ----------------------------------------------------------------------

    private fun paragraphsOf(blocks: List<Any>): List<MPara> = blocks.flatMap {
        when (it) {
            is MPara -> listOf(it)
            is MTable -> it.rows.flatten().flatten()
            else -> emptyList()
        }
    }

    private fun finalize(blocks: List<Any>, exact: Boolean): List<InfoBlock> {
        if (exact) return blocks.map { toBlock(it, exact = true) }
        val paragraphs = paragraphsOf(blocks)
        // The size most of the text has becomes body text; the others keep their ratio to it.
        val weight = HashMap<Double, Int>()
        for (para in paragraphs) {
            if (para.heading != 0) continue
            for (run in para.runs) run.px?.let { weight[it] = (weight[it] ?: 0) + run.text.trim().length }
        }
        val base = weight.maxByOrNull { it.value }?.key
        for (para in paragraphs) {
            for (run in para.runs) {
                val px = run.px ?: continue
                run.px = if (base == null || base <= 0.0) px else px * BODY_PX / base
            }
        }
        return tidy(blocks.map { toBlock(it, exact = false) })
    }

    private fun runsOf(para: MPara, exact: Boolean): List<InfoRun> {
        val min = headingMinPx(para.heading)
        return InfoDoc.mergeRuns(
            para.runs.map { run ->
                var size = run.px?.let { if (exact) it.roundToInt() else snap(it) }
                if (min != null) size = max(size ?: BODY_PX, min)
                InfoRun(
                    text = run.text,
                    b = run.b || min != null,
                    i = run.i,
                    u = run.u,
                    s = run.s,
                    size = size?.takeIf { it != BODY_PX },
                    color = run.color,
                    link = run.link,
                )
            },
        )
    }

    private fun toBlock(block: Any, exact: Boolean): InfoBlock = when (block) {
        is MTable -> InfoBlock(
            t = InfoBlock.TABLE,
            header = block.header,
            widths = block.widths,
            rows = block.rows.map { row -> row.map { cell -> InfoCell(tidy(cell.map { toBlock(it, exact) })) } },
        )
        else -> (block as MPara).let { InfoBlock(align = it.align, list = it.list, runs = runsOf(it, exact)) }
    }

    /** No blank block at either end, never two blank paragraphs in a row. */
    private fun tidy(blocks: List<InfoBlock>): List<InfoBlock> {
        val out = ArrayList<InfoBlock>(blocks.size)
        for (block in blocks) {
            val blankParagraph = !block.isTable && block.isBlank
            if (blankParagraph && (out.isEmpty() || out.last().let { !it.isTable && it.isBlank })) continue
            out += if (blankParagraph) InfoBlock(align = block.align) else block
        }
        while (out.isNotEmpty() && !out.last().isTable && out.last().isBlank) out.removeAt(out.lastIndex)
        return out
    }
}

/** CSS lengths and font sizes, in px. */
internal object CssValues {
    private val number = Regex("""^([0-9]*\.?[0-9]+)\s*(px|pt|pc|em|rem|%|cm|mm|in|\*)?$""")

    fun fontPx(value: String?, parentPx: Double): Double? {
        val v = value?.trim()?.lowercase()?.removeSuffix("!important")?.trim() ?: return null
        when (v) {
            "xx-small" -> return 9.0
            "x-small" -> return 10.0
            "small" -> return 13.0
            "medium" -> return 16.0
            "large" -> return 18.0
            "x-large" -> return 24.0
            "xx-large" -> return 32.0
            "smaller" -> return parentPx / 1.2
            "larger" -> return parentPx * 1.2
        }
        val m = number.find(v) ?: return null
        val n = m.groupValues[1].toDoubleOrNull() ?: return null
        val px = when (m.groupValues[2]) {
            "pt" -> n * 4.0 / 3.0
            "pc" -> n * 16.0
            "em" -> n * parentPx
            "rem" -> n * 16.0
            "%" -> n * parentPx / 100.0
            "cm" -> n * 96.0 / 2.54
            "mm" -> n * 96.0 / 25.4
            "in" -> n * 96.0
            else -> n
        }
        return px.takeIf { it in 4.0..200.0 }
    }

    /** `<font size>`: 1 to 7, or +n / -n around 3. */
    fun fontTagPx(value: String?): Double? {
        val v = value?.trim() ?: return null
        val n = when {
            v.startsWith("+") -> 3 + (v.substring(1).toIntOrNull() ?: return null)
            v.startsWith("-") -> 3 - (v.substring(1).toIntOrNull() ?: return null)
            else -> v.toIntOrNull() ?: return null
        }
        return when (min(7, max(1, n))) {
            1 -> 10.0
            2 -> 13.0
            3 -> 16.0
            4 -> 18.0
            5 -> 24.0
            6 -> 32.0
            else -> 48.0
        }
    }

    /** A width as a bare number (px, pt, %, `128*`): only ratios between columns matter. */
    fun lengthNumber(value: String?): Double? {
        val v = value?.trim()?.lowercase() ?: return null
        val m = number.find(v) ?: return null
        val n = m.groupValues[1].toDoubleOrNull() ?: return null
        return when (m.groupValues[2]) {
            "pt" -> n * 4.0 / 3.0
            "cm" -> n * 96.0 / 2.54
            "mm" -> n * 96.0 / 25.4
            "in" -> n * 96.0
            else -> n
        }.takeIf { it > 0.0 }
    }
}

/** Pasted colours: real colours stay, black, white and greys become the default text colour. */
object RichColors {
    private val named = mapOf(
        "black" to "#000000", "white" to "#ffffff", "red" to "#ff0000", "green" to "#008000",
        "blue" to "#0000ff", "yellow" to "#ffff00", "orange" to "#ffa500", "purple" to "#800080",
        "gray" to "#808080", "grey" to "#808080", "silver" to "#c0c0c0", "maroon" to "#800000",
        "navy" to "#000080", "teal" to "#008080", "olive" to "#808000", "lime" to "#00ff00",
        "aqua" to "#00ffff", "cyan" to "#00ffff", "fuchsia" to "#ff00ff", "magenta" to "#ff00ff",
    )
    private val hex = Regex("""^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$""")
    private val functional = Regex("""^rgba?\((.*)\)$""")

    /** `#rrggbb`, or null for the default colour (also for anything unreadable). */
    fun normalize(css: String?): String? {
        val v = css?.trim()?.lowercase()?.removeSuffix("!important")?.trim() ?: return null
        val rgba = parse(named[v] ?: v) ?: return null
        val (r, g, b, a) = rgba
        if (a < 0.5) return null
        val maxC = max(r, max(g, b)) / 255.0
        val minC = min(r, min(g, b)) / 255.0
        val l = (maxC + minC) / 2
        val s = if (maxC == minC) 0.0 else (maxC - minC) / (1 - abs(2 * l - 1))
        if (s < 0.15 || l > 0.92 || l < 0.12) return null
        return "#" + listOf(r, g, b).joinToString("") { it.toString(16).padStart(2, '0') }
    }

    private data class Rgba(val r: Int, val g: Int, val b: Int, val a: Double)

    private fun parse(v: String): Rgba? {
        hex.find(v)?.let { m ->
            val h = m.groupValues[1]
            return when (h.length) {
                3 -> Rgba(h.substring(0, 1).repeat(2).toInt(16), h.substring(1, 2).repeat(2).toInt(16), h.substring(2, 3).repeat(2).toInt(16), 1.0)
                6 -> Rgba(h.substring(0, 2).toInt(16), h.substring(2, 4).toInt(16), h.substring(4, 6).toInt(16), 1.0)
                else -> Rgba(h.substring(0, 2).toInt(16), h.substring(2, 4).toInt(16), h.substring(4, 6).toInt(16), h.substring(6, 8).toInt(16) / 255.0)
            }
        }
        val inner = functional.find(v)?.groupValues?.get(1) ?: return null
        val parts = inner.split(',', ' ', '/').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 3) return null
        fun channel(p: String): Int? =
            if (p.endsWith("%")) p.removeSuffix("%").toDoubleOrNull()?.let { (it * 2.55).roundToInt() }
            else p.toDoubleOrNull()?.roundToInt()
        val r = channel(parts[0]) ?: return null
        val g = channel(parts[1]) ?: return null
        val b = channel(parts[2]) ?: return null
        val a = parts.getOrNull(3)?.let { p ->
            if (p.endsWith("%")) p.removeSuffix("%").toDoubleOrNull()?.div(100) else p.toDoubleOrNull()
        } ?: 1.0
        return Rgba(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255), a)
    }
}
