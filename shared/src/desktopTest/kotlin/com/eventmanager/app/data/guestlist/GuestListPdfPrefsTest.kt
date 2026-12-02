package com.eventmanager.app.data.guestlist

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
            topography = false, dark = true, externals = listOf(person),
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
        val decoded = GuestListPdfPrefsCodec.decode("""{"dark":true,"somethingNew":42,"blankLines":10}""")
        assertEquals(GuestListPdfPrefs(dark = true, blankLines = 10), decoded)
    }

    @Test
    fun brokenSettingsStillKeepReadableExternals() {
        val externals = GuestListPdfPrefsCodec.encode(GuestListPdfPrefs(externals = listOf(person)))
            .substringAfter("\"externals\":").dropLast(1)
        val raw = """{"dark":"not a boolean","externals":$externals}"""
        val decoded = GuestListPdfPrefsCodec.decode(raw)
        assertEquals(listOf(person), decoded.externals)
        assertEquals(false, decoded.dark)
    }

    @Test
    fun defaultsMatchSpec() {
        val d = GuestListPdfPrefs()
        assertTrue(d.topography)
        assertTrue(!d.dark)
        assertTrue(!d.checkboxes)
        assertTrue(d.includePartial)
        assertEquals(5, d.blankLines)
        assertEquals("ALPHABETICAL", d.grouping)
        assertTrue(!d.compact)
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
        assertEquals(GuestListPdfPrefs(dark = true), GuestListPdfPrefsCodec.decode("""{"dark":true}"""))
    }
}
