package com.eventmanager.app.platform

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CloakroomScanSoundTest {

    private fun peak(samples: ShortArray): Int = samples.maxOf { abs(it.toInt()) }

    private fun zeroCrossings(samples: ShortArray): Int =
        (1 until samples.size).count { (samples[it - 1] < 0) != (samples[it] < 0) }

    @Test
    fun bothSoundsAreShort() {
        assertTrue(CloakroomScanSound.durationMs(CloakroomScanSound.accepted) in 500..800)
        assertTrue(CloakroomScanSound.durationMs(CloakroomScanSound.refused) in 500..800)
    }

    @Test
    fun bothSoundsKeepHeadroomAndUseIt() {
        val limit = (CloakroomScanSound.PEAK * Short.MAX_VALUE).toInt()
        for (samples in listOf(CloakroomScanSound.accepted, CloakroomScanSound.refused)) {
            assertTrue(peak(samples) <= limit + 1)
            assertTrue(peak(samples) >= limit - 2)
        }
    }

    @Test
    fun bothSoundsStartAndEndInSilence() {
        for (samples in listOf(CloakroomScanSound.accepted, CloakroomScanSound.refused)) {
            assertTrue(abs(samples.first().toInt()) < 200)
            assertTrue(abs(samples.last().toInt()) < 200)
        }
    }

    @Test
    fun acceptedIsHigherThanRefused() {
        val accepted = CloakroomScanSound.accepted
        val refused = CloakroomScanSound.refused
        val acceptedRate = zeroCrossings(accepted).toDouble() / accepted.size
        val refusedRate = zeroCrossings(refused).toDouble() / refused.size
        assertTrue(acceptedRate > refusedRate * 1.4)
    }

    @Test
    fun samplesPicksTheSoundOfTheVerdict() {
        assertEquals(CloakroomScanSound.accepted, CloakroomScanSound.samples(accepted = true))
        assertEquals(CloakroomScanSound.refused, CloakroomScanSound.samples(accepted = false))
    }
}
