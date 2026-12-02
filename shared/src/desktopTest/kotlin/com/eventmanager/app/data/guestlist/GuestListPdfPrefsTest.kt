package com.eventmanager.app.data.guestlist

import com.eventmanager.app.utils.guestlistpdf.GuestListPdfTheme
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfThemes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GuestListPdfPrefsTest {
    private val person = GuestListExternalPerson(
        id = "e1", name = "Jeanne", plusOnes = 2, type = GuestListExternalType.CUSTOM,
        customType = "Presse", remark = "Entrée côté cour", included = false,
    )

    @Test
    fun roundTripKeepsEverything() {
        val prefs = GuestListPdfPrefs(
            includeTemporary = false, includePermanent = false, includeVolunteers = false,
            ranks = setOf("ORION", "SPECIAL"), includeUniqueEntries = true, showUniqueCount = false,
            includePartial = false, venueName = "Room 58", periodMode = true,
            grouping = "BY_TYPE", compact = true, checkboxes = true, blankLines = 20,
            topography = false, themeId = "c1", customThemes = listOf(theme("c1")), externals = listOf(person),
            columns = 3, showType = false,
        )
        assertEquals(prefs, GuestListPdfPrefsCodec.decode(GuestListPdfPrefsCodec.encode(prefs)))
    }

    @Test
    fun emptyOrGarbageGivesDefaults() {
        for (raw in listOf("", "{", "null", "[]")) {
            assertEquals(GuestListPdfPrefs(), GuestListPdfPrefsCodec.decode(raw), "raw=$raw")
        }
    }

    @Test
    fun unknownKeysAreIgnored() {
        val decoded = GuestListPdfPrefsCodec.decode("""{"themeId":"dark","somethingNew":42,"blankLines":10}""")
        assertEquals(GuestListPdfPrefs(themeId = "dark", blankLines = 10), decoded)
    }

    @Test
    fun brokenSettingsStillKeepReadableExternals() {
        val externals = GuestListPdfPrefsCodec.encode(GuestListPdfPrefs(externals = listOf(person)))
            .substringAfter("\"externals\":").dropLast(1)
        val raw = """{"blankLines":"not a number","externals":$externals}"""
        val decoded = GuestListPdfPrefsCodec.decode(raw)
        assertEquals(listOf(person), decoded.externals)
        assertEquals(5, decoded.blankLines)
    }

    @Test
    fun defaultsMatchSpec() {
        val d = GuestListPdfPrefs()
        assertTrue(d.topography)
        assertEquals("light", d.themeId)
        assertEquals(emptyList(), d.customThemes)
        assertTrue(!d.checkboxes)
        assertTrue(d.includePartial)
        assertEquals(5, d.blankLines)
        assertEquals("ALPHABETICAL", d.grouping)
        assertTrue(!d.compact)
        assertEquals(2, d.columns)
        assertTrue(d.showType)
    }

    @Test
    fun columnsAndShowTypeRoundTrip() {
        for (columns in 1..3) for (showType in listOf(true, false)) {
            val prefs = GuestListPdfPrefs(columns = columns, showType = showType)
            assertEquals(prefs, GuestListPdfPrefsCodec.decode(GuestListPdfPrefsCodec.encode(prefs)))
        }
    }

    @Test
    fun columnsOutsideOneToThreeBecomeTwo() {
        for (bad in listOf(0, 4, -1, 99)) {
            assertEquals(2, GuestListPdfPrefsCodec.decode("""{"columns":$bad}""").columns, "columns=$bad")
        }
        assertEquals(1, GuestListPdfPrefsCodec.decode("""{"columns":1}""").columns)
        assertEquals(3, GuestListPdfPrefsCodec.decode("""{"columns":3}""").columns)
        // Settings saved before the option existed get the defaults.
        val old = GuestListPdfPrefsCodec.decode("""{"grouping":"BY_TYPE","compact":true}""")
        assertEquals(2, old.columns)
        assertTrue(old.showType)
    }

    @Test
    fun outOfRangeValuesAreSanitised() {
        val raw = """{"blankLines":7,"ranks":["NOVA","BOGUS","ORION"],"grouping":"SIDEWAYS",
            "externals":[{"id":"e1","name":"Jeanne","plusOnes":-3}]}"""
        val decoded = GuestListPdfPrefsCodec.decode(raw)
        assertEquals(5, decoded.blankLines)
        assertEquals(setOf("NOVA", "ORION"), decoded.ranks)
        assertEquals("ALPHABETICAL", decoded.grouping)
        assertEquals(0, decoded.externals.single().plusOnes)
    }

    @Test
    fun showLogoDefaultsToTrueAndPartnerLogoToFalseAndBothRoundTrip() {
        val d = GuestListPdfPrefs()
        assertTrue(d.showLogo)
        assertTrue(!d.showPartnerLogo)
        val changed = GuestListPdfPrefs(showLogo = false, showPartnerLogo = true)
        assertEquals(changed, GuestListPdfPrefsCodec.decode(GuestListPdfPrefsCodec.encode(changed)))
        // Settings saved before the logo options existed keep the defaults.
        assertEquals(GuestListPdfPrefs(blankLines = 10), GuestListPdfPrefsCodec.decode("""{"blankLines":10}"""))
    }

    private fun theme(id: String, name: String = "Soirée") =
        GuestListPdfThemes.copyOf(GuestListPdfThemes.darkBase, id, name).copy(accent = "#00AA00")

    @Test
    fun legacyDarkFlagMigratesToDarkTheme() {
        assertEquals("dark", GuestListPdfPrefsCodec.decode("""{"dark":true}""").themeId)
        assertEquals("light", GuestListPdfPrefsCodec.decode("""{"dark":false}""").themeId)
        // A theme chosen after the switch wins over the old flag.
        assertEquals("light", GuestListPdfPrefsCodec.decode("""{"dark":true,"themeId":"light"}""").themeId)
        // Broken settings still migrate.
        assertEquals("dark", GuestListPdfPrefsCodec.decode("""{"dark":true,"blankLines":"x"}""").themeId)
        // The old flag is not written again.
        assertTrue("\"dark\":" !in GuestListPdfPrefsCodec.encode(GuestListPdfPrefsCodec.decode("""{"dark":true}""")))
    }

    @Test
    fun customThemesRoundTripAndAreCappedAtTwenty() {
        val two = GuestListPdfPrefs(themeId = "c2", customThemes = listOf(theme("c1"), theme("c2", "Partenaires")))
        assertEquals(two, GuestListPdfPrefsCodec.decode(GuestListPdfPrefsCodec.encode(two)))

        val many = GuestListPdfPrefs(customThemes = (1..25).map { theme("c$it") })
        val decoded = GuestListPdfPrefsCodec.decode(GuestListPdfPrefsCodec.encode(many))
        assertEquals(GuestListPdfThemes.MAX_CUSTOM_THEMES, decoded.customThemes.size)
        assertEquals((1..20).map { "c$it" }, decoded.customThemes.map { it.id })
    }

    @Test
    fun decodedThemesAreRepairedAndUnknownThemeIdFallsBackToLight() {
        val raw = """{"themeId":"gone","customThemes":[
            {"id":"c1","name":"${"n".repeat(40)}","background":"rouge","title":"#abcdef","text":"","accent":"E84A2A","lines":"#12","topo":"#4F7FA8"},
            {"id":"c1","name":"Doublon","background":"#000000","title":"#000000","text":"#000000","accent":"#000000","lines":"#000000","topo":"#000000"},
            {"id":"dark","name":"Faux","background":"#000000","title":"#000000","text":"#000000","accent":"#000000","lines":"#000000","topo":"#000000"},
            {"id":"c2","name":"   ","background":"#000000","title":"#000000","text":"#000000","accent":"#000000","lines":"#000000","topo":"#000000"}
        ]}"""
        val decoded = GuestListPdfPrefsCodec.decode(raw)
        assertEquals("light", decoded.themeId)
        assertEquals(listOf("c1", "c2"), decoded.customThemes.map { it.id })
        assertEquals(
            GuestListPdfTheme("c1", "n".repeat(30), "#FFFFFF", "#ABCDEF", "#151B23", "#E84A2A", "#BECBD8", "#4F7FA8"),
            decoded.customThemes[0],
        )
        assertTrue(decoded.customThemes[1].name.isNotBlank())
        assertEquals("c2", GuestListPdfPrefsCodec.decode(raw.replace("\"gone\"", "\"c2\"")).themeId)
    }
}
