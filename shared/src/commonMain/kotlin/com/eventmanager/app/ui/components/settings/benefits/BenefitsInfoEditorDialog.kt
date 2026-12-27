package com.eventmanager.app.ui.components.settings.benefits

import com.eventmanager.app.ui.components.settings.SettingsButton
import com.eventmanager.app.ui.components.settings.SettingsAlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.portal.info.InfoDoc
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.DialogWindowFollowsScreenSize
import com.eventmanager.app.ui.components.richdoc.DocSegment
import com.eventmanager.app.ui.components.richdoc.RichDocEditor
import com.eventmanager.app.ui.components.richdoc.RichDocEditorModel
import com.eventmanager.app.ui.components.richdoc.RichTableMenu
import com.eventmanager.app.ui.components.richdoc.RichToolbar
import com.eventmanager.app.ui.components.richdoc.RichToolbarConfig
import com.eventmanager.app.ui.components.richdoc.WebDocEditor
import com.eventmanager.app.ui.components.richdoc.webDocEditorSupported
import org.jetbrains.compose.resources.stringResource

/** The volunteer benefits text, written like a document. */
@Composable
fun BenefitsInfoEditorDialog(initial: InfoDoc, onSave: (InfoDoc) -> Unit, onDismiss: () -> Unit) {
    // A computer with a web engine gets the full document editor in its own window.
    if (webDocEditorSupported()) {
        val title = stringResource(Res.string.benefits_info_title)
        val json = remember(initial) { initial.toJson() }
        WebDocEditor(
            title = title,
            initialJson = json,
            onSave = { saved -> InfoDoc.parse(saved)?.let(onSave) },
            onDismiss = onDismiss,
        )
        return
    }
    var closeRequests by remember { mutableIntStateOf(0) }
    Dialog(
        // Esc and Android back go through the same "leave without saving?" check as Cancel.
        onDismissRequest = { closeRequests++ },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        DialogWindowFollowsScreenSize()
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val compact = maxWidth < 600.dp
            Surface(
                modifier = if (compact) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.widthIn(max = 1600.dp).fillMaxWidth(0.96f).fillMaxHeight(0.94f)
                },
                shape = if (compact) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                BenefitsInfoEditorContent(initial, onSave, onDismiss, closeRequests)
            }
        }
    }
}

@Composable
internal fun BenefitsInfoEditorContent(
    initial: InfoDoc,
    onSave: (InfoDoc) -> Unit,
    onDismiss: () -> Unit,
    /** Bumped by the window (Esc, back): asks to close like Cancel does. */
    closeRequests: Int = 0,
) {
    val model = remember(initial) { RichDocEditorModel(initial) }
    val baseline = remember(model) { model.toDoc() }
    var leaving by remember { mutableStateOf(false) }
    fun close() {
        if (model.toDoc() == baseline) onDismiss() else leaving = true
    }
    LaunchedEffect(closeRequests) { if (closeRequests > 0) close() }
    var saveError by remember { mutableStateOf<String?>(null) }
    val tooLarge = stringResource(Res.string.benefits_info_too_large)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 700.dp
        val pad = if (wide) 24.dp else 12.dp
        // Ready to type on a computer; on a phone the keyboard waits for a tap.
        LaunchedEffect(model, wide) {
            if (wide && model.active == null) model.focusRequest = (model.segments.firstOrNull() as? DocSegment.Text)?.state
        }
        Column(Modifier.fillMaxSize().padding(pad)) {
            Text(stringResource(Res.string.benefits_info_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.padding(top = 12.dp))
            RichToolbar(
                state = model.active,
                config = RichToolbarConfig.BENEFITS,
                wrap = wide,
                canUndo = model.canUndo,
                canRedo = model.canRedo,
                onUndo = model::undo,
                onRedo = model::redo,
                onAction = model::checkpoint,
                tableMenu = { RichTableMenu(model) },
            )
            RichDocEditor(model, Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp), compact = !wide)
            saveError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { close() }) { Text(stringResource(Res.string.cancel)) }
                SettingsButton(onClick = {
                    val doc = model.toDoc()
                    if (doc.toJson().length > InfoDoc.MAX_JSON_CHARS) {
                        saveError = tooLarge
                    } else {
                        saveError = null
                        onSave(doc)
                    }
                }) { Text(stringResource(Res.string.save)) }
            }
        }
    }

    if (leaving) {
        SettingsAlertDialog(
            onDismissRequest = { leaving = false },
            text = { Text(stringResource(Res.string.certificate_leave_unsaved)) },
            confirmButton = {
                TextButton(onClick = {
                    leaving = false
                    onDismiss()
                }) { Text(stringResource(Res.string.certificate_leave)) }
            },
            dismissButton = { TextButton(onClick = { leaving = false }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}
