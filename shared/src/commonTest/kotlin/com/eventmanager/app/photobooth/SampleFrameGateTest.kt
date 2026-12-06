package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class SampleFrameGateTest {
    private fun frame() = PhotoFrame(2, 2, IntArray(4))
    private val gate = SampleFrameGate()

    @Test fun aFramePresentBeforeTheSessionStartIsRefused() {
        val old = frame()
        gate.onFrame(old, ready = true, epoch = 0)
        // The group leaves; the camera still holds its last frame and sends it again.
        gate.onFrame(old, ready = true, epoch = 1)
        assertNull(gate.usable(epoch = 1))
    }

    @Test fun theFirstLaterFrameIsAccepted() {
        val old = frame()
        gate.onFrame(old, ready = true, epoch = 0)
        assertNull(gate.usable(epoch = 1))
        val fresh = frame()
        gate.onFrame(fresh, ready = true, epoch = 1)
        assertSame(fresh, gate.usable(epoch = 1))
        val next = frame()
        gate.onFrame(next, ready = true, epoch = 1)
        assertSame(next, gate.usable(epoch = 1))
    }

    @Test fun theFirstFrameSeenIsRefused() {
        // Whatever the camera holds when the booth starts watching may be an older group's.
        val held = frame()
        gate.onFrame(held, ready = true, epoch = 3)
        assertNull(gate.usable(epoch = 3))
        val fresh = frame()
        gate.onFrame(fresh, ready = true, epoch = 3)
        assertSame(fresh, gate.usable(epoch = 3))
    }

    @Test fun leavingReadyClearsIt() {
        gate.onFrame(frame(), ready = true, epoch = 0)
        val shown = frame()
        gate.onFrame(shown, ready = true, epoch = 0)
        gate.onFrame(shown, ready = false, epoch = 0)
        assertNull(gate.usable(epoch = 0))
        // Back to READY with the same frame: still refused until a new one arrives.
        gate.onFrame(shown, ready = true, epoch = 0)
        assertNull(gate.usable(epoch = 0))
        gate.onFrame(null, ready = false, epoch = 0)
        val fresh = frame()
        gate.onFrame(fresh, ready = true, epoch = 0)
        assertSame(fresh, gate.usable(epoch = 0))
    }

    @Test fun aSessionEndClearsIt() {
        gate.onFrame(frame(), ready = true, epoch = 0)
        val last = frame()
        gate.onFrame(last, ready = true, epoch = 0)
        assertSame(last, gate.usable(epoch = 0))
        // No new frame since the end (a stalled camera): nothing usable.
        assertNull(gate.usable(epoch = 1))
        gate.onFrame(last, ready = true, epoch = 1)
        assertNull(gate.usable(epoch = 1))
    }
}
