package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eventmanager.app.photobooth.PhotoBoothUseQuestion
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.photobooth_use_dialog_title
import com.eventmanager.app.resources.photobooth_use_field_no
import com.eventmanager.app.resources.photobooth_use_field_question
import com.eventmanager.app.resources.photobooth_use_field_yes
import com.eventmanager.app.resources.photobooth_use_no_default
import com.eventmanager.app.resources.photobooth_use_org_fallback
import com.eventmanager.app.resources.photobooth_use_preset_all
import com.eventmanager.app.resources.photobooth_use_preset_communication
import com.eventmanager.app.resources.photobooth_use_preset_internal
import com.eventmanager.app.resources.photobooth_use_presets
import com.eventmanager.app.resources.photobooth_use_question_all
import com.eventmanager.app.resources.photobooth_use_question_communication
import com.eventmanager.app.resources.photobooth_use_question_internal
import com.eventmanager.app.resources.photobooth_use_yes_default
import com.eventmanager.app.resources.save
import com.eventmanager.app.ui.screens.cloakroom.CloakroomDialogShell
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The question and its two answers as they are shown: the organisation's own words, else the app's. */
internal class UseQuestionTexts(val question: String, val yes: String, val no: String)

/** The ready-made wordings of the question. The first one is what an empty text stands for. */
internal enum class UseQuestionPreset(val nameRes: StringResource, val questionRes: StringResource) {
    COMMUNICATION(Res.string.photobooth_use_preset_communication, Res.string.photobooth_use_question_communication),
    INTERNAL(Res.string.photobooth_use_preset_internal, Res.string.photobooth_use_question_internal),
    ALL(Res.string.photobooth_use_preset_all, Res.string.photobooth_use_question_all),
}

@Composable
private fun orgNameOrFallback(orgName: String): String =
    orgName.trim().ifEmpty { stringResource(Res.string.photobooth_use_org_fallback) }

@Composable
internal fun presetQuestion(preset: UseQuestionPreset, orgName: String): String =
    stringResource(preset.questionRes, orgNameOrFallback(orgName))

/** [question] as the booth shows it, every empty text replaced by the app's wording with [orgName] in it. */
@Composable
internal fun useQuestionTexts(question: PhotoBoothUseQuestion, orgName: String): UseQuestionTexts = UseQuestionTexts(
    question = question.question.ifBlank { presetQuestion(UseQuestionPreset.COMMUNICATION, orgName) },
    yes = question.yes.ifBlank { stringResource(Res.string.photobooth_use_yes_default) },
    no = question.no.ifBlank { stringResource(Res.string.photobooth_use_no_default) },
)

/**
 * The question laid over the sending screen: the photos go up behind it, and the link only shows once the group
 * answered. Two answers of the same size, so neither is pushed. Nothing behind can be touched meanwhile.
 */
@Composable
internal fun PhotoBoothUseQuestionOverlay(texts: UseQuestionTexts, onAnswer: (allowed: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxWidth < 600.dp
        Surface(
            shape = BoothCardShape,
            color = colors.surface,
            border = BorderStroke(1.dp, colors.outline.copy(alpha = 0.28f)),
            shadowElevation = 12.dp,
            modifier = Modifier.padding(if (compact) 16.dp else 32.dp).widthIn(max = 620.dp).fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(if (compact) 22.dp else 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.height(if (compact) 16.dp else 20.dp))
                Text(
                    text = texts.question,
                    style = boothText(if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, FontWeight.Bold, 0.1f),
                    color = colors.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(if (compact) 22.dp else 28.dp))
                val answers: @Composable (Modifier) -> Unit = { m ->
                    Button(onClick = { onAnswer(true) }, shape = RoundedCornerShape(18.dp), modifier = m.heightIn(min = 64.dp)) {
                        Text(texts.yes, style = boothText(MaterialTheme.typography.titleMedium, FontWeight.ExtraBold, 0.2f), textAlign = TextAlign.Center)
                    }
                    OutlinedButton(
                        onClick = { onAnswer(false) },
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(2.dp, colors.primary),
                        modifier = m.heightIn(min = 64.dp),
                    ) {
                        Text(texts.no, style = boothText(MaterialTheme.typography.titleMedium, FontWeight.ExtraBold, 0.2f), textAlign = TextAlign.Center)
                    }
                }
                if (compact) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) { answers(Modifier.fillMaxWidth()) }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) { answers(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * The small window where an administrator words the question: a ready-made template to start from, then the
 * question and the two answers, each free to rewrite. A text left as the app wrote it is stored empty, so the booth
 * keeps showing it in its own language.
 */
@Composable
internal fun PhotoBoothUseQuestionDialog(
    initial: PhotoBoothUseQuestion,
    orgName: String,
    onSave: (PhotoBoothUseQuestion) -> Unit,
    onDismiss: () -> Unit,
) {
    val shown = useQuestionTexts(initial, orgName)
    val presets = UseQuestionPreset.entries.associateWith { presetQuestion(it, orgName) }
    val defaultQuestion = presets.getValue(UseQuestionPreset.COMMUNICATION)
    val defaultYes = stringResource(Res.string.photobooth_use_yes_default)
    val defaultNo = stringResource(Res.string.photobooth_use_no_default)
    var question by remember { mutableStateOf(shown.question) }
    var yes by remember { mutableStateOf(shown.yes) }
    var no by remember { mutableStateOf(shown.no) }
    CloakroomDialogShell(
        title = stringResource(Res.string.photobooth_use_dialog_title),
        onDismiss = onDismiss,
        confirmLabel = stringResource(Res.string.save),
        confirmEnabled = question.isNotBlank() && yes.isNotBlank() && no.isNotBlank(),
        onConfirm = {
            val q = PhotoBoothUseQuestion.cleanQuestion(question)
            val y = PhotoBoothUseQuestion.cleanAnswer(yes)
            val n = PhotoBoothUseQuestion.cleanAnswer(no)
            onSave(
                initial.copy(
                    question = if (q == defaultQuestion) "" else q,
                    yes = if (y == defaultYes) "" else y,
                    no = if (n == defaultNo) "" else n,
                ),
            )
        },
        desktopMaxWidth = 560.dp,
    ) {
        Text(
            stringResource(Res.string.photobooth_use_presets),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UseQuestionPreset.entries.forEach { preset ->
                val text = presets.getValue(preset)
                FilterChip(
                    selected = question.trim() == text,
                    onClick = {
                        question = text
                        yes = defaultYes
                        no = defaultNo
                    },
                    label = { Text(stringResource(preset.nameRes)) },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = question,
            onValueChange = { question = it.take(PhotoBoothUseQuestion.QUESTION_MAX) },
            label = { Text(stringResource(Res.string.photobooth_use_field_question)) },
            minLines = 3,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = yes,
            onValueChange = { yes = it.take(PhotoBoothUseQuestion.ANSWER_MAX) },
            label = { Text(stringResource(Res.string.photobooth_use_field_yes)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = no,
            onValueChange = { no = it.take(PhotoBoothUseQuestion.ANSWER_MAX) },
            label = { Text(stringResource(Res.string.photobooth_use_field_no)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
