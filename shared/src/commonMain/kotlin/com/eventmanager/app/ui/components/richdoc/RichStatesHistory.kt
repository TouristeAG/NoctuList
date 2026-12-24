package com.eventmanager.app.ui.components.richdoc

import androidx.compose.ui.text.TextRange
import com.mohamedrejeb.richeditor.model.RichTextState

/**
 * Undo and redo over a fixed set of editors (the blocks of a certificate). A snapshot is the HTML
 * of every editor; restoring one only touches the editors that differ, so the caret stays put.
 */
class RichStatesHistory(private val states: List<RichTextState>, max: Int = 100) {
    private val history = RichHistory<List<String>>(max)
    private var last: List<String> = snapshot()

    init {
        history.record(last)
    }

    val canUndo: Boolean get() = history.canUndo
    val canRedo: Boolean get() = history.canRedo

    /** Changes with any text or style; watched to record typing after a pause. */
    fun changeKey(): List<Any> = states.map { it.annotatedString }

    private fun snapshot() = states.map { it.toHtml() }

    fun checkpoint() {
        val now = snapshot()
        if (now == last) return
        last = now
        history.record(now)
    }

    fun undo() {
        checkpoint()
        history.undo(last)?.let(::restore)
    }

    fun redo() {
        checkpoint()
        history.redo(last)?.let(::restore)
    }

    /** The current texts become the starting point: nothing before them can be undone. */
    fun reset() {
        last = snapshot()
        history.reset(last)
    }

    private fun restore(snapshot: List<String>) {
        states.forEachIndexed { i, state ->
            val html = snapshot.getOrNull(i) ?: return@forEachIndexed
            if (state.toHtml() == html) return@forEachIndexed
            val selection = state.selection
            state.setHtml(html)
            val length = state.annotatedString.text.length
            state.selection = TextRange(selection.start.coerceIn(0, length), selection.end.coerceIn(0, length))
        }
        last = snapshot
    }
}
