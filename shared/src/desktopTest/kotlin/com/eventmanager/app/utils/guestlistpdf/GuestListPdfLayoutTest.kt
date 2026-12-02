package com.eventmanager.app.utils.guestlistpdf

import com.eventmanager.app.data.guestlist.GuestListEntry
import com.eventmanager.app.data.guestlist.GuestListEntryKind
import com.eventmanager.app.data.guestlist.GuestListTotals
import com.eventmanager.app.data.guestlist.GuestListValidity
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GuestListPdfLayoutTest {
    private val measurer = PdfTextMeasurer { t, _, s -> t.length * s * 0.5f }
    private val start = LocalDate.of(2026, 12, 4)
    private val end = LocalDate.of(2026, 12, 6)

    private val labels = GuestListPdfLabels(
        heading = "Guestlist", colName = "Nom", colType = "Type", colPlusOnes = "+1",
        colValidity = "Validité", colRemarks = "Remarques", volunteer = "Bénévole", guest = "Invité",
        listPrefix = "Liste · %s", onlyDay = "Seulement %s", untilDay = "Jusqu'au %s", fromDay = "Dès le %s",
        entriesLeftOne = "1 entrée restante", entriesLeftMany = "%d entrées restantes",
        nobodyOnList = "Personne sur la liste", onList = "%s sur la liste",
        onListBreakdown = "%1\$s sur la liste : %2\$s et %3\$s",
        people = "%d personnes", peopleOne = "1 personne",
        companionsOne = "1 accompagnant possible", companionsMany = "%d accompagnants possibles",
        maxEntries = "%1\$s, soit %2\$d entrées au maximum", plusOnesInline = "(+%d)",
        volunteers = "%d bénévoles", volunteersOne = "1 bénévole", guests = "%d invités", guestsOne = "1 invité",
        generatedOn = "Générée le %s", periodRange = "%s au %s",
        sectionVolunteers = "Bénévoles", sectionPermanent = "Permanents",
        sectionTemporary = "Temporaires", sectionExternal = "Externes",
        legendVolunteer = "Bénévole", legendTemporary = "Liste temporaire", legendExternal = "Ajouté à la main",
        entriesShort = "%d entr.", shortUntil = "au %s", shortFrom = "dès %s",
    )

    private fun options(
        title: String = "Soirée test",
        venue: String = "Cave",
        compact: Boolean = false,
        checkboxes: Boolean = false,
        blankLines: Int = 0,
        grouping: GuestListGrouping = GuestListGrouping.ALPHABETICAL,
        palette: GuestListPdfPalette = GuestListPdfPalette.Light,
        showUnique: Boolean = true,
        logos: List<PdfLogo> = emptyList(),
        columns: Int = 1,
        showType: Boolean = true,
    ) = GuestListPdfOptions(
        title = title, venueLabel = venue, startDay = start, endDay = end, generatedAtMillis = 1_800_000_000_000L,
        grouping = grouping, compact = compact, checkboxes = checkboxes, blankLines = blankLines,
        palette = palette, showUniqueCount = showUnique, locale = Locale.FRENCH, logos = logos,
        columns = columns, showType = showType,
    )

    private fun entry(
        name: String,
        kind: GuestListEntryKind = GuestListEntryKind.PERMANENT_GUEST,
        typeLabel: String = "",
        plusOnes: Int = 0,
        validity: GuestListValidity = GuestListValidity.Full,
        remark: String = "",
        volunteer: Boolean = kind == GuestListEntryKind.VOLUNTEER,
    ) = GuestListEntry("id:$name", name, kind, typeLabel, plusOnes, validity, remark, volunteer)

    private val totals = GuestListTotals(3, 2, 1, 2)

    private fun layout(entries: List<GuestListEntry>, o: GuestListPdfOptions = options()) =
        GuestListPdfLayout.layout(entries, totals, o, labels, measurer)

    private fun texts(pages: List<PdfPage>) = pages.flatMap { it.ops }.filterIsInstance<PdfOp.Text>()
    private fun lines(pages: List<PdfPage>) = pages.flatMap { it.ops }.filterIsInstance<PdfOp.Line>()
    private fun rects(pages: List<PdfPage>) = pages.flatMap { it.ops }.filterIsInstance<PdfOp.Rect>()

    private fun many(n: Int) = (0 until n).map { entry("${('A' + it % 26)}name$it") }

    @Test fun emptyListGivesOnePageWithHeadingAndZeroTotals() {
        val pages = GuestListPdfLayout.layout(
            emptyList(), GuestListTotals(0, 0, 0, 0), options(), labels, measurer,
        )
        assertEquals(1, pages.size)
        val t = texts(pages).map { it.text }
        assertTrue("Guestlist" in t)
        assertTrue("Personne sur la liste" in t)
    }

    private val noCompanions = GuestListTotals(3, 0, 1, 2)

    @Test fun totalsLinesBreakdown() {
        assertEquals(
            listOf("3 personnes sur la liste : 1 bénévole et 2 invités", "1 accompagnant possible, soit 4 entrées au maximum"),
            GuestListPdfLayout.totalsLines(GuestListTotals(3, 1, 1, 2), labels),
        )
        assertEquals(
            listOf("3 personnes sur la liste : 1 bénévole et 2 invités"),
            GuestListPdfLayout.totalsLines(noCompanions, labels),
        )
    }

    @Test fun totalsLinesSingleKind() {
        assertEquals(listOf("3 bénévoles sur la liste"), GuestListPdfLayout.totalsLines(GuestListTotals(3, 0, 3, 0), labels))
        assertEquals(listOf("1 invité sur la liste"), GuestListPdfLayout.totalsLines(GuestListTotals(1, 0, 0, 1), labels))
    }

    @Test fun totalsLinesEmpty() {
        assertEquals(listOf("Personne sur la liste"), GuestListPdfLayout.totalsLines(GuestListTotals(0, 0, 0, 0), labels))
    }

    @Test fun totalsLinesManyCompanions() {
        assertEquals(
            listOf("2 personnes sur la liste : 1 bénévole et 1 invité", "3 accompagnants possibles, soit 5 entrées au maximum"),
            GuestListPdfLayout.totalsLines(GuestListTotals(2, 3, 1, 1), labels),
        )
    }

    @Test fun fillHandlesPositionalIndices() {
        assertEquals("b a 3", GuestListPdfLayout.fill("%2\$s %1\$s %3\$d", "a", "b", 3))
        assertEquals("1 et 2", GuestListPdfLayout.fill("%s et %d", "1", 2))
    }

    @Test fun totalsLinesAreDrawnOnPageOneAndTableStartsBelowThem() {
        val page = layout(many(3)).first()
        val totalsTexts = page.ops.filterIsInstance<PdfOp.Text>().filter { it.text.contains("sur la liste") || it.text.contains("accompagnant") }
        assertEquals(2, totalsTexts.size)
        val headerBaseline = page.ops.filterIsInstance<PdfOp.Text>().first { it.text == "NOM" }.baseline
        assertTrue(headerBaseline > totalsTexts.maxOf { it.baseline } + 6f)
    }

    @Test fun longTotalsLineIsEllipsizedToContentWidth() {
        val long = labels.copy(onListBreakdown = "x".repeat(400) + " %1\$s %2\$s %3\$s")
        val pages = GuestListPdfLayout.layout(emptyList(), totals, options(), long, measurer)
        val t = texts(pages).first { it.text.endsWith("…") && it.text.startsWith("xxx") }
        assertTrue(measurer.width(t.text, t.weight, t.size) <= GuestListPdfLayout.PAGE_WIDTH - 92f)
    }

    @Test fun footerIsPageOverTotalAndNothingElse() {
        val pages = layout(many(120))
        assertTrue(pages.size >= 2)
        pages.forEachIndexed { i, p ->
            val last = p.ops.last() as PdfOp.Text
            assertEquals("${i + 1} / ${pages.size}", last.text)
            assertTrue(last.alignRight)
        }
    }

    @Test fun noBrandTextAnywhere() {
        assertTrue(texts(layout(many(60))).none { it.text.contains("NoctuList") })
    }

    @Test fun separatorIsNeverLastRowOfAPage() {
        val primary = GuestListPdfPalette.Light.primary
        // N rows under "A" then a second letter group: sweeping N moves the second separator over every page boundary.
        for (compact in listOf(false, true)) {
            for (n in 1..60) {
                val e = (0 until n).map { entry("A%03d".format(it)) } + entry("B000") + entry("B001")
                val pages = layout(e, options(compact = compact))
                for (p in pages) {
                    val last = p.ops.filterIsInstance<PdfOp.Text>().dropLast(1).last()
                    assertTrue(
                        !(last.argb == primary && last.size == GuestListPdfLayout.SECTION_SIZE),
                        "separator last (n=$n, compact=$compact): ${last.text}",
                    )
                }
            }
        }
    }

    @Test fun longTitleAndVenueStayInsidePageAndDoNotOverlap() {
        val long = "x".repeat(300)
        val w = GuestListPdfLayout.PAGE_WIDTH
        for (pages in listOf(layout(many(120), options(title = long, venue = long)))) {
            assertTrue(pages.size >= 2)
            for (p in listOf(pages.first(), pages[1])) {
                val header = p.ops.filterIsInstance<PdfOp.Text>().filter { it.baseline < 110f && it.weight != PdfWeight.BOLD }
                val boxes = header.map {
                    val tw = measurer.width(it.text, it.weight, it.size)
                    val x0 = if (it.alignRight) it.x - tw else it.x
                    it to (x0..(x0 + tw))
                }
                boxes.forEach { (t, r) -> assertTrue(r.start >= 0f && r.endInclusive <= w, "outside: ${t.text}") }
                val left = boxes.filter { !it.first.alignRight && it.first.baseline < 100f }
                val right = boxes.filter { it.first.alignRight }
                for ((lt, lr) in left) for ((rt, rr) in right) {
                    if (kotlin.math.abs(lt.baseline - rt.baseline) < 10f) {
                        assertTrue(lr.endInclusive < rr.start, "overlap: ${lt.text} / ${rt.text}")
                    }
                }
            }
        }
    }

    @Test fun compactFitsMoreRowsPerPage() {
        val e = many(160)
        assertTrue(layout(e, options(compact = true)).size < layout(e, options(compact = false)).size)
    }

    @Test fun blankLinesAreAppendedAfterTheList() {
        val e = many(3)
        val base = lines(layout(e, options(blankLines = 0))).size
        assertEquals(base + 10, lines(layout(e, options(blankLines = 10))).size)
    }

    @Test fun checkboxesOffDrawsNoRect() {
        assertTrue(rects(layout(listOf(entry("Ana", plusOnes = 2)))).isEmpty())
    }

    private fun headers(pages: List<PdfPage>) = texts(pages).filter { it.weight == PdfWeight.BOLD && it.size == 6.75f }

    private val partial = GuestListValidity.UniqueEntries(2)

    @Test fun validityColumnOmittedWhenNoValidityText() {
        val withText = headers(layout(listOf(entry("Ana", validity = partial))))
        val without = headers(layout(listOf(entry("Ana"))))
        assertTrue(without.none { it.text == "VALIDITÉ" })
        assertTrue(withText.any { it.text == "VALIDITÉ" })
        assertTrue(without.first { it.text == "REMARQUES" }.x < withText.first { it.text == "REMARQUES" }.x)
    }

    @Test fun validityColumnKeptWhenOneEntryIsPartial() {
        val e = listOf(entry("Ana"), entry("Bob", validity = partial))
        assertTrue(headers(layout(e)).any { it.text == "VALIDITÉ" })
    }

    @Test fun validityColumnOmittedWhenOnlyUniqueEntriesAndCountHidden() {
        val e = listOf(entry("Ana", validity = partial))
        assertTrue(headers(layout(e, options(showUnique = false))).none { it.text == "VALIDITÉ" })
    }

    @Test fun withoutCheckboxesPlusOnesAreInlineAndColumnIsGone() {
        val pages = layout(listOf(entry("Ana", plusOnes = 2)))
        assertTrue(texts(pages).any { it.text == "(+2)" })
        assertTrue(headers(pages).none { it.text == "+1" })
        assertTrue(texts(pages).none { it.text == "+2" })
        val name = texts(pages).first { it.text == "Ana" }
        val paren = texts(pages).first { it.text == "(+2)" }
        assertEquals(PdfWeight.REGULAR, paren.weight)
        assertTrue(paren.x >= name.x + measurer.width("Ana", name.weight, name.size))
    }

    @Test fun inlinePlusOnesSurviveALongName() {
        val long = "Prénom-très-long-qui-déborde-largement-de-la-colonne-et-encore-plus-loin"
        val pages = layout(listOf(entry(long, plusOnes = 1)))
        val paren = texts(pages).first { it.text == "(+1)" }
        val name = texts(pages).first { it.text.startsWith("Prénom") }
        assertTrue(name.text.endsWith("…"))
        val nameRight = name.x + GuestListPdfLayout.nameColumnWidth(false)
        assertTrue(paren.x + measurer.width(paren.text, paren.weight, paren.size) <= nameRight)
        assertTrue(name.x + measurer.width(name.text, name.weight, name.size) <= paren.x)
    }

    @Test fun withCheckboxesPlusOnesColumnComesBeforeType() {
        val h = headers(layout(listOf(entry("Ana", plusOnes = 1, validity = partial)), options(checkboxes = true)))
        fun x(t: String) = h.first { it.text == t }.x
        assertTrue(x("NOM") < x("+1") && x("+1") < x("TYPE") && x("TYPE") < x("VALIDITÉ") && x("VALIDITÉ") < x("REMARQUES"))
    }

    @Test fun checkboxesOnDrawsOneRectPerRowPlusOnePerPlusOne() {
        val pages = layout(listOf(entry("Ana", plusOnes = 2), entry("Bob"), entry("Cleo", plusOnes = 1)), options(checkboxes = true))
        assertEquals(3 + 3, rects(pages).size)
        assertTrue(texts(pages).none { it.text == "+2" })
    }

    @Test fun longNameIsEllipsizedWithinNameColumn() {
        val long = "Prénom-très-long-qui-déborde-largement-de-la-colonne"
        val t = texts(layout(listOf(entry(long)))).first { it.text.endsWith("…") }
        assertTrue(t.text.startsWith("Prénom"))
        assertTrue(measurer.width(t.text, t.weight, t.size) <= GuestListPdfLayout.nameColumnWidth(false))
    }

    @Test fun validityTexts() {
        val d = { n: Int -> start.plusDays(n.toLong()) }
        val e = listOf(
            entry("A1", validity = GuestListValidity.Days(listOf(d(1)))),
            entry("A2", validity = GuestListValidity.Days(listOf(d(0), d(1)))),
            entry("A3", validity = GuestListValidity.Days(listOf(d(1), d(2)))),
            entry("A4", validity = GuestListValidity.Days(listOf(d(0), d(2)))),
            entry("A5", validity = GuestListValidity.UniqueEntries(1)),
            entry("A6", validity = GuestListValidity.UniqueEntries(3)),
            entry("A7", kind = GuestListEntryKind.TEMPORARY_GUEST, typeLabel = "Staff"),
        )
        val t = texts(layout(e)).map { it.text }
        fun day(n: Int) = java.time.format.DateTimeFormatter.ofPattern("EEE dd.MM", Locale.FRENCH).format(d(n))
        assertTrue("Seulement ${day(1)}" in t)
        assertTrue("Jusqu'au ${day(1)}" in t)
        assertTrue("Dès le ${day(1)}" in t)
        assertTrue("${day(0)}, ${day(2)}" in t)
        assertTrue("1 entrée restante" in t)
        assertTrue("3 entrées restantes" in t)
        assertTrue("Liste · Staff" in t)
    }

    @Test fun uniqueCountHiddenWhenOptionOff() {
        val e = listOf(entry("A", validity = GuestListValidity.UniqueEntries(3)))
        assertTrue(texts(layout(e, options(showUnique = false))).none { it.text.contains("restante") })
    }

    @Test fun byTypeGroupsHaveSectionRowsWithCounts() {
        val e = listOf(
            entry("Zed", GuestListEntryKind.VOLUNTEER), entry("Amy", GuestListEntryKind.VOLUNTEER),
            entry("Bo", GuestListEntryKind.EXTERNAL, typeLabel = "Presse"),
        )
        val t = texts(layout(e, options(grouping = GuestListGrouping.BY_TYPE))).map { it.text }
        assertTrue("Bénévoles · 2" in t)
        assertTrue("Externes · 1" in t)
        assertTrue(t.indexOf("Amy") < t.indexOf("Zed"))
        assertTrue(t.indexOf("Bénévoles · 2") < t.indexOf("Externes · 1"))
        assertTrue("Presse" in t)
    }

    @Test fun darkPageUsesDarkPalette() {
        assertEquals(GuestListPdfPalette.Dark.background, layout(many(3), options(palette = GuestListPdfPalette.Dark)).first().background)
        assertEquals(GuestListPdfPalette.Light.background, layout(many(3)).first().background)
    }

    @Test fun titleUsesPaletteTitleColour() {
        val palette = GuestListPdfPalette.Light.copy(title = 0xFF00AA00.toInt())
        val t = texts(layout(many(3), options(palette = palette)))
        assertEquals(0xFF00AA00.toInt(), t.single { it.text == "Guestlist" }.argb)
        assertEquals(GuestListPdfPalette.Light.text, t.first { it.text == "Cave" }.argb)
        assertTrue(t.none { it.text != "Guestlist" && it.argb == 0xFF00AA00.toInt() })
    }

    @Test fun emptyTitleOrVenueLeavesNoStraySeparator() {
        val t = texts(layout(many(120), options(title = "", venue = ""))).map { it.text }
        assertTrue(t.none { it.endsWith("· ") || it.startsWith(" ·") || it.endsWith("·") })
        assertTrue("Guestlist" in t)
    }

    @Test fun allOpsStayInsidePage() {
        val e = many(100).map { it.copy(remark = "remarque assez longue pour déborder de la colonne", plusOnes = 2) }
        val w = GuestListPdfLayout.PAGE_WIDTH
        val h = GuestListPdfLayout.PAGE_HEIGHT
        for (o in listOf(options(), options(checkboxes = true, blankLines = 8))) {
            for (op in layout(e, o).flatMap { it.ops }) {
                when (op) {
                    is PdfOp.Text -> {
                        val tw = measurer.width(op.text, op.weight, op.size)
                        val x0 = if (op.alignRight) op.x - tw else op.x
                        assertTrue(x0 >= 0f && x0 + tw <= w && op.baseline in 0f..h, "text ${op.text}")
                    }
                    is PdfOp.Line -> assertTrue(op.x1 in 0f..w && op.x2 in 0f..w && op.y1 in 0f..h && op.y2 in 0f..h)
                    is PdfOp.Rect -> assertTrue(op.x >= 0 && op.y >= 0 && op.x + op.w <= w && op.y + op.h <= h)
                    is PdfOp.Polyline -> assertTrue(op.points.indices.all { i -> op.points[i] in 0f..(if (i % 2 == 0) w else h) })
                    is PdfOp.Image -> assertTrue(op.x >= 0 && op.y >= 0 && op.x + op.w <= w && op.y + op.h <= h)
                    is PdfOp.Polygon -> assertTrue(op.points.indices.all { i -> op.points[i] in 0f..(if (i % 2 == 0) w else h) })
                }
            }
        }
    }

    @Test fun layoutPutsContoursBeforeAnyTextWhenEnabledAndNoneWhenDisabled() {
        val on = layout(many(3))
        on.forEach { p ->
            val firstOther = p.ops.indexOfFirst { it !is PdfOp.Polyline }
            assertTrue(firstOther > 0)
            assertTrue(p.ops.take(firstOther).all { it is PdfOp.Polyline })
            assertTrue(p.ops.drop(firstOther).none { it is PdfOp.Polyline })
        }
        val off = layout(many(3), options().copy(topography = false))
        assertTrue(off.flatMap { it.ops }.none { it is PdfOp.Polyline })
        val pages = layout(many(80))
        assertTrue(pages.size >= 2)
        val first = pages[0].ops.filterIsInstance<PdfOp.Polyline>()
        val second = pages[1].ops.filterIsInstance<PdfOp.Polyline>()
        assertFalse(first.size == second.size && first.indices.all { first[it].points.contentEquals(second[it].points) })
    }

    // ---- logos ----

    private val squareLogo = PdfLogo(byteArrayOf(1, 2, 3), PdfImageSize(100, 100))
    private val partnerLogo = PdfLogo(byteArrayOf(4, 5, 6), PdfImageSize(200, 100))

    private fun images(page: PdfPage) = page.ops.filterIsInstance<PdfOp.Image>()

    @Test fun logoIsDrawnLeftOfTitleOnFirstPageOnly() {
        val pages = layout(many(120), options(logos = listOf(squareLogo)))
        assertTrue(pages.size >= 2)
        val logo = images(pages.first()).single()
        assertEquals(46f, logo.x)
        assertEquals(44f, logo.y)
        assertEquals(40f, logo.w)
        assertEquals(40f, logo.h)
        assertTrue(logo.png.contentEquals(squareLogo.png))
        val heading = texts(listOf(pages.first())).first { it.text == "Guestlist" }
        assertTrue(heading.x >= logo.x + logo.w)
        assertTrue(pages.drop(1).all { images(it).isEmpty() })
    }

    @Test fun twoLogosSitSideBySideWithEightPointGap() {
        val (first, second) = images(layout(many(3), options(logos = listOf(squareLogo, partnerLogo))).first())
        assertTrue(first.png.contentEquals(squareLogo.png))
        assertTrue(second.png.contentEquals(partnerLogo.png))
        assertEquals(first.x + first.w + 8f, second.x)
        assertEquals(first.y, second.y)
        assertEquals(80f, second.w)
        assertEquals(40f, second.h)
    }

    @Test fun partnerLogoAloneStartsAtTheMargin() {
        val logo = images(layout(many(3), options(logos = listOf(partnerLogo))).first()).single()
        assertEquals(46f, logo.x)
        assertTrue(logo.png.contentEquals(partnerLogo.png))
    }

    @Test fun wideLogoIsCappedAtNinetyPointsKeepingRatio() {
        val wide = PdfLogo(byteArrayOf(7), PdfImageSize(400, 100))
        val logo = images(layout(many(3), options(logos = listOf(wide))).first()).single()
        assertEquals(90f, logo.w)
        assertEquals(22.5f, logo.h)
    }

    @Test fun titleShiftsRightByTotalLogoWidthPlusGap() {
        val page = layout(many(3), options(logos = listOf(squareLogo, partnerLogo))).first()
        val t = texts(listOf(page))
        // 40 + 8 + 80 = 128 of logos, then 10 pt.
        assertEquals(46f + 128f + 10f, t.first { it.text == "Guestlist" }.x)
        assertEquals(46f + 128f + 10f, t.first { it.text == "Soirée test" }.x)
    }

    @Test fun noLogoOpWithoutLogos() {
        assertTrue(layout(many(120)).all { images(it).isEmpty() })
    }

    @Test fun tableStartsBelowLogoWhenThereIsNoTitle() {
        val page = layout(many(3), options(title = "", logos = listOf(squareLogo))).first()
        val logo = images(page).single()
        val logoBottom = logo.y + logo.h
        val t = texts(listOf(page))
        val totalsTexts = t.filter { it.text.contains("sur la liste") || it.text.contains("accompagnant") }
        assertEquals(2, totalsTexts.size)
        assertTrue(totalsTexts.all { it.baseline - it.size > logoBottom }, "totals under the logo")
        val header = t.first { it.text == "NOM" }
        assertTrue(header.baseline - header.size > totalsTexts.maxOf { it.baseline })
    }

    @Test fun totalsLineDoesNotRunUnderRightBlockWithoutTitle() {
        val long = labels.copy(onListBreakdown = "x".repeat(400) + " %1\$s %2\$s %3\$s")
        val page = GuestListPdfLayout.layout(emptyList(), totals, options(title = ""), long, measurer).first()
        val t = page.ops.filterIsInstance<PdfOp.Text>()
        val line = t.first { it.text.startsWith("xxx") }
        val rightStart = t.filter { it.alignRight && it.baseline < 100f }
            .minOf { it.x - measurer.width(it.text, it.weight, it.size) }
        assertTrue(line.x + measurer.width(line.text, line.weight, line.size) < rightStart)
    }

    // ---- columns and type (§ 12) ----

    private val contentWidth = GuestListPdfLayout.PAGE_WIDTH - 92f
    private val contentBottom = GuestListPdfLayout.PAGE_HEIGHT - 40f - 12f

    private fun columnWidth(n: Int) = (contentWidth - 18f * (n - 1)) / n
    private fun columnX(n: Int, i: Int) = 46f + i * (columnWidth(n) + 18f)

    /** Index of the column that contains [x], or -1. */
    private fun columnOf(n: Int, x: Float) = (0 until n).firstOrNull { x >= columnX(n, it) - 0.01f && x <= columnX(n, it) + columnWidth(n) + 0.01f } ?: -1

    private fun polygons(pages: List<PdfPage>) = pages.flatMap { it.ops }.filterIsInstance<PdfOp.Polygon>()
    private fun verticalLines(page: PdfPage) = page.ops.filterIsInstance<PdfOp.Line>().filter { it.x1 == it.x2 }

    private val namePattern = Regex("^[A-Z]name\\d+$")

    private fun isSeparator(t: PdfOp.Text) =
        t.argb == GuestListPdfPalette.Light.primary && t.size == GuestListPdfLayout.SECTION_SIZE && t.weight == PdfWeight.BOLD

    @Test fun twoColumnsUseTwoColumnFlowAndFewerPages() {
        // Like the owner's mock-up: every other person has a remark (a second line in 2 columns).
        val e = many(150).mapIndexed { i, it -> if (i % 2 == 0) it.copy(remark = "remarque") else it }
        val one = layout(e, options(columns = 1)).size
        val two = layout(e, options(columns = 2))
        val three = layout(e, options(columns = 3)).size
        assertTrue(two.size < one, "2 columns: ${two.size} pages, 1 column: $one")
        assertTrue(three < two.size, "3 columns: $three pages, 2 columns: ${two.size}")
        // § 12: 150 people, 3 pages in 2 columns, 2 in 3.
        assertEquals(3, two.size)
        assertEquals(2, three)
        // Column-major: down the first column, then the second.
        val names = two.first().ops.filterIsInstance<PdfOp.Text>().filter { namePattern.matches(it.text) }
        assertEquals(setOf(columnX(2, 0), columnX(2, 1)), names.map { it.x }.toSet())
        names.zipWithNext().forEach { (a, b) ->
            assertTrue((a.x == b.x && b.baseline > a.baseline) || b.x > a.x, "${a.text} then ${b.text}")
        }
        val reading = two.flatMap { p -> p.ops.filterIsInstance<PdfOp.Text>().filter { namePattern.matches(it.text) } }.map { it.text }
        assertEquals(e.map { it.name }.sortedBy { it.lowercase() }, reading)
    }

    @Test fun entryNeverSplitAcrossColumns() {
        for (cols in listOf(2, 3)) for (n in listOf(40, 97, 150)) {
            val e = (0 until n).map { entry("${('A' + it % 26)}name$it", remark = "rem$it", validity = partial) }
            val pages = layout(e, options(columns = cols))
            for (p in pages) {
                val t = p.ops.filterIsInstance<PdfOp.Text>()
                for (name in t.filter { namePattern.matches(it.text) }) {
                    assertTrue(name.baseline <= contentBottom, "${name.text} below the content")
                    if (cols == 2) {
                        val i = name.text.substringAfter("name")
                        val second = t.single { it.text.endsWith("rem$i") }
                        assertEquals(name.baseline + 9f, second.baseline, "second line of ${name.text}")
                        assertEquals(columnOf(2, name.x), columnOf(2, second.x))
                        assertTrue(second.baseline <= contentBottom)
                    }
                }
            }
            val drawn = pages.flatMap { p -> p.ops.filterIsInstance<PdfOp.Text>().filter { namePattern.matches(it.text) } }
            assertEquals(n, drawn.size, "every entry drawn once ($cols columns, $n entries)")
        }
    }

    @Test fun separatorNeverLastInColumn() {
        for (cols in listOf(2, 3)) for (twoLines in listOf(false, true)) {
            for (n in 1..90) {
                val remark = if (twoLines) "note" else ""
                val e = (0 until n).map { entry("A%03d".format(it), remark = remark) } + entry("B000") + entry("B001") + entry("C000")
                val pages = layout(e, options(columns = cols))
                for (p in pages) {
                    val content = p.ops.filterIsInstance<PdfOp.Text>().dropLast(1).filter { !it.alignRight }
                    for (c in 0 until cols) {
                        val last = content.filter { columnOf(cols, it.x) == c }.maxByOrNull { it.baseline } ?: continue
                        assertFalse(isSeparator(last), "separator last in column $c (cols=$cols, n=$n, twoLines=$twoLines): ${last.text}")
                    }
                }
            }
        }
    }

    @Test fun twoColumnsSecondLineOnlyWhenValidityOrRemark() {
        val e = listOf(
            entry("Aa"),
            entry("Ab", remark = "VIP"),
            entry("Ac", validity = partial),
            entry("Ad", validity = partial, remark = "Côté cour"),
            entry("Ae"),
        )
        val t = texts(layout(e, options(columns = 2)))
        val small = t.filter { it.size == 7.2f }
        assertEquals(listOf("VIP", "2 entrées restantes", "2 entrées restantes · Côté cour"), small.map { it.text })
        assertTrue(small.all { it.argb == GuestListPdfPalette.Light.subtle && it.x == columnX(2, 0) + 8f })
        fun b(name: String) = t.single { it.text == name }.baseline
        assertEquals(15f, b("Ab") - b("Aa"))
        assertEquals(23f, b("Ac") - b("Ab"))
        assertEquals(23f, b("Ad") - b("Ac"))
        assertEquals(23f, b("Ae") - b("Ad"))
        // Type on the right, 7.5 pt; no column headers.
        val type = t.first { it.text == "Invité" }
        assertTrue(type.alignRight && type.size == 7.5f)
        assertEquals(columnX(2, 0) + columnWidth(2), type.x)
        assertTrue(headers(layout(e, options(columns = 2))).isEmpty())
    }

    @Test fun twoColumnsVolunteerTypeIsPrimaryBold() {
        val t = texts(layout(listOf(entry("Ana", GuestListEntryKind.VOLUNTEER)), options(columns = 2)))
        val type = t.single { it.text == "Bénévole" }
        assertEquals(GuestListPdfPalette.Light.primary, type.argb)
        assertEquals(PdfWeight.BOLD, type.weight)
    }

    private val kinds = listOf(
        entry("Vol", GuestListEntryKind.VOLUNTEER),
        entry("Tem", GuestListEntryKind.TEMPORARY_GUEST, typeLabel = "Staff"),
        entry("Ext", GuestListEntryKind.EXTERNAL, typeLabel = "Presse"),
        entry("Per"),
    )

    @Test fun threeColumnsDrawSymbolsAndLegendOnlyWithType() {
        val pages = layout(kinds, options(columns = 3))
        val t = texts(pages).map { it.text }
        assertTrue(listOf("Bénévole", "Liste temporaire", "Ajouté à la main").all { it in t }, "legend: $t")
        // One symbol per volunteer, temporary and external person, and one per legend item.
        assertEquals(6, polygons(pages).size)
        assertTrue(polygons(pages).any { it.argb == GuestListPdfPalette.Light.primary })
        assertTrue(polygons(pages).all { p -> p.points.size >= 6 })
        // Remarks and temporary list names are not shown in 3 columns.
        assertTrue("Staff" !in t && "Liste · Staff" !in t && "Presse" !in t)

        val onlyPermanent = layout(listOf(entry("Per"), entry("Pia")), options(columns = 3))
        assertTrue(polygons(onlyPermanent).isEmpty())
        assertTrue(texts(onlyPermanent).none { it.text == "Bénévole" || it.text == "Liste temporaire" })

        val onlyVolunteers = layout(listOf(entry("Vol", GuestListEntryKind.VOLUNTEER)), options(columns = 3))
        assertEquals(2, polygons(onlyVolunteers).size)
        assertTrue(texts(onlyVolunteers).none { it.text == "Liste temporaire" || it.text == "Ajouté à la main" })

        val hidden = layout(kinds, options(columns = 3, showType = false))
        assertTrue(polygons(hidden).isEmpty())
        assertTrue(texts(hidden).none { it.text == "Liste temporaire" || it.text == "Ajouté à la main" })

        assertTrue(polygons(layout(kinds, options(columns = 2))).isEmpty())
        assertTrue(polygons(layout(kinds, options(columns = 1))).isEmpty())
    }

    @Test fun legendIsOnPageOneOnlyBelowTheTotals() {
        val e = many(200).mapIndexed { i, it -> if (i % 3 == 0) it.copy(kind = GuestListEntryKind.VOLUNTEER, countsAsVolunteer = true) else it }
        val pages = layout(e, options(columns = 3))
        assertTrue(pages.size >= 2)
        val first = pages.first().ops.filterIsInstance<PdfOp.Text>()
        val legend = first.single { it.text == "Bénévole" }
        val totalsLine = first.filter { it.text.contains("sur la liste") || it.text.contains("accompagnant") }.maxOf { it.baseline }
        assertTrue(legend.baseline > totalsLine)
        val firstName = first.filter { namePattern.matches(it.text) }.minOf { it.baseline }
        assertTrue(legend.baseline < firstName)
        assertTrue(pages.drop(1).all { p -> p.ops.filterIsInstance<PdfOp.Text>().none { it.text == "Bénévole" } })
    }

    @Test fun threeColumnsShortValidityTexts() {
        val d = { n: Int -> start.plusDays(n.toLong()) }
        val e = listOf(
            entry("A1", validity = GuestListValidity.Days(listOf(d(1)))),
            entry("A2", validity = GuestListValidity.Days(listOf(d(0), d(1)))),
            entry("A3", validity = GuestListValidity.Days(listOf(d(1), d(2)))),
            entry("A4", validity = GuestListValidity.Days(listOf(d(0), d(2)))),
            entry("A5", validity = GuestListValidity.UniqueEntries(2)),
            entry("A6", plusOnes = 2, remark = "pas affichée"),
        )
        val t = texts(layout(e, options(columns = 3)))
        val day = java.time.format.DateTimeFormatter.ofPattern("EEE", Locale.FRENCH).format(d(1))
        val expected = listOf(day, "au 05.12", "dès 05.12", "04.12, 06.12", "2 entr.")
        for (text in expected) {
            val op = t.singleOrNull { it.text == text } ?: error("missing $text in ${t.map { it.text }}")
            assertTrue(op.alignRight, text)
            assertEquals(PdfWeight.BOLD, op.weight, text)
            assertEquals(7f, op.size, text)
            assertEquals(GuestListPdfPalette.Light.primary, op.argb, text)
        }
        assertTrue(t.any { it.text == "+2" })
        assertTrue(t.none { it.text.contains("pas affichée") })
        assertEquals(8.5f, t.single { it.text == "A1" }.size)
        assertEquals(PdfWeight.BOLD, t.single { it.text == "A1" }.weight)
        val noCount = texts(layout(e, options(columns = 3, showUnique = false)))
        assertTrue(noCount.none { it.text == "2 entr." })
    }

    @Test fun threeColumnsRowsAreFourteenPoints() {
        val t = texts(layout(listOf(entry("Aa"), entry("Ab"), entry("Ac", validity = partial)), options(columns = 3)))
        fun b(name: String) = t.single { it.text == name }.baseline
        assertEquals(14f, b("Ab") - b("Aa"))
        assertEquals(14f, b("Ac") - b("Ab"))
    }

    @Test fun showTypeOffHidesTypeEverywhere() {
        val e = kinds + entry("Ana", validity = partial, remark = "Côté cour", plusOnes = 1)
        for (cols in 1..3) {
            val pages = layout(e, options(columns = cols, showType = false, grouping = GuestListGrouping.BY_TYPE))
            val t = texts(pages).map { it.text }
            for (hidden in listOf("Bénévole", "Invité", "Liste · Staff", "Presse", "TYPE", "Bénévoles · 1", "Externes · 1")) {
                assertTrue(hidden !in t, "$hidden shown with $cols columns")
            }
            assertTrue(polygons(pages).isEmpty())
            assertTrue("3 personnes sur la liste" in t, "totals without breakdown: $t")
            // A-Z letters instead of type sections.
            assertTrue("V" in t && "P" in t, "letters: $t")
            // The +1 stays.
            assertTrue(t.any { it.contains("+1") })
            if (cols < 3) assertTrue(t.any { it.contains("Côté cour") })
        }
        val withType = headers(layout(e, options(columns = 1)))
        val without = headers(layout(e, options(columns = 1, showType = false)))
        assertTrue(without.none { it.text == "TYPE" })
        assertTrue(without.first { it.text == "REMARQUES" }.x < withType.first { it.text == "REMARQUES" }.x)
    }

    @Test fun totalsWithoutTypeHaveNoBreakdown() {
        assertEquals(
            listOf("150 personnes sur la liste", "3 accompagnants possibles, soit 153 entrées au maximum"),
            GuestListPdfLayout.totalsLines(GuestListTotals(150, 3, 40, 110), labels, showType = false),
        )
        assertEquals(listOf("1 personne sur la liste"), GuestListPdfLayout.totalsLines(GuestListTotals(1, 0, 1, 0), labels, showType = false))
        assertEquals(listOf("3 personnes sur la liste"), GuestListPdfLayout.totalsLines(GuestListTotals(3, 0, 3, 0), labels, showType = false))
        assertEquals(listOf("Personne sur la liste"), GuestListPdfLayout.totalsLines(GuestListTotals(0, 0, 0, 0), labels, showType = false))
        assertEquals(
            listOf("3 personnes sur la liste : 1 bénévole et 2 invités"),
            GuestListPdfLayout.totalsLines(noCompanions, labels, showType = true),
        )
    }

    @Test fun columnsClampedToOneToThree() {
        val e = many(90)
        fun pages(c: Int) = layout(e, options(columns = c).copy(topography = false))
        assertEquals(pages(1), pages(0))
        assertEquals(pages(1), pages(-4))
        assertEquals(pages(3), pages(4))
        assertEquals(pages(3), pages(12))
        assertFalse(pages(1) == pages(2))
    }

    @Test fun columnsCheckboxesDrawOneBoxPerPersonAndPlusOnesAsText() {
        val e = listOf(entry("Ana", plusOnes = 2), entry("Bob"), entry("Cleo", plusOnes = 1))
        for (cols in listOf(2, 3)) {
            val pages = layout(e, options(columns = cols, checkboxes = true))
            assertEquals(3, rects(pages).size, "$cols columns")
            val t = texts(pages)
            val name = t.single { it.text == "Ana" }
            val box = rects(pages).minBy { kotlin.math.abs(it.y - name.baseline) }
            assertTrue(box.x + box.w < name.x, "box before the name")
            assertTrue(t.any { it.text.contains("+2") })
        }
    }

    @Test fun columnsBlankLinesAreSingleLineHigh() {
        for ((cols, rowH) in listOf(2 to 15f, 3 to 14f)) {
            val base = layout(many(3), options(columns = cols, blankLines = 0))
            val withBlank = layout(many(3), options(columns = cols, blankLines = 10))
            val added = lines(withBlank).filter { it.y1 == it.y2 } - lines(base).filter { it.y1 == it.y2 }.toSet()
            assertEquals(10, added.size, "$cols columns")
            added.sortedBy { it.y1 }.zipWithNext().forEach { (a, b) -> assertEquals(rowH, b.y1 - a.y1, 0.001f) }
        }
    }

    @Test fun allOpsStayInsidePageInEveryLayout() {
        val longName = "Prénom-très-long-qui-déborde-largement-de-la-colonne-et-encore-plus-loin"
        val e = many(100).mapIndexed { i, it ->
            it.copy(
                name = if (i % 7 == 0) "${it.name}$longName" else it.name,
                remark = "remarque assez longue pour déborder de la colonne",
                plusOnes = i % 3,
                validity = if (i % 2 == 0) GuestListValidity.Days(listOf(start, end)) else GuestListValidity.UniqueEntries(3),
                kind = GuestListEntryKind.entries[i % GuestListEntryKind.entries.size],
                typeLabel = if (i % 4 == 0) "Liste de presse très longue pour déborder" else "",
            )
        }
        val w = GuestListPdfLayout.PAGE_WIDTH
        val h = GuestListPdfLayout.PAGE_HEIGHT
        for (cols in 1..3) for (showType in listOf(true, false)) for (checkboxes in listOf(false, true)) {
            val pages = layout(e, options(columns = cols, showType = showType, checkboxes = checkboxes, blankLines = 8))
            for (p in pages) {
                for (op in p.ops) {
                    when (op) {
                        is PdfOp.Text -> {
                            val tw = measurer.width(op.text, op.weight, op.size)
                            val x0 = if (op.alignRight) op.x - tw else op.x
                            assertTrue(x0 >= 0f && x0 + tw <= w && op.baseline in 0f..h, "text ${op.text}")
                        }
                        is PdfOp.Line -> assertTrue(op.x1 in 0f..w && op.x2 in 0f..w && op.y1 in 0f..h && op.y2 in 0f..h)
                        is PdfOp.Rect -> assertTrue(op.x >= 0 && op.y >= 0 && op.x + op.w <= w && op.y + op.h <= h)
                        is PdfOp.Polyline -> assertTrue(op.points.indices.all { i -> op.points[i] in 0f..(if (i % 2 == 0) w else h) })
                        is PdfOp.Image -> assertTrue(op.x >= 0 && op.y >= 0 && op.x + op.w <= w && op.y + op.h <= h)
                        is PdfOp.Polygon -> assertTrue(op.points.indices.all { i -> op.points[i] in 0f..(if (i % 2 == 0) w else h) })
                    }
                }
                if (cols == 1) continue
                // Below the first content row, every text stays inside one column.
                val contentTop = verticalLines(p).minOfOrNull { it.y1 } ?: continue
                val content = p.ops.dropLast(1).filterIsInstance<PdfOp.Text>().filter { it.baseline > contentTop }
                for (t in content) {
                    val tw = measurer.width(t.text, t.weight, t.size)
                    val x0 = if (t.alignRight) t.x - tw else t.x
                    val c = columnOf(cols, x0)
                    assertTrue(c >= 0 && x0 + tw <= columnX(cols, c) + columnWidth(cols) + 0.01f, "outside its column ($cols): ${t.text}")
                }
            }
        }
    }

    @Test fun gutterLinesBetweenColumns() {
        val e = many(150)
        assertTrue(layout(e, options(columns = 1)).all { verticalLines(it).isEmpty() })
        for (cols in listOf(2, 3)) {
            val page = layout(e, options(columns = cols)).first()
            val v = verticalLines(page).sortedBy { it.x1 }
            assertEquals(cols - 1, v.size, "$cols columns")
            v.forEachIndexed { i, line ->
                assertEquals(columnX(cols, i) + columnWidth(cols) + 9f, line.x1, 0.01f)
                assertEquals(contentBottom, line.y2)
                assertEquals(GuestListPdfPalette.Light.line, line.argb)
            }
            val totalsLine = page.ops.filterIsInstance<PdfOp.Text>().filter { it.text.contains("sur la liste") }.maxOf { it.baseline }
            assertTrue(v.all { it.y1 > totalsLine })
            val firstText = page.ops.filterIsInstance<PdfOp.Text>().filter { isSeparator(it) }.minOf { it.baseline }
            assertTrue(v.all { it.y1 < firstText })
        }
    }

    @Test fun gutterLineStopsAtTheLastRowOnTheLastPage() {
        var checked = 0
        for (cols in listOf(2, 3)) for (n in 100..220 step 7) {
            val pages = layout(many(n).mapIndexed { i, it -> if (i % 3 == 0) it.copy(remark = "note") else it }, options(columns = cols))
            pages.dropLast(1).forEach { p -> assertTrue(verticalLines(p).all { it.y2 == contentBottom }, "full columns: line to the bottom") }
            val last = pages.last()
            val gutters = verticalLines(last).sortedBy { it.x1 }
            if (gutters.isEmpty()) continue
            val rules = last.ops.filterIsInstance<PdfOp.Line>().filter { it.y1 == it.y2 }
            fun columnBottom(c: Int) = rules.filter { columnOf(cols, it.x1) == c }.maxOf { it.y1 }
            val lastColumn = gutters.size
            gutters.forEachIndexed { i, g ->
                val right = i + 1
                if (right == lastColumn) {
                    // The shorter (last) column ends at its last row; the line stops there.
                    assertEquals(columnBottom(right), g.y2, 0.01f, "cols=$cols n=$n")
                    assertTrue(g.y2 < contentBottom)
                } else {
                    assertEquals(contentBottom, g.y2)
                }
            }
            checked++
        }
        assertTrue(checked >= 5, "cases with a gutter on the last page: $checked")
    }

    @Test fun legendKeepsEveryUsedSymbol() {
        val long = labels.copy(
            legendVolunteer = "Bénévole " + "x".repeat(120),
            legendTemporary = "Liste temporaire " + "y".repeat(120),
            legendExternal = "Ajouté à la main " + "z".repeat(120),
        )
        for (title in listOf("Soirée test", "")) {
            val page = GuestListPdfLayout.layout(kinds, totals, options(columns = 3, title = title), long, measurer).first()
            val t = page.ops.filterIsInstance<PdfOp.Text>()
            val firstName = t.filter { it.text in setOf("Vol", "Tem", "Ext", "Per") }.minOf { it.baseline }
            val legendSymbols = page.ops.filterIsInstance<PdfOp.Polygon>().filter { p -> p.points.indices.filter { it % 2 == 1 }.all { p.points[it] < firstName - 10f } }
            assertEquals(3, legendSymbols.size, "title=$title")
            val legendTexts = t.filter { it.text.startsWith("Bénévole") || it.text.startsWith("Liste") || it.text.startsWith("Ajouté") || it.text == "…" }
            assertTrue(legendTexts.isNotEmpty())
            for (op in legendTexts) {
                assertTrue(op.x + measurer.width(op.text, op.weight, op.size) <= GuestListPdfLayout.PAGE_WIDTH - 46f, "inside: ${op.text}")
            }
            // Symbols do not overlap the text before them.
            val xs = legendSymbols.map { p -> p.points.filterIndexed { i, _ -> i % 2 == 0 }.min() }.sorted()
            assertTrue(xs.zipWithNext().all { (a, b) -> b > a + 6f })
            assertTrue(xs.last() < GuestListPdfLayout.PAGE_WIDTH - 46f)
        }
    }
}
