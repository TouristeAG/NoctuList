package com.eventmanager.app.utils.guestlistpdf

import com.eventmanager.app.data.guestlist.GuestListEntry
import com.eventmanager.app.data.guestlist.GuestListEntryKind
import com.eventmanager.app.data.guestlist.GuestListTotals
import com.eventmanager.app.data.guestlist.GuestListValidity
import java.text.Normalizer
import kotlin.math.PI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class GuestListPdfPalette(
    val background: Int,
    /** The large "Guestlist" heading on page 1. */
    val title: Int,
    val text: Int,
    val muted: Int,
    val subtle: Int,
    val line: Int,
    val lineStrong: Int,
    val primary: Int,
    /** Topography colours (--topo-0..3), alpha already multiplied (0.75 light, 0.6 dark). */
    val topo: List<Int>,
) {
    companion object {
        val Light = GuestListPdfPalette(
            background = 0xFFFFFFFF.toInt(),
            title = 0xFF151B23.toInt(),
            text = 0xFF151B23.toInt(),
            muted = 0xFF3D4A57.toInt(),
            subtle = 0xFF667788.toInt(),
            line = 0x3D667788,
            lineStrong = 0xFFBECBD8.toInt(),
            primary = 0xFFE84A2A.toInt(),
            topo = listOf(0x39E84A2A, 0x414F7FA8, 0x2AB35D4A, 0x5078AAD6),
        )
        val Dark = GuestListPdfPalette(
            background = 0xFF0A1018.toInt(),
            title = 0xFFDCE7F3.toInt(),
            text = 0xFFDCE7F3.toInt(),
            muted = 0xFFB9C9D9.toInt(),
            subtle = 0xFF8799AB.toInt(),
            line = 0x388799AB,
            lineStrong = 0xFF334353.toInt(),
            primary = 0xFFFFB59F.toInt(),
            topo = listOf(0x54FFB59F, 0x4DA8D2F3, 0x3DE1B1A7, 0x6B1E658F),
        )
    }
}

enum class GuestListGrouping { ALPHABETICAL, BY_TYPE }

data class GuestListPdfOptions(
    val title: String,
    val venueLabel: String,
    val startDay: LocalDate,
    val endDay: LocalDate,
    val generatedAtMillis: Long,
    val grouping: GuestListGrouping = GuestListGrouping.ALPHABETICAL,
    val compact: Boolean = false,
    val checkboxes: Boolean = false,
    val blankLines: Int = 5,
    val topography: Boolean = true,
    val palette: GuestListPdfPalette = GuestListPdfPalette.Light,
    val showUniqueCount: Boolean = true,
    val locale: Locale,
    /** 0, 1 or 2 logos, in display order, drawn left of the title on page 1. */
    val logos: List<PdfLogo> = emptyList(),
    /** 1, 2 or 3; other values are clamped. */
    val columns: Int = 2,
    /** Off: no type text, no symbols, no breakdown in the totals, A-Z only. */
    val showType: Boolean = true,
)

/** A readable PNG and its pixel size. */
data class PdfLogo(val png: ByteArray, val size: PdfImageSize) {
    override fun equals(other: Any?): Boolean = other is PdfLogo && size == other.size && png.contentEquals(other.png)

    override fun hashCode(): Int = size.hashCode() * 31 + png.contentHashCode()
}

/** Already translated templates; `%s` / `%d` are filled in by the layout. */
data class GuestListPdfLabels(
    val heading: String,
    val colName: String,
    val colType: String,
    val colPlusOnes: String,
    val colValidity: String,
    val colRemarks: String,
    val volunteer: String,
    val guest: String,
    val listPrefix: String,
    val onlyDay: String,
    val untilDay: String,
    val fromDay: String,
    val entriesLeftOne: String,
    val entriesLeftMany: String,
    /** "Personne sur la liste" */
    val nobodyOnList: String,
    /** "%s sur la liste", %s = "3 bénévoles" */
    val onList: String,
    /** "%1$s sur la liste : %2$s et %3$s" */
    val onListBreakdown: String,
    val people: String,
    val peopleOne: String,
    val companionsOne: String,
    val companionsMany: String,
    /** "%1$s, soit %2$d entrées au maximum" */
    val maxEntries: String,
    /** "(+%d)", written after the name when there are no checkboxes. */
    val plusOnesInline: String,
    val volunteers: String,
    val volunteersOne: String,
    val guests: String,
    val guestsOne: String,
    val generatedOn: String,
    val periodRange: String,
    val sectionVolunteers: String,
    val sectionPermanent: String,
    val sectionTemporary: String,
    val sectionExternal: String,
    /** Legend words next to the 3-column symbols. */
    val legendVolunteer: String,
    val legendTemporary: String,
    val legendExternal: String,
    /** "%d entr.", unique entries in 3 columns. */
    val entriesShort: String,
    /** "au %s", days from the start of the period up to %s, in 3 columns (Nunito has no arrow). */
    val shortUntil: String,
    /** "dès %s", days from %s to the end of the period, in 3 columns. */
    val shortFrom: String,
)

object GuestListPdfLayout {
    const val PAGE_WIDTH = 595f
    const val PAGE_HEIGHT = 842f

    const val SECTION_SIZE = 8.6f

    private const val MARGIN_SIDE = 46f
    private const val MARGIN_TOP = 44f
    private const val MARGIN_BOTTOM = 40f
    private const val ROW_HEIGHT = 19.5f
    private const val ROW_HEIGHT_COMPACT = 15.75f
    private const val SEPARATOR_HEIGHT = 18f

    private const val COL_CHECK = 22.5f
    private const val COL_TYPE = 112.5f
    private const val COL_PLUS = 46.5f
    private const val COL_VALIDITY = 99f
    private const val COL_REMARKS = 112.5f
    private const val CELL_PADDING = 6f

