package com.eventmanager.app.utils.guestlistpdf

import com.eventmanager.app.data.guestlist.GuestListEntry
import com.eventmanager.app.data.guestlist.GuestListEntryKind
import com.eventmanager.app.data.guestlist.GuestListTotals
import com.eventmanager.app.data.guestlist.GuestListValidity
import com.lowagie.text.pdf.PdfReader
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuestListPdfEngineDesktopTest {
    private fun font(name: String): ByteArray =
        File("src/commonMain/composeResources/font/$name").readBytes()

    private val engine = GuestListPdfEngine(
        GuestListPdfFonts(
            regular = font("nunito_regular.ttf"),
            semibold = font("nunito_semibold.ttf"),
            bold = font("nunito_bold.ttf"),
            extrabold = font("nunito_extrabold.ttf"),
        ),
    )

    /** The real French template, so the samples and the glyph check use what ships. */
    private fun frenchLabel(key: String): String {
        val xml = File("src/commonMain/composeResources/values-fr/strings.xml").readText()
        return Regex("<string name=\"guest_list_pdf_label_$key\">(.*?)</string>").find(xml)?.groupValues?.get(1)
            ?.replace("\\'", "'") ?: error("missing guest_list_pdf_label_$key")
    }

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
        generatedOn = "Générée le %s", periodRange = "Du %s au %s",
        sectionVolunteers = "Bénévoles", sectionPermanent = "Invités permanents",
        sectionTemporary = "Listes temporaires", sectionExternal = "Hors NoctuList",
        legendVolunteer = frenchLabel("legend_volunteer"), legendTemporary = frenchLabel("legend_temporary"),
        legendExternal = frenchLabel("legend_external"), entriesShort = frenchLabel("entries_short"),
        shortUntil = frenchLabel("short_until"), shortFrom = frenchLabel("short_from"),
    )

    private fun options(
        palette: GuestListPdfPalette = GuestListPdfPalette.Light,
        topography: Boolean = true,
        checkboxes: Boolean = false,
        grouping: GuestListGrouping = GuestListGrouping.ALPHABETICAL,
        logos: List<PdfLogo> = emptyList(),
        columns: Int = 1,
        showType: Boolean = true,
    ) = GuestListPdfOptions(
        title = "Week-end d'hiver", venueLabel = "Grande salle",
        startDay = LocalDate.of(2026, 12, 11), endDay = LocalDate.of(2026, 12, 13),
        generatedAtMillis = 1_800_000_000_000L, grouping = grouping, checkboxes = checkboxes,
        topography = topography, palette = palette, locale = Locale.FRENCH, logos = logos,
        columns = columns, showType = showType,
    )

    private val firstNames = listOf(
        "Élise", "Noé", "Zoé", "Léa", "Hugo", "Inès", "Côme", "Maëlle", "Théo", "Amélie",
        "Jérémie", "Chloé", "Lucas", "Anaïs", "Gaëtan",
    )

    private fun sampleEntries(): List<GuestListEntry> {
        val days = GuestListValidity.Days(listOf(LocalDate.of(2026, 12, 12)))
        return (0 until 45).map { i ->
            val name = "${firstNames[i % firstNames.size]} ${('A' + i % 26)}."
            val id = "id:$i"
            when (i % 5) {
                0 -> GuestListEntry(id, name, GuestListEntryKind.VOLUNTEER, "", 0, GuestListValidity.Full, "", true)
                1 -> GuestListEntry(id, name, GuestListEntryKind.PERMANENT_GUEST, "", i % 3, GuestListValidity.Full, "Ami de la maison", false)
                2 -> GuestListEntry(id, name, GuestListEntryKind.TEMPORARY_GUEST, "Équipe son", 1, days, "", false)
                3 -> GuestListEntry(
                    id, name, GuestListEntryKind.TEMPORARY_GUEST, "Presse", 0,
                    GuestListValidity.UniqueEntries(if (i % 2 == 0) 1 else 2), "Accréditation à vérifier", false,
                )
                else -> GuestListEntry(id, name, GuestListEntryKind.EXTERNAL, "Artiste", i % 2, GuestListValidity.Full, "", false)
            }
        }
    }

    private fun pages(o: GuestListPdfOptions = options(), entries: List<GuestListEntry> = sampleEntries()) =
        GuestListPdfLayout.layout(entries, GuestListTotals(entries.size, 10, 9, 36), o, labels, engine)

    private fun outDir(name: String) = File("build/guestlist-pdf-test/$name").apply { mkdirs() }

    @Test fun rendersOnePdfPagePerLayoutPage() {
        val p = pages(entries = sampleEntries() + sampleEntries() + sampleEntries())
        assertTrue(p.size >= 2)
        val file = engine.render(p, outDir("pages"), "pages.pdf")
        assertEquals(p.size, PdfReader(file.absolutePath).numberOfPages)
    }

    @Test fun rendersLightAndDarkWithAndWithoutTopography() {
        val dir = outDir("variants")
        for (dark in listOf(false, true)) for (topo in listOf(false, true)) {
            val palette = if (dark) GuestListPdfPalette.Dark else GuestListPdfPalette.Light
            val f = engine.render(pages(options(palette = palette, topography = topo)), dir, "d$dark-t$topo.pdf")
            assertTrue(f.exists() && f.length() > 0)
        }
    }

    @Test fun embedsNunito() {
        val f = engine.render(pages(), outDir("fonts"), "fonts.pdf")
        val reader = PdfReader(f.absolutePath)
        val names = mutableSetOf<String>()
        val resources = reader.getPageN(1).getAsDict(com.lowagie.text.pdf.PdfName.RESOURCES)
        val fonts = resources.getAsDict(com.lowagie.text.pdf.PdfName.FONT)
        for (key in fonts.keys) {
            val d = fonts.getAsDict(key)
            names += d.getAsName(com.lowagie.text.pdf.PdfName.BASEFONT)?.toString().orEmpty()
        }
        assertTrue(names.any { it.contains("Nunito") }, "fonts: $names")
    }

    @Test fun leavesNoFileWhenDrawingFails() {
        val dir = outDir("failure").apply { listFiles()?.forEach { it.delete() } }
        // A font size of zero makes OpenPDF throw while drawing the text.
        val broken = PdfPage(
            background = 0xFFFFFFFF.toInt(),
            ops = listOf(PdfOp.Text(10f, 20f, "x", PdfWeight.REGULAR, 0f, 0xFF000000.toInt())),
        )
        assertFailsWith<IllegalArgumentException> { engine.render(listOf(broken), dir, "broken.pdf") }
        assertFalse(File(dir, "broken.pdf").exists())
        assertEquals(emptyList(), dir.listFiles()?.toList().orEmpty())
    }

    @Test fun widthGrowsWithTextAndSize() {
        val a = engine.width("Élise", PdfWeight.REGULAR, 10f)
        assertTrue(a > 0f)
        assertTrue(engine.width("Élise Martin", PdfWeight.REGULAR, 10f) > a)
        assertTrue(engine.width("Élise", PdfWeight.REGULAR, 20f) > a)
        assertTrue(engine.width("Élise", PdfWeight.EXTRABOLD, 10f) > a)
    }

    @Test fun canDisplayLatinButNotDevanagariOrChinese() {
        assertTrue(engine.canDisplay("Élise"))
        assertFalse(engine.canDisplay("नमस्ते"))
        assertFalse(engine.canDisplay("名单"))
    }

    private val sampleTheme = GuestListPdfTheme(
        id = "sample", name = "Soirée partenaire", background = "#F4F1EA", title = "#1E658F",
        text = "#151B23", accent = "#E84A2A", lines = "#BECBD8", topo = "#4F7FA8",
    )

    @Test fun writesSamplePdfsForVisualCheck() {
        val dir = File("build/guestlist-pdf-samples").apply { mkdirs() }
        val files = listOf(
            engine.render(pages(options()), dir, "light.pdf"),
            engine.render(pages(options(palette = GuestListPdfPalette.Dark)), dir, "dark.pdf"),
            engine.render(pages(options(checkboxes = true, grouping = GuestListGrouping.BY_TYPE)), dir, "light-checkboxes-bytype.pdf"),
            engine.render(pages(options(topography = false)), dir, "light-notopo.pdf"),
            engine.render(pages(options(logos = listOf(logo(pngBytes(160, 160)), logo(pngBytes(300, 120))))), dir, "light-logos.pdf"),
            engine.render(pages(options(palette = GuestListPdfThemes.derive(sampleTheme))), dir, "custom-theme.pdf"),
            engine.render(pages(options(columns = 2), columnSample()), dir, "light-2cols.pdf"),
            engine.render(pages(options(columns = 3), columnSample()), dir, "light-3cols.pdf"),
            engine.render(pages(options(columns = 3, showType = false), columnSample()), dir, "light-3cols-notype.pdf"),
        )
        files.forEach { assertTrue(it.exists() && it.length() > 0, it.name) }
    }

    // ---- logos ----

    private fun logo(png: ByteArray) = PdfLogo(png, engine.imageSize(png)!!)

    private fun imageCount(file: File, page: Int = 1): Int {
        val reader = PdfReader(file.absolutePath)
        val resources = reader.getPageN(page).getAsDict(com.lowagie.text.pdf.PdfName.RESOURCES)
        val xObjects = resources.getAsDict(com.lowagie.text.pdf.PdfName.XOBJECT) ?: return 0
        return xObjects.keys.count { key ->
            xObjects.getAsStream(key)?.getAsName(com.lowagie.text.pdf.PdfName.SUBTYPE) == com.lowagie.text.pdf.PdfName.IMAGE
        }
    }

    @Test fun imageSizeReadsPngAndReturnsNullForGarbage() {
        assertEquals(PdfImageSize(120, 48), engine.imageSize(pngBytes(120, 48)))
        assertNull(engine.imageSize(byteArrayOf(1, 2, 3, 4, 5)))
        assertNull(engine.imageSize(ByteArray(0)))
    }

    @Test fun rendersPageWithLogo() {
        val f = engine.render(pages(options(logos = listOf(logo(pngBytes(200, 100))))), outDir("logo"), "logo.pdf")
        assertEquals(1, imageCount(f))
        val without = engine.render(pages(), outDir("logo"), "no-logo.pdf")
        assertEquals(0, imageCount(without))
    }

    @Test fun corruptLogoDoesNotFailRender() {
        val truncated = pngBytes(200, 100).let { it.copyOf(it.size / 2) }
        for ((name, png) in listOf("garbage" to byteArrayOf(9, 8, 7, 6, 5, 4), "truncated" to truncated)) {
            val bad = PdfLogo(png, PdfImageSize(200, 100))
            val f = engine.render(pages(options(logos = listOf(bad))), outDir("corrupt-logo"), "$name.pdf")
            assertTrue(f.exists() && f.length() > 0)
            assertEquals(pages().size, PdfReader(f.absolutePath).numberOfPages)
        }
    }

    @Test fun hugeLogoRenders() {
        val f = engine.render(pages(options(logos = listOf(logo(pngBytes(4000, 4000))))), outDir("huge-logo"), "huge.pdf")
        assertEquals(1, imageCount(f))
    }

    // ---- columns (§ 12) ----

    /** 150 people with every kind and every short validity form. */
    private fun columnSample(): List<GuestListEntry> {
        val d = { day: Int -> LocalDate.of(2026, 12, day) }
        val ranges = listOf(
            GuestListValidity.Days(listOf(d(11), d(12))),
            GuestListValidity.Days(listOf(d(12), d(13))),
            GuestListValidity.Days(listOf(d(11), d(13))),
        )
        return (sampleEntries() + sampleEntries() + sampleEntries() + sampleEntries()).take(150).mapIndexed { i, e ->
            val validity = if (i % 9 == 4) ranges[(i / 9) % 3] else e.validity
            e.copy(id = "c:$i", name = "${firstNames[(i * 7) % firstNames.size]} ${('A' + (i * 11) % 26)}.", validity = validity)
        }
    }

    @Test fun rendersPolygon() {
        val page = PdfPage(
            background = 0xFFFFFFFF.toInt(),
            ops = listOf(PdfOp.Polygon(floatArrayOf(100f, 100f, 120f, 100f, 110f, 120f), 0xFFE84A2A.toInt())),
        )
        val f = engine.render(listOf(page), outDir("polygon"), "polygon.pdf")
        val content = String(PdfReader(f.absolutePath).getPageContent(1), Charsets.ISO_8859_1)
        // y is flipped: 842 - 100 = 742, 842 - 120 = 722; the path is closed and filled.
        assertTrue(
            Regex("100 742 m\\s+120 742 l\\s+110 722 l\\s+h\\s+f").containsMatchIn(content),
            content,
        )
    }

    @Test fun layoutTextIsDisplayableWithNunito() {
        val files = listOf("nunito_regular.ttf", "nunito_semibold.ttf", "nunito_bold.ttf", "nunito_extrabold.ttf")
        val perFont = files.map { name ->
            val bytes = font(name)
            name to GuestListPdfEngine(GuestListPdfFonts(bytes, bytes, bytes, bytes))
        }
        val texts = (1..3).flatMap { cols ->
            pages(options(columns = cols, checkboxes = true), columnSample())
                .flatMap { it.ops }.filterIsInstance<PdfOp.Text>().map { it.text }
        }.toSet()
        // Up to the 12th, from the 12th, and two separate days.
        for (short in listOf(GuestListPdfLayout.fill(labels.shortUntil, "12.12"), GuestListPdfLayout.fill(labels.shortFrom, "12.12"), "11.12, 13.12")) {
            assertTrue(short in texts, "missing $short")
        }
        for ((name, e) in perFont) {
            val missing = texts.filter { !e.canDisplay(it) }
            assertTrue(missing.isEmpty(), "$name cannot draw: $missing")
        }
    }
}

/** A PNG with a coloured disc on a transparent background. */
internal fun pngBytes(width: Int, height: Int): ByteArray {
    val image = java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
    val g = image.createGraphics()
    g.color = java.awt.Color(0xE8, 0x4A, 0x2A)
    g.fillOval(0, 0, width, height)
    g.dispose()
    val out = java.io.ByteArrayOutputStream()
    javax.imageio.ImageIO.write(image, "png", out)
    return out.toByteArray()
}
