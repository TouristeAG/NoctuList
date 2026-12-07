package com.eventmanager.app.photobooth

data class CaptureStep(val shotIndex: Int, val shotCount: Int, val countdownSeconds: Int)

object CaptureSequence {
    val TIMER_CHOICES = listOf(3, 5, 10)
    const val DEFAULT_TIMER = 5
    const val BETWEEN_SHOTS_SECONDS = 3

    /** The first shot waits the chosen timer, the following ones a fixed short delay. */
    fun steps(mode: PhotoBoothMode, timerSeconds: Int): List<CaptureStep> =
        List(mode.shots) { i -> CaptureStep(i, mode.shots, if (i == 0) timerSeconds else BETWEEN_SHOTS_SECONDS) }
}
