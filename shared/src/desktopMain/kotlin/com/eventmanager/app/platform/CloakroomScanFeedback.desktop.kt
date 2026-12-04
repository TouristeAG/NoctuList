package com.eventmanager.app.platform

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.sin

actual fun playCloakroomScanFeedback(context: PlatformContext, accepted: Boolean, sound: Boolean, vibrate: Boolean) {
    if (!sound) return
    val frequency = if (accepted) 880.0 else 220.0
    val durationMs = if (accepted) 120 else 350
    val thread = Thread {
        runCatching {
            val sampleRate = 44_100f
            val samples = (sampleRate * durationMs / 1000).toInt()
            val fade = (sampleRate * 0.005f).toInt().coerceAtMost(samples / 2)
            val buffer = ByteArray(samples * 2)
            for (i in 0 until samples) {
                val envelope = when {
                    i < fade -> i.toDouble() / fade
                    i > samples - fade -> (samples - i).toDouble() / fade
                    else -> 1.0
                }
                val value = (sin(2.0 * PI * frequency * i / sampleRate) * envelope * 0.5 * Short.MAX_VALUE).toInt()
                buffer[i * 2] = (value and 0xFF).toByte()
                buffer[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
            }
            val format = AudioFormat(sampleRate, 16, 1, true, false)
            AudioSystem.getSourceDataLine(format).use { line ->
                line.open(format)
                line.start()
                line.write(buffer, 0, buffer.size)
                line.drain()
            }
        }
    }
    thread.isDaemon = true
    thread.start()
}
