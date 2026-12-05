package com.eventmanager.app.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

actual fun playCloakroomScanFeedback(context: PlatformContext, accepted: Boolean, sound: Boolean, vibrate: Boolean) {
    if (sound) runCatching { playScanSound(CloakroomScanSound.samples(accepted)) }
    if (vibrate) runCatching { playScanVibration(context, accepted) }
}

/**
 * Plays on the media stream: the volume keys set its level while the app is open, and it is
 * heard at the door even when the phone's ringer is off.
 */
internal fun playScanSound(samples: ShortArray) {
    val track = AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(CloakroomScanSound.SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
        )
        .setBufferSizeInBytes(samples.size * 2)
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()
    track.write(samples, 0, samples.size)
    track.play()
    Handler(Looper.getMainLooper()).postDelayed(
        { runCatching { track.release() } },
        CloakroomScanSound.durationMs(samples) + 250L,
    )
}

/** Accepted: a light tick then a firm one. Refused: two long heavy buzzes. */
private fun playScanVibration(context: PlatformContext, accepted: Boolean) {
    val ctx = context.androidContext
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        ctx.getSystemService(Vibrator::class.java)
    } ?: return
    val timings = if (accepted) longArrayOf(0L, 22L, 55L, 38L) else longArrayOf(0L, 150L, 90L, 220L)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val amplitudes = if (accepted) intArrayOf(0, 140, 0, 255) else intArrayOf(0, 255, 0, 255)
        vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(timings, -1)
    }
}
