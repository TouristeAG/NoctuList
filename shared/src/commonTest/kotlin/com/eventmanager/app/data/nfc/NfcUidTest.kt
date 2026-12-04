package com.eventmanager.app.data.nfc

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NfcUidTest {
    @Test
    fun normalizeStripsSeparators() {
        assertEquals("04AABBCC", NfcUid.normalize(" 04:AA BB-cc "))
    }

    @Test
    fun exactMatchIgnoresFormatting() {
        assertTrue(NfcUid.matches("04:AA:BB:CC", "04aabbcc"))
    }

    @Test
    fun fourBytePrefixMatchesSevenByteNtagUid() {
        assertTrue(NfcUid.matches("04AABBCC", "04AABBCCDDEE80"))
        assertTrue(NfcUid.matches("04AABBCCDDEE80", "04AABBCC"))
    }

    @Test
    fun reversedByteOrderStillMatches() {
        assertTrue(NfcUid.matches("AABBCCDD", "DDCCBBAA"))
    }

    @Test
    fun differentCardsDoNotMatch() {
        assertFalse(NfcUid.matches("04AABBCC", "04AABBCD"))
        assertFalse(NfcUid.matches("04AABBCCDDEE80", "04AABBCD112233"))
        assertFalse(NfcUid.matches("", "04AABBCC"))
    }

    @Test
    fun exactMatchIgnoresPrefixRule() {
        assertFalse(NfcUid.isExactMatch("04AABBCC", "04AABBCC112233"))
        assertTrue(NfcUid.isExactMatch("04aabbcc", "04:AA:BB:CC"))
        assertTrue(NfcUid.isExactMatch("AABBCCDD", "DDCCBBAA"))
    }

    @Test
    fun fullerReadKeepsSevenByteUidWhenFourBytesArePrefix() {
        assertEquals("04AABBCCDDEE80", NfcUid.fullerRead("04AABBCC", "04AABBCCDDEE80"))
        assertEquals("04AABBCCDDEE801122AA", NfcUid.fullerRead("04AABBCC", "04AABBCCDDEE801122AA"))
    }

    @Test
    fun fullerReadKeepsShortReadOnMismatchFailureOrSameLength() {
        assertEquals("04AABBCC", NfcUid.fullerRead("04AABBCC", null))
        assertEquals("04AABBCC", NfcUid.fullerRead("04AABBCC", ""))
        assertEquals("04AABBCC", NfcUid.fullerRead("04AABBCC", "05AABBCCDDEE80"))
        assertEquals("04AABBCC", NfcUid.fullerRead("04AABBCC", "04AABBCC"))
        assertEquals("04AABBCC", NfcUid.fullerRead("04AABBCC", "11223344"))
        assertEquals("04AABBCC", NfcUid.fullerRead("04AABBCC", "04AABBCCDD"))
        assertEquals("04AABBCC", NfcUid.fullerRead("04AABBCC", "04AABBCCZZEE80"))
    }

    @Test
    fun fullerReadNeverTouchesAReadThatIsNotFourBytes() {
        assertEquals("04AABBCCDDEE80", NfcUid.fullerRead("04AABBCCDDEE80", "04AABBCCDDEE801122AA"))
    }
}
