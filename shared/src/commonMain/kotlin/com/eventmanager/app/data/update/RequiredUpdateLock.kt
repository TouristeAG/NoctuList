package com.eventmanager.app.data.update

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Set once this app learns that its version is below the manifest's `minSupportedVersionCode`.
 * From then on the app writes nothing anywhere until it is updated: an outdated version keeps old
 * formats and rules (for example it rewrote portal pages in a format the portal no longer reads).
 * Never released while the app runs; the update restarts the app. Optional updates never set it.
 */
object RequiredUpdateLock {
    private val _engaged = MutableStateFlow(false)
    val engaged: StateFlow<Boolean> = _engaged.asStateFlow()

    val isEngaged: Boolean get() = _engaged.value

    fun engage() {
        if (_engaged.value) return
        _engaged.value = true
        println("Update: mandatory update found, every write is paused until the app is updated")
    }

    /** Thrown by remote writes while [engaged]; the caller's usual failure path keeps the data local. */
    class PausedException : IllegalStateException("Mandatory update required: writes are paused")

    fun checkWritable() {
        if (_engaged.value) throw PausedException()
    }
}
