package com.eventmanager.app.platform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The two sounds of a cloakroom scan, synthesized once as 16-bit mono PCM so both platforms
 * play exactly the same thing. Both are two notes on a marimba played with a soft mallet, in a
 * small room: accepted rises, refused falls and sits lower. They are meant to be heard hundreds
 * of times in a shift, so nothing in them is bright, buzzy or long.
 */
object CloakroomScanSound {
    const val SAMPLE_RATE = 44_100

    /** Loudest sample of both sounds, as a share of full scale: headroom for small speakers. */
    const val PEAK = 0.6

    val accepted: ShortArray by lazy { render(ACCEPTED_NOTES) }
    val refused: ShortArray by lazy { render(REFUSED_NOTES) }

    fun samples(accepted: Boolean): ShortArray = if (accepted) this.accepted else refused

    fun durationMs(samples: ShortArray): Long = samples.size * 1000L / SAMPLE_RATE

    private class Note(val frequency: Double, val startMs: Int, val level: Double)

    // C5 then G5, a rising fifth.
    private val ACCEPTED_NOTES = listOf(
        Note(frequency = 523.25, startMs = 0, level = 0.8),
        Note(frequency = 783.99, startMs = 95, level = 1.0),
    )

    // G4 then D4, a falling fourth.
    private val REFUSED_NOTES = listOf(
        Note(frequency = 392.0, startMs = 0, level = 1.0),
        Note(frequency = 293.66, startMs = 140, level = 1.0),
    )

    private const val TOTAL_MS = 700

    /** One mode of the bar: frequency multiple, level, and seconds to fall to about a third. */
    private class Mode(val ratio: Double, val level: Double, val decay: Double)

    /** The frequency the decay times below are written for; lower bars ring a little longer. */
    private const val REFERENCE_FREQUENCY = 523.25

    /** How long the mallet takes to leave the bar. */
    private const val ATTACK_SECONDS = 0.003

    /** The felt of the mallet on the wood: a short, dull thud under each note. */
    private const val THUD_MS = 14
    private const val THUD_CUTOFF_HZ = 1100.0
    private const val THUD_LEVEL = 0.3

    /** Final fade to silence, so the end never clicks. */
    private const val RELEASE_MS = 100

    private fun render(notes: List<Note>): ShortArray {
        val count = SAMPLE_RATE * TOTAL_MS / 1000
        val mix = DoubleArray(count)
        notes.forEachIndexed { index, note ->
            val start = SAMPLE_RATE * note.startMs / 1000
            addBar(mix, start, note)
            addThud(mix, start, note.level, seed = 1234 + index * 77)
        }
        addRoom(mix)
        val release = (SAMPLE_RATE * RELEASE_MS / 1000).coerceAtMost(count)
        for (i in 0 until release) {
            mix[count - 1 - i] *= i.toDouble() / release
        }
        val loudest = mix.maxOf { abs(it) }.takeIf { it > 0.0 } ?: 1.0
        val scale = PEAK * Short.MAX_VALUE / loudest
        return ShortArray(count) { (mix[it] * scale).toInt().toShort() }
    }

    /**
     * A marimba bar: the fundamental, then the two overtones a real bar has (they are not whole
     * multiples, which is what makes it sound like wood and not like a beep), dying away fast.
     */
    private fun addBar(mix: DoubleArray, start: Int, note: Note) {
        val stretch = sqrt(REFERENCE_FREQUENCY / note.frequency)
        val modes = listOf(
            Mode(1.0, 1.0, 0.16 * stretch),
            Mode(3.98, 0.2, 0.04 * stretch),
            Mode(9.6, 0.05, 0.016),
        ).filter { note.frequency * it.ratio < SAMPLE_RATE * 0.45 }
        for (i in start until mix.size) {
            val t = (i - start).toDouble() / SAMPLE_RATE
            val attack = if (t < ATTACK_SECONDS) 0.5 - 0.5 * cos(PI * t / ATTACK_SECONDS) else 1.0
            var value = 0.0
            for (mode in modes) {
                value += mode.level * exp(-t / mode.decay) * sin(2.0 * PI * note.frequency * mode.ratio * t)
            }
            mix[i] += note.level * attack * value
        }
    }

    /** Low-passed noise from a fixed sequence, so the sound is the same on every device. */
    private fun addThud(mix: DoubleArray, start: Int, level: Double, seed: Int) {
        val length = SAMPLE_RATE * THUD_MS / 1000
        val fadeIn = SAMPLE_RATE / 1000
        val smoothing = 1.0 - exp(-2.0 * PI * THUD_CUTOFF_HZ / SAMPLE_RATE)
        var state = seed
        var filtered = 0.0
        for (i in 0 until length) {
            if (start + i >= mix.size) break
            state = state * 1664525 + 1013904223
            val noise = state.toUInt().toDouble() / 2147483648.0 - 1.0
            filtered += smoothing * (noise - filtered)
            val fall = 1.0 - i.toDouble() / length
            val rise = (i.toDouble() / fadeIn).coerceAtMost(1.0)
            mix[start + i] += level * THUD_LEVEL * filtered * fall * fall * rise
        }
    }

    private val ROOM_ECHOES_MS = doubleArrayOf(29.7, 37.1, 41.1, 43.7)
    private val ROOM_DIFFUSERS_MS = doubleArrayOf(5.0, 1.7)
    private const val ROOM_FEEDBACK = 0.5
    private const val ROOM_DAMPING = 0.35
    private const val ROOM_MIX = 0.16

    /** A little small-room reverberation: four damped echoes, then two diffusers. */
    private fun addRoom(mix: DoubleArray) {
        val wet = DoubleArray(mix.size)
        for (echoMs in ROOM_ECHOES_MS) {
            val line = DoubleArray((SAMPLE_RATE * echoMs / 1000.0).toInt())
            var position = 0
            var damped = 0.0
            for (i in mix.indices) {
                val out = line[position]
                damped += ROOM_DAMPING * (out - damped)
                line[position] = mix[i] + ROOM_FEEDBACK * damped
                position = (position + 1) % line.size
                wet[i] += out * 0.25
            }
        }
        for (diffuserMs in ROOM_DIFFUSERS_MS) {
            val line = DoubleArray((SAMPLE_RATE * diffuserMs / 1000.0).toInt())
            var position = 0
            for (i in wet.indices) {
                val out = line[position]
                val input = wet[i]
                line[position] = input + 0.5 * out
                wet[i] = out - 0.5 * input
                position = (position + 1) % line.size
            }
        }
        for (i in mix.indices) {
            mix[i] += ROOM_MIX * wet[i]
        }
    }
}
