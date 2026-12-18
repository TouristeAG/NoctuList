package com.eventmanager.app.data.models

import com.eventmanager.app.data.remote.BackendType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EnabledSpacesTest {
    @Test
    fun cloakroomNeedsFirebase() {
        assertFalse(EnabledSpaces.resolve(BackendType.SHEETS, true, true, true).cloakroom)
        assertTrue(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, true).cloakroom)
    }

    @Test
    fun ticketingAndPosFollowTheirTogglesOnEveryBackend() {
        val sheets = EnabledSpaces.resolve(BackendType.SHEETS, false, true, false)
        assertFalse(sheets.ticketing)
        assertTrue(sheets.pos)
        val firebase = EnabledSpaces.resolve(BackendType.FIREBASE, true, false, false)
        assertTrue(firebase.ticketing)
        assertFalse(firebase.pos)
    }

    @Test
    fun anyAndCount() {
        assertFalse(EnabledSpaces(ticketing = false, pos = false, cloakroom = false).any)
        assertTrue(EnabledSpaces(ticketing = false, pos = false, cloakroom = true).any)
        assertEquals(2, EnabledSpaces(ticketing = true, pos = false, cloakroom = true).count)
    }

    @Test
    fun defaultIsTicketingAndPos() {
        assertEquals(EnabledSpaces(ticketing = true, pos = true, cloakroom = false), EnabledSpaces.DEFAULT)
    }

    @Test
    fun withoutSettingsTheDefaultsApply() {
        assertEquals(EnabledSpaces.DEFAULT, EnabledSpaces.from(BackendType.FIREBASE, null))
    }

    @Test
    fun photoBoothNeedsFirebaseAndItsToggle() {
        assertFalse(EnabledSpaces.resolve(BackendType.SHEETS, true, true, true, photoBoothEnabled = true).photobooth)
        assertFalse(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, true, photoBoothEnabled = false).photobooth)
        assertTrue(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, true, photoBoothEnabled = true).photobooth)
    }

    @Test
    fun photoBoothIsOffByDefaultAndCounts() {
        assertFalse(EnabledSpaces.DEFAULT.photobooth)
        val only = EnabledSpaces(ticketing = false, pos = false, cloakroom = false, photobooth = true)
        assertTrue(only.any)
        assertEquals(1, only.count)
    }

    @Test
    fun onboardingNeedsFirebaseAndItsToggle() {
        assertTrue(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, false, false, onboardingEnabled = true).onboarding)
        assertFalse(EnabledSpaces.resolve(BackendType.FIREBASE, true, true, false, false, onboardingEnabled = false).onboarding)
        assertFalse(EnabledSpaces.resolve(BackendType.SHEETS, true, true, false, false, onboardingEnabled = true).onboarding)
    }

    @Test
    fun onboardingIsNotAWelcomeSpace() {
        val s = EnabledSpaces(ticketing = false, pos = false, cloakroom = false, photobooth = false, onboarding = true)
        assertFalse(s.any)
        assertEquals(0, s.count)
    }
}