    private const val TITLE_SIZE = 25.5f
    private const val VENUE_TITLE_SIZE = 11.25f
    private const val TOTALS_SIZE = 8.6f
    private const val TOTALS_LINE_GAP = 12f
    private const val HEADER_SIZE = 6.75f
    private const val ROW_SIZE = 9f
    private const val TYPE_SIZE = 8.25f
    private const val SMALL_SIZE = 7.9f
    private const val FOOTER_SIZE = 7.1f
    private const val INFO_SIZE = 8.6f
    private const val CHECK_SIZE = 8.25f
    private const val CHECK_GAP = 3f
    private const val MAX_PLUS_BOXES = 4

    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN_SIDE
    private const val RIGHT_EDGE = PAGE_WIDTH - MARGIN_SIDE
    private const val FOOTER_BASELINE = PAGE_HEIGHT - MARGIN_BOTTOM
    private const val CONTENT_BOTTOM = FOOTER_BASELINE - 12f
    private const val HEADER_ROW_HEIGHT = 14f
    private const val HEADER_GAP = 12f

    private const val LOGO_HEIGHT = 40f
    private const val LOGO_MAX_WIDTH = 90f
    private const val LOGO_GAP = 8f
    private const val LOGO_TITLE_GAP = 10f
    /** Space between the bottom of the logos and the top of the first totals line. */
    private const val LOGO_TOTALS_GAP = 6f

    // Columns (§ 12): 2 and 3 columns share the gutter; sizes per layout.
    private const val GUTTER = 18f
    private const val COLUMNS_TOP_GAP = 2f
    private const val ROW2_HEIGHT = 15f
    private const val ROW2_HEIGHT_TWO_LINES = 23f
    private const val SEPARATOR2_HEIGHT = 16f
    private const val NAME2_SIZE = 8.8f
    private const val TYPE2_SIZE = 7.5f
    private const val LINE2_SIZE = 7.2f
    private const val LINE2_INDENT = 8f
    private const val LINE2_OFFSET = 9f
    private const val ROW3_HEIGHT = 14f
    private const val SEPARATOR3_HEIGHT = 15f
    private const val NAME3_SIZE = 8.5f
    private const val VALIDITY3_SIZE = 7f
    private const val SMALL_BOX = 7f
    private const val SMALL_BOX_GAP = 4f
    private const val SYMBOL_COLUMN = 9f
    private const val LEGEND_SIZE = 7.5f
    private const val LEGEND_GAP = 14f
    private const val RIGHT_TEXT_GAP = 6f

    private val ZONE = ZoneId.of("Europe/Zurich")
    private const val SEP = " · "

    /** Name column width: the +1 column only exists with checkboxes (without it the width goes to the name). */
    fun nameColumnWidth(checkboxes: Boolean): Float =
        CONTENT_WIDTH - COL_TYPE - COL_VALIDITY - COL_REMARKS - (if (checkboxes) COL_CHECK + COL_PLUS else 0f)

    /** One line, or two when there are +1: who is on the list, then how many entries at most. */
    fun totalsLines(totals: GuestListTotals, labels: GuestListPdfLabels, showType: Boolean = true): List<String> {
        fun people(n: Int) = if (n == 1) labels.peopleOne else fill(labels.people, n)
        fun volunteers(n: Int) = if (n == 1) labels.volunteersOne else fill(labels.volunteers, n)
        fun guests(n: Int) = if (n == 1) labels.guestsOne else fill(labels.guests, n)
        if (totals.people <= 0) return listOf(labels.nobodyOnList)
        val first = when {
            !showType -> fill(labels.onList, people(totals.people))
            totals.guests == 0 -> fill(labels.onList, volunteers(totals.volunteers))
            totals.volunteers == 0 -> fill(labels.onList, guests(totals.guests))
            else -> fill(labels.onListBreakdown, people(totals.people), volunteers(totals.volunteers), guests(totals.guests))
        }
        if (totals.plusOnes <= 0) return listOf(first)
        val companions = if (totals.plusOnes == 1) labels.companionsOne else fill(labels.companionsMany, totals.plusOnes)
        return listOf(first, fill(labels.maxEntries, companions, totals.people + totals.plusOnes))
    }

    private sealed interface Item {
        data class Separator(val label: String) : Item
        data class Row(val entry: GuestListEntry) : Item
        data object Blank : Item
    }

    fun layout(
        entries: List<GuestListEntry>,
        totals: GuestListTotals,
        options: GuestListPdfOptions,
        labels: GuestListPdfLabels,
        measurer: PdfTextMeasurer,
    ): List<PdfPage> {
        // Section titles would show the type: without it the list is always A-Z.
        val o = if (options.showType) options else options.copy(grouping = GuestListGrouping.ALPHABETICAL)
        val columns = o.columns.coerceIn(1, 3)
        val pageOps = if (columns == 1) tablePages(entries, totals, o, labels, measurer)
        else columnPages(entries, totals, o, labels, measurer, columns)

        val palette = o.palette
        val total = pageOps.size
        return pageOps.mapIndexed { i, content ->
            val all = ArrayList<PdfOp>(content.size + 1)
            if (o.topography) all += topographyBackgroundOps(i, palette)
            all += content
            all += PdfOp.Text(RIGHT_EDGE, FOOTER_BASELINE, "${i + 1} / $total", PdfWeight.REGULAR, FOOTER_SIZE, palette.subtle, alignRight = true)
            PdfPage(palette.background, all)
        }
    }

