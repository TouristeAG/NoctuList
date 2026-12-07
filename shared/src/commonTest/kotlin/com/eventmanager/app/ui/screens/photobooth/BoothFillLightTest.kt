package com.eventmanager.app.ui.screens.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

class BoothFillLightTest {
    private var now = 0L
    private val waits = mutableListOf<Long>()
    private val light = BoothFillLight(clock = { now }, pause = { waits += it; yield() })

    @Test fun darkBeforeAnyShot() {
        assertEquals(0f, light.alpha(now))
    }

    @Test fun whiteBeforeTheFrameIsTakenAndUntilCaptureReturns() = runBlocking {
        val release = CompletableDeferred<Unit>()
        var whiteWhenTaken = false
        var leadWhenTaken = emptyList<Long>()
        val shot = async(start = CoroutineStart.UNDISPATCHED) {
            light.during(leadMs = 150) {
                whiteWhenTaken = light.isOn.value && light.alpha(now) == 1f
                leadWhenTaken = waits.toList()
                release.await()
                "frame"
            }
        }
        assertTrue(light.isOn.value)
        assertEquals(1f, light.alpha(now))
        while (leadWhenTaken.isEmpty()) yield()
        assertEquals(listOf(150L), leadWhenTaken)
        assertTrue(whiteWhenTaken)
        now = 5_000 // however long the camera takes, still white
        assertEquals(1f, light.alpha(now))
        release.complete(Unit)
        assertEquals("frame", shot.await())
        assertFalse(light.isOn.value)
    }

    @Test fun fadesOver400msOnceCaptureReturns() = runBlocking {
        now = 1_000
        light.during(leadMs = 0) { now = 1_100; null }
        assertEquals(1f, light.alpha(1_100))
        assertEquals(0.5f, light.alpha(1_300), 0.001f)
        assertEquals(0f, light.alpha(1_500))
        assertEquals(0f, light.alpha(9_000))
    }

    @Test fun stillFlashesAndGoesDarkWhenCaptureFails() = runBlocking {
        val result = runCatching { light.during(leadMs = 0) { throw IllegalStateException("no frame") } }
        assertTrue(result.isFailure)
        assertFalse(light.isOn.value)
        assertEquals(1f, light.alpha(now))
        assertEquals(0f, light.alpha(now + 400))
    }

    @Test fun neverStaysWhiteWhenCancelled() = runBlocking {
        val job = launch(start = CoroutineStart.UNDISPATCHED) { light.during(leadMs = 150) { awaitCancellation() } }
        assertTrue(light.isOn.value)
        job.cancel()
        job.join()
        assertFalse(light.isOn.value)
        assertEquals(0f, light.alpha(now + 400))
    }

    @Test fun captureReturningNullIsPassedThrough() = runBlocking {
        assertNull(light.during(leadMs = 0) { null })
    }
}
