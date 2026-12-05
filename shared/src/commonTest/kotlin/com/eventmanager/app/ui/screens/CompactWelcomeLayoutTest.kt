package com.eventmanager.app.ui.screens

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class CompactWelcomeLayoutTest {
    @Test
    fun twoOrThreeLandscapeCardsKeepTheFullRowWidth() {
        assertEquals(960.dp, compactWelcomeLandscapeRowMaxWidth(2))
        assertEquals(960.dp, compactWelcomeLandscapeRowMaxWidth(3))
    }

    @Test
    fun aSingleLandscapeCardStaysCardSized() {
        assertEquals(320.dp, compactWelcomeLandscapeRowMaxWidth(1))
        assertEquals(320.dp, compactWelcomeLandscapeRowMaxWidth(0))
    }

    @Test
    fun fourLandscapeCardsKeepTheFullRowWidth() {
        assertEquals(960.dp, compactWelcomeLandscapeRowMaxWidth(4))
    }

    @Test
    fun wideSubtitlesReserveTwoLinesOnlyWithFourCards() {
        assertEquals(1, wideWelcomeSubtitleMinLines(3))
        assertEquals(1, wideWelcomeSubtitleMinLines(1))
        assertEquals(2, wideWelcomeSubtitleMinLines(4))
    }
}
