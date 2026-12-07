package com.eventmanager.app.platform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * The three sounds of the photo booth, synthesized once as 16-bit mono PCM (same sample rate
 * and peak as the cloakroom scan sound) so both platforms play exactly the same thing.
 * The countdown ticks are one soft wooden marimba note each; the last tick is the same note a
 * fifth higher. The shutter is a mechanical two-part click, not a beep.
 */
object PhotoBoothSound {
    const val SAMPLE_RATE = 44_100

    /** Loudest sample of every sound, as a share of full scale. */
    const val PEAK = 0.6f

    val tick: ShortArray by lazy { renderTick(TICK_HZ) }
    val lastTick: ShortArray by lazy { renderTick(TICK_HZ * 3.0 / 2.0) }
    val shutter: ShortArray by lazy { renderShutter() }

    fun samples(kind: PhotoBoothSoundKind): ShortArray = when (kind) {
        PhotoBoothSoundKind.TICK -> tick
        PhotoBoothSoundKind.LAST_TICK -> lastTick
        PhotoBoothSoundKind.SHUTTER -> shutter
    }

    fun durationMs(samples: ShortArray): Int = (samples.size * 1000L / SAMPLE_RATE).toInt()

    // A5.
    private const val TICK_HZ = 880.0
    private const val TICK_MS = 90
    private const val TICK_ATTACK_SECONDS = 0.002
    private const val TICK_DECAY_SECONDS = 0.022
    private const val TICK_OVERTONE_RATIO = 3.98
    private const val TICK_OVERTONE_LEVEL = 0.2
    private const val TICK_OVERTONE_DECAY_SECONDS = 0.008
    private const val TICK_THUD_MS = 8
    private const val TICK_RELEASE_MS = 25

    private const val SHUTTER_MS = 180
    private const val SHUTTER_RELEASE_MS = 30

    // First part: a short burst of high-passed noise, gone after 14 ms.
    private const val CLICK_MS = 14
    private const val CLICK_SMOOTHING_HZ = 2500.0
    private const val CLICK_SEED = 4711

    // Second part: a lower thud (a falling tone plus dull noise) starting at 62 ms.
    private const val THUD_START_MS = 62
    private const val THUD_MS = 70
    private const val THUD_START_HZ = 190.0
    private const val THUD_END_HZ = 95.0
    private const val THUD_LEVEL = 0.9
    private const val THUD_NOISE_HZ = 700.0
    private const val THUD_SEED = 9173

    private fun renderTick(frequency: Double): ShortArray {
        val count = SAMPLE_RATE * TICK_MS / 1000
        val mix = DoubleArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val attack = if (t < TICK_ATTACK_SECONDS) 0.5 - 0.5 * cos(PI * t / TICK_ATTACK_SECONDS) else 1.0
            val body = exp(-t / TICK_DECAY_SECONDS) * sin(2.0 * PI * frequency * t)
            val overtone = TICK_OVERTONE_LEVEL * exp(-t / TICK_OVERTONE_DECAY_SECONDS) *
                sin(2.0 * PI * frequency * TICK_OVERTONE_RATIO * t)
            mix[i] = attack * (body + overtone)
        }
        addNoise(mix, start = 0, lengthMs = TICK_THUD_MS, level = 0.25, cutoffHz = 1100.0, seed = 1234, highPass = false)
        return finish(mix, TICK_RELEASE_MS)
    }

    private fun renderShutter(): ShortArray {
        val count = SAMPLE_RATE * SHUTTER_MS / 1000
        val mix = DoubleArray(count)
        addNoise(mix, start = 0, lengthMs = CLICK_MS, level = 1.0, cutoffHz = CLICK_SMOOTHING_HZ, seed = CLICK_SEED, highPass = true)
        val thudStart = SAMPLE_RATE * THUD_START_MS / 1000
        val thudLength = SAMPLE_RATE * THUD_MS / 1000
        var phase = 0.0
        for (i in 0 until thudLength) {
            val progress = i.toDouble() / thudLength
            val frequency = THUD_START_HZ + (THUD_END_HZ - THUD_START_HZ) * progress
            phase += 2.0 * PI * frequency / SAMPLE_RATE
            val fall = (1.0 - progress)
            val rise = (i.toDouble() / (SAMPLE_RATE / 500)).coerceAtMost(1.0)
            mix[thudStart + i] += THUD_LEVEL * 0.7 * sin(phase) * fall * fall * rise
        }
        addNoise(mix, start = thudStart, lengthMs = THUD_MS, level = THUD_LEVEL * 0.5, cutoffHz = THUD_NOISE_HZ, seed = THUD_SEED, highPass = false)
        return finish(mix, SHUTTER_RELEASE_MS)
    }

    /**
     * Noise from a fixed sequence, so the sound is the same on every run and device, smoothed
     * to a low-pass, or (high-pass) with that smoothed part taken out, and fading out.
     */
    private fun addNoise(
        mix: DoubleArray,
        start: Int,
        lengthMs: Int,
        level: Double,
        cutoffHz: Double,
        seed: Int,
        highPass: Boolean,
    ) {
        val length = SAMPLE_RATE * lengthMs / 1000
        val fadeIn = SAMPLE_RATE / 1000
        val smoothing = 1.0 - exp(-2.0 * PI * cutoffHz / SAMPLE_RATE)
        var state = seed
        var filtered = 0.0
        for (i in 0 until length) {
            if (start + i >= mix.size) break
            state = state * 1664525 + 1013904223
            val noise = state.toUInt().toDouble() / 2147483648.0 - 1.0
            filtered += smoothing * (noise - filtered)
            val shaped = if (highPass) noise - filtered else filtered
            val fall = 1.0 - i.toDouble() / length
            val rise = (i.toDouble() / fadeIn).coerceAtMost(1.0)
            mix[start + i] += level * shaped * fall * fall * rise
        }
    }

    /** Fade to silence at the end, then scale so the loudest sample is exactly [PEAK]. */
    private fun finish(mix: DoubleArray, releaseMs: Int): ShortArray {
        val count = mix.size
        val release = (SAMPLE_RATE * releaseMs / 1000).coerceAtMost(count)
        for (i in 0 until release) {
            mix[count - 1 - i] *= i.toDouble() / release
        }
        val loudest = mix.maxOf { abs(it) }.takeIf { it > 0.0 } ?: 1.0
        val scale = PEAK * Short.MAX_VALUE / loudest
        return ShortArray(count) { (mix[it] * scale).toInt().toShort() }
    }
}
