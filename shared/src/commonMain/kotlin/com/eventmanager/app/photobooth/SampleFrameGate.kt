package com.eventmanager.app.photobooth

/**
 * Which live frame the camera cards may draw from: only one that reached the booth during the current session
 * (its [PhotoBoothSession.epoch]) while the camera was ready. The cameras keep their last frame in memory, so the
 * frame already there when the booth starts watching, when a session ends or when the camera stops being ready
 * may show the previous group: it is refused, and the first frame after it is the first one accepted.
 * Safe to use from the UI thread and from a collecting thread.
 */
class SampleFrameGate {
    private var started = false
    private var epoch = 0
    private var lastSeen: PhotoFrame? = null
    private var stale: PhotoFrame? = null
    private var usable: PhotoFrame? = null

    /** Each emission of the camera: its latest frame, whether it is ready, and the session's current epoch. */
    @Synchronized
    fun onFrame(frame: PhotoFrame?, ready: Boolean, epoch: Int) {
        if (!started) {
            started = true
            this.epoch = epoch
            lastSeen = frame
            stale = frame
            return
        }
        follow(epoch)
        lastSeen = frame
        if (!ready || frame == null) {
            usable = null
            stale = frame
            return
        }
        if (frame === stale) return
        stale = null
        usable = frame
    }

    /** The latest accepted frame of the session [epoch], or null. */
    @Synchronized
    fun usable(epoch: Int): PhotoFrame? {
        follow(epoch)
        return usable
    }

    /** A new session: what the camera held until now belongs to the group that left. */
    private fun follow(epoch: Int) {
        if (epoch == this.epoch) return
        this.epoch = epoch
        stale = lastSeen
        usable = null
    }
}
