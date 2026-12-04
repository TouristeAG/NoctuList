package com.eventmanager.app.platform

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.Handler
import android.os.Looper

actual fun playCloakroomScanFeedback(context: PlatformContext, accepted: Boolean, sound: Boolean, vibrate: Boolean) {
    if (sound) runCatching {
        val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
        val tone = if (accepted) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_NACK
        generator.startTone(tone)
        Handler(Looper.getMainLooper()).postDelayed({ runCatching { generator.release() } }, 600L)
    }
    if (vibrate) runCatching {
        val ctx = context.androidContext
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Vibrator::class.java)
        } ?: return@runCatching
        val ms = if (accepted) 40L else 250L
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(ms)
        }
    }
}
