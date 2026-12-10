package com.eventmanager.app.data.models

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RankNamesTest {
    @AfterTest
    fun reset() = RankNames.publish(CustomRankNames())

    @Test
    fun withoutCustomNames_textsKeepTheirBuiltInWording() {
        assertEquals(
            "Year after Orionis, then Vétéran·e·x",
            RankNames.applyTo("Year after {orion|Orionis}, then {veteran|Vétéran·e·x}"),
        )
        assertNull(RankNames.customOrNull(VolunteerRank.GALAXIE))
        assertEquals("GALAXIE", RankNames.display(VolunteerRank.GALAXIE, "GALAXIE"))
    }

    @Test
    fun customNames_replaceOnlyTheRanksThatWereRenamed() {
        RankNames.publish(CustomRankNames(orion = "Bureau", stellar = "Auto"))

        assertEquals(
            "Bureau / Galaxie in Auto mode",
            RankNames.applyTo("{orion|Orion} / {galaxie|Galaxie} in {stellar|Stellar} mode"),
        )
        assertEquals("Bureau", RankNames.display(VolunteerRank.ORION, "ORION"))
        assertEquals("NOVA", RankNames.display(VolunteerRank.NOVA, "NOVA"))
        assertEquals("Bureau", RankNames.displayByKey("ORION", "Orion"))
    }

    @Test
    fun builtInOf_ignoresTheCustomNames() {
        RankNames.publish(CustomRankNames(nova = "Bénévole"))
        assertEquals("Nova", RankNames.builtInOf("{nova|Nova}"))
    }

    @Test
    fun storedValue_roundTripsAndCleansWhatWasTyped() {
        val stored = CustomRankNames.encode(CustomRankNames(galaxie = "  Super   bénévole ", special = "x".repeat(40)))
        val decoded = CustomRankNames.decode(stored)

        assertEquals("Super bénévole", decoded.galaxie)
        assertEquals(CustomRankNames.MAX_LENGTH, decoded.special.length)
        assertEquals("", CustomRankNames.encode(CustomRankNames(nova = "   ")))
        assertEquals(CustomRankNames(), CustomRankNames.decode("not json"))
    }
}
