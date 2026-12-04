package com.eventmanager.app.platform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * The two sounds of a cloakroom scan, synthesized once as 16-bit mono PCM so both platforms
 * play exactly the same thing. Accepted is a bright two-note chime that rises; refused is a
 * low, soft double knock that falls. Both are short enough to keep up with a queue.
 */
object CloakroomScanSound {
    const val SAMPLE_RATE = 44_100

    /** Loudest sample of both sounds, as a share of full scale: headroom for small speakers. */
    const val PEAK = 0.72

    val accepted: ShortArray by lazy { render(ACCEPTED_NOTES, totalMs = 620) }
    val refused: ShortArray by lazy { render(REFUSED_NOTES, totalMs = 460) }

    fun samples(accepted: Boolean): ShortArray = if (accepted) this.accepted else refused

    fun durationMs(samples: ShortArray): Long = samples.size * 1000L / SAMPLE_RATE

    /** One harmonic of a note: frequency multiple, level, and how much faster it dies away. */
    private class Partial(val multiple: Double, val level: Double, val decaySpeed: Double)

    private class Note(
        val frequency: Double,
        val startMs: Int,
        val level: Double,
        /** Time for the note to fall to about a third of its level. */
        val decayMs: Double,
        val partials: List<Partial>,
    )

    /** Bell-like: a clear fundamental, a little octave and twelfth that fade first. */
    private val BELL = listOf(
        Partial(1.0, 1.0, 1.0),
        Partial(2.0, 0.28, 1.6),
        Partial(3.0, 0.10, 2.4),
    )

    /** Wood-like: odd harmonics only, so a low note still carries on a phone speaker. */
    private val WOOD = listOf(
        Partial(1.0, 1.0, 1.0),
        Partial(3.0, 0.34, 1.5),
        Partial(5.0, 0.12, 2.2),
    )

    // B5 then E6, a rising fourth, with a faint E7 glint on the second note.
    private val ACCEPTED_NOTES = listOf(
        Note(frequency = 987.77, startMs = 0, level = 0.75, decayMs = 70.0, partials = BELL),
        Note(frequency = 1318.51, startMs = 85, level = 1.0, decayMs = 170.0, partials = BELL),
        Note(frequency = 2637.02, startMs = 85, level = 0.16, decayMs = 80.0, partials = BELL.take(1)),
    )

    // E flat 4 then A3, falling.
    private val REFUSED_NOTES = listOf(
        Note(frequency = 311.13, startMs = 0, level = 1.0, decayMs = 85.0, partials = WOOD),
        Note(frequency = 220.0, startMs = 170, level = 1.0, decayMs = 105.0, partials = WOOD),
    )

    private const val ATTACK_MS = 4.0
    private const val RELEASE_MS = 25.0

    private fun render(notes: List<Note>, totalMs: Int): ShortArray {
        val count = SAMPLE_RATE * totalMs / 1000
        val mix = DoubleArray(count)
        for (note in notes) {
            val start = SAMPLE_RATE * note.startMs / 1000
            for (i in start until count) {
                val t = (i - start).toDouble() / SAMPLE_RATE
                val attack = (t * 1000.0 / ATTACK_MS).coerceAtMost(1.0)
                var value = 0.0
                for (partial in note.partials) {
                    val decay = exp(-t * 1000.0 * partial.decaySpeed / note.decayMs)
                    value += partial.level * decay * sin(2.0 * PI * note.frequency * partial.multiple * t)
                }
                mix[i] += note.level * attack * value
            }
        }
        // Fade the tail to silence so the end never clicks.
        val release = (SAMPLE_RATE * RELEASE_MS / 1000.0).toInt().coerceAtMost(count)
        for (i in 0 until release) {
            mix[count - 1 - i] *= i.toDouble() / release
        }
        val loudest = mix.maxOf { abs(it) }.takeIf { it > 0.0 } ?: 1.0
        val scale = PEAK * Short.MAX_VALUE / loudest
        return ShortArray(count) { (mix[it] * scale).toInt().toShort() }
    }
}
