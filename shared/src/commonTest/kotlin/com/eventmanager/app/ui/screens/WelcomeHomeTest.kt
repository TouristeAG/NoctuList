package com.eventmanager.app.ui.screens

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WelcomeHomeTest {
    @Test
    fun spacesKeepHomeOrderAndSkipTheOnesThatAreOff() {
        val spaces = welcomeSpaces(onTicketing = {}, onPos = null, onCloakroom = {}, onPhotoBooth = {})
        assertEquals(listOf(WelcomeSpace.Ticketing, WelcomeSpace.Cloakroom, WelcomeSpace.PhotoBooth), spaces.map { it.space })
    }

    @Test
    fun lastSpaceReadsBackWhatWasStored() {
        WelcomeSpace.entries.forEach { assertEquals(it, WelcomeSpace.fromStorage(it.storageKey)) }
        assertNull(WelcomeSpace.fromStorage(""))
        assertNull(WelcomeSpace.fromStorage("vestiaire"))
    }

    @Test
    fun numberKeysOpenSpacesInOrder() {
        assertEquals(0, welcomeShortcutIndex(Key.One))
        assertEquals(3, welcomeShortcutIndex(Key.NumPad4))
        assertNull(welcomeShortcutIndex(Key.Five))
        assertNull(welcomeShortcutIndex(Key.A))
    }
}
