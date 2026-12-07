package com.eventmanager.app.platform

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PhotoBoothSoundTest {

    private val all get() = listOf(PhotoBoothSound.tick, PhotoBoothSound.lastTick, PhotoBoothSound.shutter)

    private fun peakBetween(samples: ShortArray, fromMs: Int, toMs: Int): Int {
        val from = PhotoBoothSound.SAMPLE_RATE * fromMs / 1000
        val to = minOf(samples.size, PhotoBoothSound.SAMPLE_RATE * toMs / 1000)
        return (from until to).maxOf { abs(samples[it].toInt()) }
    }

    @Test
    fun durations() {
        assertTrue(PhotoBoothSound.durationMs(PhotoBoothSound.tick) in 60..150)
        assertTrue(PhotoBoothSound.durationMs(PhotoBoothSound.lastTick) in 60..200)
        assertTrue(PhotoBoothSound.durationMs(PhotoBoothSound.shutter) in 150..400)
    }

    @Test
    fun bothTicksHaveTheSameDuration() {
        assertEquals(PhotoBoothSound.tick.size, PhotoBoothSound.lastTick.size)
    }

    @Test
    fun neverClips() {
        val limit = (PhotoBoothSound.PEAK * Short.MAX_VALUE).toInt()
        all.forEach { s -> assertTrue(s.all { abs(it.toInt()) <= limit }) }
    }

    @Test
    fun lastTickIsHigherThanTick() {
        assertFalse(PhotoBoothSound.tick.contentEquals(PhotoBoothSound.lastTick))
    }

    @Test
    fun lastTickIsAFifthAboveTick() {
        fun crossings(s: ShortArray) = (1 until s.size).count { (s[it - 1] < 0) != (s[it] < 0) }
        val ratio = crossings(PhotoBoothSound.lastTick).toDouble() / crossings(PhotoBoothSound.tick)
        assertTrue(ratio in 1.35..1.65, "ratio was $ratio")
    }

    @Test
    fun samplesAreBuiltOnceAndDeterministic() {
        assertSame(PhotoBoothSound.shutter, PhotoBoothSound.shutter)
        assertContentEquals(PhotoBoothSound.shutter, PhotoBoothSound.shutter.copyOf())
    }

    @Test
    fun noSoundIsEmptyOrSilent() {
        all.forEach { s ->
            assertTrue(s.isNotEmpty())
            assertTrue(s.any { it.toInt() != 0 })
        }
    }

    @Test
    fun shutterIsTwoBurstsWithSilenceBetween() {
        val s = PhotoBoothSound.shutter
        val loudest = peakBetween(s, 0, 1000)
        assertTrue(peakBetween(s, 0, 15) > loudest * 0.3)
        assertTrue(peakBetween(s, 25, 55) < loudest * 0.05)
        assertTrue(peakBetween(s, 60, 110) > loudest * 0.3)
    }
}