    /** One column: the table with headers (§ 8, § 11). */
    private fun tablePages(
        entries: List<GuestListEntry>,
        totals: GuestListTotals,
        options: GuestListPdfOptions,
        labels: GuestListPdfLabels,
        measurer: PdfTextMeasurer,
    ): List<List<PdfOp>> {
        val palette = options.palette
        val rowH = if (options.compact) ROW_HEIGHT_COMPACT else ROW_HEIGHT
        val items = buildItems(entries, options, labels)
        val showValidity = entries.any { validityText(it.validity, options, labels).isNotEmpty() }
        val columns = Columns(options.checkboxes, showValidity, options.showType)

        val pageOps = mutableListOf<MutableList<PdfOp>>()
        var ops = mutableListOf<PdfOp>()
        var y = 0f
        var rowsOnPage = 0

        fun startPage() {
            ops = mutableListOf()
            pageOps += ops
            rowsOnPage = 0
            val first = pageOps.size == 1
            y = if (first) {
                firstPageHeader(ops, totals, options, labels, palette, measurer)
            } else {
                continuationHeader(ops, options, labels, palette, measurer)
            }
            y = columnHeader(ops, y, columns, labels, palette, options.locale)
        }
        startPage()

        items.forEachIndexed { index, item ->
            val height = if (item is Item.Separator) SEPARATOR_HEIGHT else rowH
            // A separator must be followed by at least one row on the same page.
            val needed = if (item is Item.Separator) height + rowH else height
            if (y + needed > CONTENT_BOTTOM && rowsOnPage > 0) startPage()
            when (item) {
                is Item.Separator -> drawSeparator(ops, item.label, y, palette)
                is Item.Row -> drawRow(ops, item.entry, y, rowH, columns, options, labels, palette, measurer)
                Item.Blank -> drawBlank(ops, y, rowH, palette)
            }
            y += height
            rowsOnPage++
        }
        return pageOps
    }

    /**
     * 2 or 3 columns (§ 12): no column headers, filled top to bottom then left to right. An entry
     * is never split and a separator is never the last item of a column.
     */
    private fun columnPages(
        entries: List<GuestListEntry>,
        totals: GuestListTotals,
        options: GuestListPdfOptions,
        labels: GuestListPdfLabels,
        measurer: PdfTextMeasurer,
        columns: Int,
    ): List<List<PdfOp>> {
        val palette = options.palette
        val three = columns == 3
        val colW = columnWidth(columns)
        val items = buildItems(entries, options, labels)
        val singleH = if (three) ROW3_HEIGHT else ROW2_HEIGHT
        val separatorH = if (three) SEPARATOR3_HEIGHT else SEPARATOR2_HEIGHT

        fun heightOf(item: Item): Float = when (item) {
            is Item.Separator -> separatorH
            is Item.Row -> if (!three && secondLine(item.entry, options, labels).isNotEmpty()) ROW2_HEIGHT_TWO_LINES else singleH
            Item.Blank -> singleH
        }

        val legend = if (three && options.showType) {
            TypeSymbol.entries.filter { s -> entries.any { symbolOf(it) == s } }
        } else {
            emptyList()
        }

        class Page(val ops: MutableList<PdfOp>, val top: Float) {
            var lastColumn = 0
            /** Bottom of the last item drawn in each column. */
            val columnEnds = FloatArray(columns)
            /** A column the flow has left is full: its gutter line runs to the content bottom. */
            val full = BooleanArray(columns)
        }

        val pages = mutableListOf<Page>()
        lateinit var page: Page
        var column = 0
        var y = 0f
        var itemsInColumn = 0

        fun startPage() {
            val ops = mutableListOf<PdfOp>()
            val headerBottom = if (pages.isEmpty()) {
                firstPageHeader(ops, totals, options, labels, palette, measurer, legend)
            } else {
                continuationHeader(ops, options, labels, palette, measurer)
            }
            page = Page(ops, headerBottom + COLUMNS_TOP_GAP)
            pages += page
            column = 0
            y = page.top
            itemsInColumn = 0
        }

        fun nextColumn() {
            page.full[column] = true
            if (column + 1 < columns) {
                column++
                y = page.top
                itemsInColumn = 0
            } else {
                startPage()
            }
        }
        startPage()

        items.forEachIndexed { index, item ->
            val height = heightOf(item)
            // A separator needs the next item in the same column.
            val needed = if (item is Item.Separator) height + (items.getOrNull(index + 1)?.let(::heightOf) ?: 0f) else height
            if (y + needed > CONTENT_BOTTOM && itemsInColumn > 0) nextColumn()
            val x = MARGIN_SIDE + column * (colW + GUTTER)
            val ops = page.ops
            when (item) {
                is Item.Separator -> {
                    val label = ellipsize(item.label, colW, PdfWeight.BOLD, SECTION_SIZE, measurer)
                    ops += PdfOp.Text(x, y + height - 5f, label, PdfWeight.BOLD, SECTION_SIZE, palette.primary)
                }
                is Item.Row ->
                    if (three) drawRow3(ops, item.entry, x, y, colW, options, labels, measurer)
                    else drawRow2(ops, item.entry, x, y, height, colW, options, labels, measurer)
                Item.Blank -> ops += PdfOp.Line(x, y + height, x + colW, y + height, 0.5f, palette.line)
            }
            y += height
            itemsInColumn++
            page.lastColumn = column
            page.columnEnds[column] = y
        }

        // A thin line in the middle of each gutter, beside every column that has content, down to
        // the bottom of the shorter of its two columns (a full column counts as reaching the bottom).
        return pages.map { p ->
            fun bottom(c: Int) = if (p.full[c]) CONTENT_BOTTOM else p.columnEnds[c]
            for (c in 1..p.lastColumn) {
                val gx = MARGIN_SIDE + c * (colW + GUTTER) - GUTTER / 2f
                p.ops += PdfOp.Line(gx, p.top, gx, minOf(bottom(c - 1), bottom(c)), 0.5f, palette.line)
            }
            p.ops
        }
    }

