package com.eventmanager.app.data.announcements

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnnouncementQuickMessagesTest {
    @Test
    fun blankIsDefaults() {
        assertNull(AnnouncementQuickMessages.decode(""))
        assertNull(AnnouncementQuickMessages.decode("   "))
    }

    @Test
    fun emptyListStaysEmpty() {
        assertEquals(emptyList(), AnnouncementQuickMessages.decode(AnnouncementQuickMessages.encode(emptyList())))
    }

    @Test
    fun listRoundTrips() {
        val list = listOf("Besoin de renfort", "Merci")
        assertEquals(list, AnnouncementQuickMessages.decode(AnnouncementQuickMessages.encode(list)))
    }

    @Test
    fun addTrimsCutsAndSkipsDuplicates() {
        assertEquals(listOf("Merci"), AnnouncementQuickMessages.add(listOf("Merci"), "  merci "))
        assertEquals(listOf("Merci", "On ferme le bar"), AnnouncementQuickMessages.add(listOf("Merci"), "On ferme\nle bar"))
        assertEquals(listOf("Merci"), AnnouncementQuickMessages.add(listOf("Merci"), "   "))
        val long = "x".repeat(50)
        assertEquals(40, AnnouncementQuickMessages.add(emptyList(), long).single().length)
    }

    @Test
    fun addStopsAtTwelve() {
        val twelve = (1..12).map { "Message $it" }
        assertEquals(twelve, AnnouncementQuickMessages.add(twelve, "Treize"))
    }

    @Test
    fun removeDropsOne() {
        assertEquals(listOf("Salle pleine"), AnnouncementQuickMessages.remove(listOf("Merci", "Salle pleine"), "Merci"))
    }
}
