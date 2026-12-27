package com.eventmanager.app.ui.components.richdoc

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mohamedrejeb.richeditor.model.RichTextState
import com.mohamedrejeb.richeditor.ui.BasicRichTextEditor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Typing settles into one undo step after this pause. */
internal const val CHECKPOINT_DELAY_MS = 700L

/** Records typing in [history] as one undo step once it pauses. */
@Composable
fun RecordTypingPauses(history: RichStatesHistory) {
    LaunchedEffect(history) {
        snapshotFlow { history.changeKey() }.collectLatest {
            delay(CHECKPOINT_DELAY_MS)
            history.checkpoint()
        }
    }
}

/** Links are not opened while the text is being written. */
private val inertLinks = object : UriHandler {
    override fun openUri(uri: String) = Unit
}

/** ⌘ or Ctrl + B, I, U, Z, Shift+Z and Y on the editor that has the focus. */
fun Modifier.richShortcuts(
    state: () -> RichTextState?,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAction: () -> Unit,
): Modifier = onPreviewKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown || !(event.isMetaPressed || event.isCtrlPressed)) return@onPreviewKeyEvent false
    fun format(block: (RichTextState) -> Unit): Boolean {
        val target = state() ?: return false
        onAction()
        block(target)
        onAction()
        return true
    }
    when (event.key) {
        Key.Z -> {
            if (event.isShiftPressed) onRedo() else onUndo()
            true
        }
        Key.Y -> {
            onRedo()
            true
        }
        Key.B -> format(RichTextActions::toggleBold)
        Key.I -> format(RichTextActions::toggleItalic)
        Key.U -> format(RichTextActions::toggleUnderline)
        else -> false
    }
}

/** The page: a column of text and tables, at most 820 dp wide, like a sheet of paper. */
@Composable
fun RichDocEditor(model: RichDocEditorModel, modifier: Modifier = Modifier, compact: Boolean = false) {
    LaunchedEffect(model) {
        snapshotFlow { model.changeKey() }.collectLatest {
            delay(CHECKPOINT_DELAY_MS)
            model.checkpoint()
        }
    }
    RichPasteScope(
        onPaste = { clip ->
            val target = model.active
            val blocks = if (target == null) emptyList() else clip.toBlocks(rtfToBlocks())
            if (target == null || blocks.isEmpty()) {
                false
            } else {
                model.paste(target, blocks)
                true
            }
        },
        onCopy = { model.copySelection() },
    ) {
        CompositionLocalProvider(LocalUriHandler provides inertLinks) {
            Box(
                modifier
                    .verticalScroll(rememberScrollState())
                    .richShortcuts({ model.active }, model::undo, model::redo, model::checkpoint),
                contentAlignment = Alignment.TopCenter,
            ) {
                val colors = MaterialTheme.colorScheme
                Surface(
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                        .padding(vertical = if (compact) 0.dp else 8.dp)
                        .border(1.dp, colors.outlineVariant, RoundedCornerShape(if (compact) 8.dp else 4.dp)),
                    color = colors.surface,
                    shape = RoundedCornerShape(if (compact) 8.dp else 4.dp),
                    shadowElevation = if (compact) 0.dp else 2.dp,
                ) {
                    Column(
                        Modifier.padding(horizontal = if (compact) 16.dp else 56.dp, vertical = if (compact) 16.dp else 48.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (segment in model.segments) {
                            key(segment) {
                                when (segment) {
                                    is DocSegment.Text -> RichDocTextField(segment.state, model, Modifier.fillMaxWidth().heightIn(min = 24.dp))
                                    is DocSegment.Table -> RichTableBlock(model, segment, Modifier.padding(vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One editor of the page (a text segment or a table cell). */
@Composable
internal fun RichDocTextField(state: RichTextState, model: RichDocEditorModel, modifier: Modifier = Modifier, bold: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val requester = remember { FocusRequester() }
    val linkColor = colors.primary
    LaunchedEffect(state, linkColor) {
        state.config.linkColor = linkColor
        state.config.linkTextDecoration = TextDecoration.Underline
    }
    val wanted = model.focusRequest
    LaunchedEffect(wanted) {
        if (wanted === state) {
            withFrameNanos { }
            runCatching { requester.requestFocus() }
            if (model.focusRequest === state) model.focusRequest = null
        }
    }
    BasicRichTextEditor(
        state = state,
        modifier = modifier
            .focusRequester(requester)
            .onFocusChanged {
                if (it.isFocused) {
                    model.active = state
                    model.activeCell = model.cellOf(state)
                }
            },
        // From the theme, so the editor writes in the app's Nunito like every other field.
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            fontSize = 16.sp,
            lineHeight = 1.45.em,
            color = colors.onSurface,
            fontWeight = if (bold) FontWeight.Bold else null,
        ),
        cursorBrush = SolidColor(colors.primary),
    )
}