    private fun columnWidth(columns: Int): Float = (CONTENT_WIDTH - GUTTER * (columns - 1)) / columns

    /** Contour lines drawn behind the content; each page gets its own pattern. */
    private fun topographyBackgroundOps(pageIndex: Int, palette: GuestListPdfPalette): List<PdfOp> =
        GuestListPdfTopo.contours(11 + 18 * pageIndex, PAGE_WIDTH, PAGE_HEIGHT, palette)

    /** A dropped validity or type column gives its width to the remarks column. */
    private class Columns(checkboxes: Boolean, showValidity: Boolean, showType: Boolean) {
        val checkX: Float? = if (checkboxes) MARGIN_SIDE else null
        val nameX = MARGIN_SIDE + (if (checkboxes) COL_CHECK else 0f)
        val nameW = nameColumnWidth(checkboxes)
        val plusX: Float? = if (checkboxes) nameX + nameW else null
        private val afterName = nameX + nameW + (if (checkboxes) COL_PLUS else 0f)
        val typeX: Float? = if (showType) afterName else null
        private val afterType = afterName + (if (showType) COL_TYPE else 0f)
        val validityX: Float? = if (showValidity) afterType else null
        val remarksX = afterType + (if (showValidity) COL_VALIDITY else 0f)
        val remarksW = RIGHT_EDGE - remarksX
    }

    // ---- items ----

    private fun buildItems(entries: List<GuestListEntry>, options: GuestListPdfOptions, labels: GuestListPdfLabels): List<Item> {
        val sorted = entries.sortedBy { sortKey(it.name) }
        val items = mutableListOf<Item>()
        when (options.grouping) {
            GuestListGrouping.ALPHABETICAL -> {
                sorted.groupBy { letterOf(it.name) }.forEach { (letter, group) ->
                    items += Item.Separator(letter)
                    group.forEach { items += Item.Row(it) }
                }
            }
            GuestListGrouping.BY_TYPE -> {
                val sections = listOf(
                    GuestListEntryKind.VOLUNTEER to labels.sectionVolunteers,
                    GuestListEntryKind.PERMANENT_GUEST to labels.sectionPermanent,
                    GuestListEntryKind.TEMPORARY_GUEST to labels.sectionTemporary,
                    GuestListEntryKind.EXTERNAL to labels.sectionExternal,
                )
                for ((kind, name) in sections) {
                    val group = sorted.filter { it.kind == kind }
                    if (group.isEmpty()) continue
                    items += Item.Separator("$name$SEP${group.size}")
                    group.forEach { items += Item.Row(it) }
                }
            }
        }
        repeat(options.blankLines.coerceAtLeast(0)) { items += Item.Blank }
        return items
    }

    private fun sortKey(name: String): String = stripAccents(name).lowercase()

    private fun letterOf(name: String): String {
        val c = stripAccents(name.trim()).firstOrNull() ?: return "#"
        return if (c.isLetter()) c.uppercaseChar().toString() else "#"
    }

