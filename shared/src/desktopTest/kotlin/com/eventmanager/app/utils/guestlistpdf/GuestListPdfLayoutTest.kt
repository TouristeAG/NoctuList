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
    ) = GuestListPdfOptions(
        title = title, venueLabel = venue, startDay = start, endDay = end, generatedAtMillis = 1_800_000_000_000L,
        grouping = grouping, compact = compact, checkboxes = checkboxes, blankLines = blankLines,
        palette = palette, showUniqueCount = showUnique, locale = Locale.FRENCH, logos = logos,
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
}
