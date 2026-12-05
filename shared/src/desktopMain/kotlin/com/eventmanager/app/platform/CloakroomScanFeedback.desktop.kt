package com.eventmanager.app.platform

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem

actual fun playCloakroomScanFeedback(context: PlatformContext, accepted: Boolean, sound: Boolean, vibrate: Boolean) {
    if (!sound) return
    playSamplesOnDaemonThread(CloakroomScanSound.samples(accepted))
}

/** Plays 16-bit mono PCM at the cloakroom sample rate on its own daemon thread; failures are swallowed. */
internal fun playSamplesOnDaemonThread(samples: ShortArray) {
    val thread = Thread {
        runCatching {
            val buffer = ByteArray(samples.size * 2)
            for (i in samples.indices) {
                val value = samples[i].toInt()
                buffer[i * 2] = (value and 0xFF).toByte()
                buffer[i * 2 + 1] = ((value shr 8) and 0xFF).toByte()
            }
            val format = AudioFormat(CloakroomScanSound.SAMPLE_RATE.toFloat(), 16, 1, true, false)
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
