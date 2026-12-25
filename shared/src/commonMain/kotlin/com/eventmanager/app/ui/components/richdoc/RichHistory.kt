package com.eventmanager.app.ui.components.richdoc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Undo and redo over settled snapshots of a document. The last recorded snapshot is the current
 * state; [undo] steps back to the one before it.
 */
class RichHistory<T>(private val max: Int = 100) {
    private val past = ArrayList<T>()
    private val future = ArrayList<T>()

    var canUndo: Boolean by mutableStateOf(false)
        private set
    var canRedo: Boolean by mutableStateOf(false)
        private set

    /** Records a new state. A snapshot equal to the last one is ignored; a new one clears redo. */
    fun record(snapshot: T) {
        if (past.lastOrNull() == snapshot) return
        past += snapshot
        future.clear()
        while (past.size > max) past.removeAt(0)
        refresh()
    }

    /** The state before [current], or null when there is none. */
    fun undo(current: T): T? {
        record(current)
        if (past.size < 2) return null
        future += past.removeAt(past.lastIndex)
        refresh()
        return past.last()
    }

    /** The state undone last, or null when [current] moved on since (or nothing was undone). */
    fun redo(current: T): T? {
        record(current)
        if (future.isEmpty()) return null
        val next = future.removeAt(future.lastIndex)
        past += next
        refresh()
        return next
    }

    /** Forgets everything; [snapshot] becomes the only state. */
    fun reset(snapshot: T) {
        past.clear()
        future.clear()
        past += snapshot
        refresh()
    }

    private fun refresh() {
        canUndo = past.size >= 2
        canRedo = future.isNotEmpty()
    }
}