    private fun stripAccents(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

    // ---- headers ----

    private fun firstPageHeader(
        ops: MutableList<PdfOp>,
        totals: GuestListTotals,
        options: GuestListPdfOptions,
        labels: GuestListPdfLabels,
        palette: GuestListPdfPalette,
        m: PdfTextMeasurer,
        legend: List<TypeSymbol> = emptyList(),
    ): Float {
        // Right block first: it gets at most 45% of the width, the left block takes the rest.
        val venueSize = INFO_SIZE + 0.4f
        val rightMax = CONTENT_WIDTH * 0.45f
        val venue = ellipsize(options.venueLabel, rightMax, PdfWeight.SEMIBOLD, venueSize, m)
        val period = ellipsize(periodText(options, labels), rightMax, PdfWeight.REGULAR, INFO_SIZE, m)
        val generated = ellipsize(fill(labels.generatedOn, generatedText(options)), rightMax, PdfWeight.REGULAR, INFO_SIZE, m)
        val rightWidth = maxOf(
            if (venue.isNotBlank()) m.width(venue, PdfWeight.SEMIBOLD, venueSize) else 0f,
            m.width(period, PdfWeight.REGULAR, INFO_SIZE),
            m.width(generated, PdfWeight.REGULAR, INFO_SIZE),
        )
        val leftMax = CONTENT_WIDTH - rightWidth - HEADER_GAP

        // Logos first, top aligned with the title block; the title block moves right by their width.
        var logoX = MARGIN_SIDE
        var logoBottom = 0f
        for (logo in options.logos) {
            val (w, h) = logoBox(logo.size) ?: continue
            if (logoX > MARGIN_SIDE) logoX += LOGO_GAP
            ops += PdfOp.Image(logoX, MARGIN_TOP, w, h, logo.png)
            logoX += w
            logoBottom = maxOf(logoBottom, MARGIN_TOP + h)
        }
        val titleX = if (logoX > MARGIN_SIDE) logoX + LOGO_TITLE_GAP else MARGIN_SIDE
        val titleMax = leftMax - (titleX - MARGIN_SIDE)

        var y = MARGIN_TOP + TITLE_SIZE * 0.78f
        ops += PdfOp.Text(titleX, y, ellipsize(labels.heading, titleMax, PdfWeight.EXTRABOLD, TITLE_SIZE, m), PdfWeight.EXTRABOLD, TITLE_SIZE, palette.title)

        var infoY = MARGIN_TOP + INFO_SIZE
        if (venue.isNotBlank()) {
            ops += PdfOp.Text(RIGHT_EDGE, infoY, venue, PdfWeight.SEMIBOLD, venueSize, palette.text, alignRight = true)
            infoY += 12f
        }
        ops += PdfOp.Text(RIGHT_EDGE, infoY, period, PdfWeight.REGULAR, INFO_SIZE, palette.muted, alignRight = true)
        infoY += 12f
        ops += PdfOp.Text(RIGHT_EDGE, infoY, generated, PdfWeight.REGULAR, INFO_SIZE, palette.subtle, alignRight = true)

        if (options.title.isNotBlank()) {
            y += 18f
            ops += PdfOp.Text(titleX, y, ellipsize(options.title, titleMax, PdfWeight.SEMIBOLD, VENUE_TITLE_SIZE, m), PdfWeight.SEMIBOLD, VENUE_TITLE_SIZE, palette.muted)
        }
        y += 17f
        // Logos can be taller than the title block: the totals start below them.
        if (logoBottom > 0f) y = maxOf(y, logoBottom + LOGO_TOTALS_GAP + TOTALS_SIZE)
        // A totals line level with the right block (no event title) must stop before it.
        val rightBlockBottom = infoY + INFO_SIZE * 0.3f
        totalsLines(totals, labels, options.showType).forEachIndexed { i, line ->
            if (i > 0) y += TOTALS_LINE_GAP
            val maxWidth = if (y - TOTALS_SIZE < rightBlockBottom) leftMax else CONTENT_WIDTH
            ops += PdfOp.Text(MARGIN_SIDE, y, ellipsize(line, maxWidth, PdfWeight.REGULAR, TOTALS_SIZE, m), PdfWeight.REGULAR, TOTALS_SIZE, palette.muted)
        }
        if (legend.isNotEmpty()) {
            y += TOTALS_LINE_GAP
            val maxWidth = if (y - LEGEND_SIZE < rightBlockBottom) leftMax else CONTENT_WIDTH
            drawLegend(ops, legend, y, MARGIN_SIDE + maxWidth, labels, palette, m)
        }
        return maxOf(y, infoY) + 16f
    }

    /** 40 pt high, width from the ratio; past 90 pt wide the width is capped and the height follows. */
    private fun logoBox(size: PdfImageSize): Pair<Float, Float>? {
        if (size.width <= 0 || size.height <= 0) return null
        val width = LOGO_HEIGHT * size.width / size.height
        return if (width <= LOGO_MAX_WIDTH) width to LOGO_HEIGHT
        else LOGO_MAX_WIDTH to LOGO_HEIGHT * LOGO_MAX_WIDTH / width
    }

    private fun continuationHeader(
        ops: MutableList<PdfOp>,
        options: GuestListPdfOptions,
        labels: GuestListPdfLabels,
        palette: GuestListPdfPalette,
        m: PdfTextMeasurer,
    ): Float {
        val y = MARGIN_TOP + VENUE_TITLE_SIZE
        val right = ellipsize(joinNonBlank(options.venueLabel, periodText(options, labels)), CONTENT_WIDTH * 0.45f, PdfWeight.REGULAR, INFO_SIZE, m)
        val rightWidth = m.width(right, PdfWeight.REGULAR, INFO_SIZE)
        val left = ellipsize(joinNonBlank(labels.heading, options.title), CONTENT_WIDTH - rightWidth - HEADER_GAP, PdfWeight.SEMIBOLD, VENUE_TITLE_SIZE, m)
        ops += PdfOp.Text(MARGIN_SIDE, y, left, PdfWeight.SEMIBOLD, VENUE_TITLE_SIZE, palette.text)
        ops += PdfOp.Text(RIGHT_EDGE, y, right, PdfWeight.REGULAR, INFO_SIZE, palette.muted, alignRight = true)
        return y + 14f
    }

    private fun columnHeader(
        ops: MutableList<PdfOp>,
        top: Float,
        c: Columns,
        labels: GuestListPdfLabels,
        palette: GuestListPdfPalette,
        locale: Locale,
    ): Float {
        val baseline = top + 8f
        fun head(x: Float, s: String) {
            ops += PdfOp.Text(x, baseline, s.uppercase(locale), PdfWeight.BOLD, HEADER_SIZE, palette.subtle)
        }
        head(c.nameX, labels.colName)
        c.plusX?.let { head(it, labels.colPlusOnes) }
        c.typeX?.let { head(it, labels.colType) }
        c.validityX?.let { head(it, labels.colValidity) }
        head(c.remarksX, labels.colRemarks)
        val lineY = top + HEADER_ROW_HEIGHT - 2f
        ops += PdfOp.Line(MARGIN_SIDE, lineY, RIGHT_EDGE, lineY, 0.9f, palette.lineStrong)
        return top + HEADER_ROW_HEIGHT
    }

    // ---- rows ----

    private fun drawSeparator(ops: MutableList<PdfOp>, label: String, top: Float, palette: GuestListPdfPalette) {
        ops += PdfOp.Text(MARGIN_SIDE, top + SEPARATOR_HEIGHT - 5f, label, PdfWeight.BOLD, SECTION_SIZE, palette.primary)
    }

    private fun drawBlank(ops: MutableList<PdfOp>, top: Float, rowH: Float, palette: GuestListPdfPalette) {
        val y = top + rowH
        ops += PdfOp.Line(MARGIN_SIDE, y, RIGHT_EDGE, y, 0.5f, palette.line)
    }

    private fun drawRow(
        ops: MutableList<PdfOp>,
        e: GuestListEntry,
        top: Float,
        rowH: Float,
        c: Columns,
        options: GuestListPdfOptions,
        labels: GuestListPdfLabels,
        palette: GuestListPdfPalette,
        measurer: PdfTextMeasurer,
    ) {
        fun baseline(size: Float) = top + rowH / 2f + size * 0.35f

        fun cell(x: Float, width: Float, text: String, weight: PdfWeight, size: Float, color: Int) {
            if (text.isEmpty()) return
            val fitted = ellipsize(text, width - CELL_PADDING, weight, size, measurer)
            ops += PdfOp.Text(x, baseline(size), fitted, weight, size, color)
        }

        c.checkX?.let { drawBox(ops, it, top, rowH, 9f, palette) }
        if (e.plusOnes > 0 && c.plusX == null) {
            nameWithInlinePlusOnes(ops, e, c, labels, palette, measurer, baseline(ROW_SIZE))
        } else {
            cell(c.nameX, c.nameW, e.name, PdfWeight.BOLD, ROW_SIZE, palette.text)
        }

        c.typeX?.let { typeX ->
            val isVolunteer = typeIsVolunteer(e)
            cell(
                typeX, COL_TYPE, typeText(e, labels),
                if (isVolunteer) PdfWeight.BOLD else PdfWeight.REGULAR, TYPE_SIZE,
                if (isVolunteer) palette.primary else palette.muted,
            )
        }

        if (e.plusOnes > 0 && c.plusX != null) {
            if (e.plusOnes <= MAX_PLUS_BOXES) {
                for (i in 0 until e.plusOnes) {
                    drawBox(ops, c.plusX + i * (CHECK_SIZE + CHECK_GAP), top, rowH, CHECK_SIZE, palette)
                }
            } else {
                // More than fit in the column: show the count as text.
                cell(c.plusX, COL_PLUS, "+${e.plusOnes}", PdfWeight.REGULAR, TYPE_SIZE, palette.muted)
            }
        }

        c.validityX?.let {
            cell(it, COL_VALIDITY, validityText(e.validity, options, labels), PdfWeight.REGULAR, SMALL_SIZE, palette.muted)
        }
        cell(c.remarksX, c.remarksW, e.remark, PdfWeight.REGULAR, SMALL_SIZE, palette.subtle)

        val lineY = top + rowH
        ops += PdfOp.Line(MARGIN_SIDE, lineY, RIGHT_EDGE, lineY, 0.5f, palette.line)
    }

    /** "Name (+n)": the name is shortened first so the parenthesis always stays whole inside the column. */
    private fun nameWithInlinePlusOnes(
        ops: MutableList<PdfOp>,
        e: GuestListEntry,
        c: Columns,
        labels: GuestListPdfLabels,
        palette: GuestListPdfPalette,
        m: PdfTextMeasurer,
        baseline: Float,
    ) {
        val plus = fill(labels.plusOnesInline, e.plusOnes)
        val plusWidth = m.width(plus, PdfWeight.REGULAR, ROW_SIZE)
        val gap = m.width(" ", PdfWeight.REGULAR, ROW_SIZE)
        val name = ellipsize(e.name, c.nameW - CELL_PADDING - plusWidth - gap, PdfWeight.BOLD, ROW_SIZE, m)
        var x = c.nameX
        if (name.isNotEmpty()) {
            ops += PdfOp.Text(x, baseline, name, PdfWeight.BOLD, ROW_SIZE, palette.text)
            x += m.width(name, PdfWeight.BOLD, ROW_SIZE) + gap
        }
        ops += PdfOp.Text(x, baseline, plus, PdfWeight.REGULAR, ROW_SIZE, palette.muted)
    }

    private fun drawBox(ops: MutableList<PdfOp>, x: Float, top: Float, rowH: Float, size: Float, palette: GuestListPdfPalette) {
        ops += PdfOp.Rect(x, top + (rowH - size) / 2f, size, size, 1.5f, 0.75f, palette.lineStrong)
    }

    // ---- columns ----

    /** "validity · remark" under the name in 2 columns, or "" when the entry has neither. */
    private fun secondLine(e: GuestListEntry, options: GuestListPdfOptions, labels: GuestListPdfLabels): String =
        joinNonBlank(validityText(e.validity, options, labels), e.remark.trim())

    /** Box (when on) then the name and "(+n)"; the type on the right; validity and remark on a second line. */
    private fun drawRow2(
        ops: MutableList<PdfOp>,
        e: GuestListEntry,
        x: Float,
        top: Float,
        height: Float,
        colW: Float,
        options: GuestListPdfOptions,
        labels: GuestListPdfLabels,
        m: PdfTextMeasurer,
    ) {
        val palette = options.palette
        val right = x + colW
        val baseline = top + 10.5f
        var nameX = x
        if (options.checkboxes) {
            ops += PdfOp.Rect(x, top + (ROW2_HEIGHT - SMALL_BOX) / 2f, SMALL_BOX, SMALL_BOX, 1.2f, 0.75f, palette.lineStrong)
            nameX += SMALL_BOX + SMALL_BOX_GAP
        }
        var nameRight = right
        if (options.showType) {
            val isVolunteer = typeIsVolunteer(e)
            val weight = if (isVolunteer) PdfWeight.BOLD else PdfWeight.REGULAR
            val type = ellipsize(typeText(e, labels), colW * 0.4f, weight, TYPE2_SIZE, m)
            if (type.isNotEmpty()) {
                ops += PdfOp.Text(right, baseline, type, weight, TYPE2_SIZE, if (isVolunteer) palette.primary else palette.muted, alignRight = true)
                nameRight = right - m.width(type, weight, TYPE2_SIZE) - RIGHT_TEXT_GAP
            }
        }
        val plus = if (e.plusOnes > 0) fill(labels.plusOnesInline, e.plusOnes) else ""
        drawNameAndPlus(ops, e.name, plus, nameX, nameRight, baseline, NAME2_SIZE, palette, m)

        val second = secondLine(e, options, labels)
        if (second.isNotEmpty()) {
            val lineX = nameX + LINE2_INDENT
            val text = ellipsize(second, right - lineX, PdfWeight.REGULAR, LINE2_SIZE, m)
            if (text.isNotEmpty()) ops += PdfOp.Text(lineX, baseline + LINE2_OFFSET, text, PdfWeight.REGULAR, LINE2_SIZE, palette.subtle)
        }
        ops += PdfOp.Line(x, top + height, right, top + height, 0.5f, palette.line)
    }

    /** Box (when on), type symbol, bold name and "+n"; short validity on the right. No remark, no list name. */
    private fun drawRow3(
        ops: MutableList<PdfOp>,
        e: GuestListEntry,
        x: Float,
        top: Float,
        colW: Float,
        options: GuestListPdfOptions,
        labels: GuestListPdfLabels,
        m: PdfTextMeasurer,
    ) {
        val palette = options.palette
        val right = x + colW
        val baseline = top + 10f
        var nameX = x
        if (options.checkboxes) {
            ops += PdfOp.Rect(x, top + (ROW3_HEIGHT - SMALL_BOX) / 2f, SMALL_BOX, SMALL_BOX, 1.2f, 0.75f, palette.lineStrong)
            nameX += SMALL_BOX + SMALL_BOX_GAP
        }
        if (options.showType) {
            symbolOf(e)?.let { ops += symbolOp(it, nameX + 3f, baseline - 2.9f, palette) }
            nameX += SYMBOL_COLUMN
        }
        var nameRight = right
        val validity = shortValidityText(e.validity, options, labels)
        if (validity.isNotEmpty()) {
            val text = ellipsize(validity, colW * 0.45f, PdfWeight.BOLD, VALIDITY3_SIZE, m)
            if (text.isNotEmpty()) {
                ops += PdfOp.Text(right, baseline, text, PdfWeight.BOLD, VALIDITY3_SIZE, palette.primary, alignRight = true)
                nameRight = right - m.width(text, PdfWeight.BOLD, VALIDITY3_SIZE) - RIGHT_TEXT_GAP
            }
        }
        val plus = if (e.plusOnes > 0) "+${e.plusOnes}" else ""
        drawNameAndPlus(ops, e.name, plus, nameX, nameRight, baseline, NAME3_SIZE, palette, m)
        ops += PdfOp.Line(x, top + ROW3_HEIGHT, right, top + ROW3_HEIGHT, 0.5f, palette.line)
    }

    /** Bold name then the regular plus text; the name is shortened first so the plus text stays whole. */
    private fun drawNameAndPlus(
        ops: MutableList<PdfOp>,
        name: String,
        plus: String,
        x: Float,
        right: Float,
        baseline: Float,
        size: Float,
        palette: GuestListPdfPalette,
        m: PdfTextMeasurer,
    ) {
        val plusWidth = if (plus.isEmpty()) 0f else m.width(plus, PdfWeight.REGULAR, size)
        val gap = if (plus.isEmpty()) 0f else m.width(" ", PdfWeight.REGULAR, size)
        val fitted = ellipsize(name, right - x - plusWidth - gap, PdfWeight.BOLD, size, m)
        var cx = x
        if (fitted.isNotEmpty()) {
            ops += PdfOp.Text(cx, baseline, fitted, PdfWeight.BOLD, size, palette.text)
            cx += m.width(fitted, PdfWeight.BOLD, size) + gap
        }
        if (plus.isNotEmpty() && cx + plusWidth <= right) {
            ops += PdfOp.Text(cx, baseline, plus, PdfWeight.REGULAR, size, palette.muted)
        }
    }

    // ---- type symbols (vector: the font has no ◆ or ★) ----

    internal enum class TypeSymbol { VOLUNTEER, TEMPORARY, EXTERNAL }

    /** ● volunteer, ◆ temporary list, ★ added by hand, nothing for a permanent guest. */
    private fun symbolOf(e: GuestListEntry): TypeSymbol? = when {
        typeIsVolunteer(e) -> TypeSymbol.VOLUNTEER
        e.kind == GuestListEntryKind.TEMPORARY_GUEST -> TypeSymbol.TEMPORARY
        e.kind == GuestListEntryKind.EXTERNAL -> TypeSymbol.EXTERNAL
        else -> null
    }

    /** About 5 pt wide, centred on ([cx], [cy]). */
    private fun symbolOp(symbol: TypeSymbol, cx: Float, cy: Float, palette: GuestListPdfPalette): PdfOp.Polygon = when (symbol) {
        TypeSymbol.VOLUNTEER -> PdfOp.Polygon(regularPoints(cx, cy, 12, 2.5f, 2.5f, 0.0), palette.primary)
        TypeSymbol.TEMPORARY -> PdfOp.Polygon(regularPoints(cx, cy, 4, 2.9f, 2.9f, -PI / 2), palette.muted)
        TypeSymbol.EXTERNAL -> PdfOp.Polygon(regularPoints(cx, cy, 10, 3.1f, 1.3f, -PI / 2), palette.muted)
    }

    /** [n] points alternating between radius [r1] and [r2], starting at angle [start]. */
    private fun regularPoints(cx: Float, cy: Float, n: Int, r1: Float, r2: Float, start: Double): FloatArray {
        val points = FloatArray(n * 2)
        for (i in 0 until n) {
            val angle = start + 2 * PI * i / n
            val r = if (i % 2 == 0) r1 else r2
            points[2 * i] = cx + (r * kotlin.math.cos(angle)).toFloat()
            points[2 * i + 1] = cy + (r * kotlin.math.sin(angle)).toFloat()
        }
        return points
    }

    /**
     * Every used symbol is kept: when the line is too narrow the labels are shortened with "…",
     * each leaving room for the symbols still to come.
     */
    private fun drawLegend(
        ops: MutableList<PdfOp>,
        symbols: List<TypeSymbol>,
        baseline: Float,
        right: Float,
        labels: GuestListPdfLabels,
        palette: GuestListPdfPalette,
        m: PdfTextMeasurer,
    ) {
        val minLabel = m.width("…", PdfWeight.REGULAR, LEGEND_SIZE)
        var x = MARGIN_SIDE
        symbols.forEachIndexed { index, symbol ->
            val word = when (symbol) {
                TypeSymbol.VOLUNTEER -> labels.legendVolunteer
                TypeSymbol.TEMPORARY -> labels.legendTemporary
                TypeSymbol.EXTERNAL -> labels.legendExternal
            }
            val reserve = (symbols.size - index - 1) * (LEGEND_GAP + SYMBOL_COLUMN + minLabel)
            val label = ellipsize(word, right - x - SYMBOL_COLUMN - reserve, PdfWeight.REGULAR, LEGEND_SIZE, m)
            ops += symbolOp(symbol, x + 3f, baseline - 2.6f, palette)
            if (label.isNotEmpty()) {
                ops += PdfOp.Text(x + SYMBOL_COLUMN, baseline, label, PdfWeight.REGULAR, LEGEND_SIZE, palette.muted)
            }
            x += SYMBOL_COLUMN + maxOf(m.width(label, PdfWeight.REGULAR, LEGEND_SIZE), minLabel) + LEGEND_GAP
        }
    }

    // ---- texts ----

    private fun typeIsVolunteer(e: GuestListEntry): Boolean = when {
        e.kind == GuestListEntryKind.TEMPORARY_GUEST -> false
        e.kind == GuestListEntryKind.EXTERNAL && e.typeLabel.isNotBlank() -> false
        else -> e.countsAsVolunteer
    }

    private fun typeText(e: GuestListEntry, labels: GuestListPdfLabels): String = when {
        e.kind == GuestListEntryKind.TEMPORARY_GUEST ->
            if (e.typeLabel.isBlank()) labels.guest else fill(labels.listPrefix, e.typeLabel)
        e.kind == GuestListEntryKind.EXTERNAL && e.typeLabel.isNotBlank() -> e.typeLabel
        e.countsAsVolunteer -> labels.volunteer
        else -> labels.guest
    }

    private fun validityText(v: GuestListValidity, options: GuestListPdfOptions, labels: GuestListPdfLabels): String = when (v) {
        GuestListValidity.Full -> ""
        is GuestListValidity.UniqueEntries -> when {
            !options.showUniqueCount -> ""
            v.remaining == 1 -> labels.entriesLeftOne
            else -> fill(labels.entriesLeftMany, v.remaining)
        }
        is GuestListValidity.Days -> daysText(v.days, options, labels)
    }

    /** 3 columns: "sam.", "au 12.12", "dès 12.12", "11.12, 13.12" or "2 entr.". */
    private fun shortValidityText(v: GuestListValidity, options: GuestListPdfOptions, labels: GuestListPdfLabels): String = when (v) {
        GuestListValidity.Full -> ""
        is GuestListValidity.UniqueEntries -> if (options.showUniqueCount) fill(labels.entriesShort, v.remaining) else ""
        is GuestListValidity.Days -> {
            val days = v.days
            val fmt = DateTimeFormatter.ofPattern("dd.MM", options.locale)
            val contiguous = days.zipWithNext().all { (a, b) -> a.plusDays(1) == b }
            when {
                days.isEmpty() -> ""
                days.size == 1 -> DateTimeFormatter.ofPattern("EEE", options.locale).format(days[0])
                contiguous && days.first() == options.startDay -> fill(labels.shortUntil, fmt.format(days.last()))
                contiguous && days.last() == options.endDay -> fill(labels.shortFrom, fmt.format(days.first()))
                else -> days.joinToString(", ") { fmt.format(it) }
            }
        }
    }

    private fun daysText(days: List<LocalDate>, options: GuestListPdfOptions, labels: GuestListPdfLabels): String {
        if (days.isEmpty()) return ""
        val fmt = DateTimeFormatter.ofPattern("EEE dd.MM", options.locale)
        fun d(day: LocalDate) = fmt.format(day)
        if (days.size == 1) return fill(labels.onlyDay, d(days[0]))
        val contiguous = days.zipWithNext().all { (a, b) -> a.plusDays(1) == b }
        return when {
            contiguous && days.first() == options.startDay -> fill(labels.untilDay, d(days.last()))
            contiguous && days.last() == options.endDay -> fill(labels.fromDay, d(days.first()))
            else -> days.joinToString(", ") { d(it) }
        }
    }

    private fun periodText(options: GuestListPdfOptions, labels: GuestListPdfLabels): String {
        val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy", options.locale)
        return if (options.startDay == options.endDay) fmt.format(options.startDay)
        else fill(labels.periodRange, fmt.format(options.startDay), fmt.format(options.endDay))
    }

    private fun generatedText(options: GuestListPdfOptions): String =
        DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", options.locale)
            .format(Instant.ofEpochMilli(options.generatedAtMillis).atZone(ZONE))

    private fun joinNonBlank(vararg parts: String): String = parts.filter { it.isNotBlank() }.joinToString(SEP)

    private val placeholder = Regex("%(\\d+\\$)?[sd]")

    /** Fills `%s` / `%d` in order, or `%2$s` style placeholders by position. */
    internal fun fill(template: String, vararg args: Any): String {
        var next = 0
        return placeholder.replace(template) { match ->
            val index = match.groupValues[1].removeSuffix("$").toIntOrNull()?.minus(1) ?: next++
            args.getOrNull(index)?.toString() ?: ""
        }
    }

    private fun ellipsize(text: String, maxWidth: Float, weight: PdfWeight, size: Float, m: PdfTextMeasurer): String {
        if (m.width(text, weight, size) <= maxWidth) return text
        var n = text.length
        while (n > 0 && m.width(text.substring(0, n).trimEnd() + "…", weight, size) > maxWidth) n--
        return if (n == 0) "" else text.substring(0, n).trimEnd() + "…"
    }
}
