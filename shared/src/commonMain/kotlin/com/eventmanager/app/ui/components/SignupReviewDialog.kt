package com.eventmanager.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.onboarding.initials
import com.eventmanager.app.portal.ExistingProfile
import com.eventmanager.app.portal.ReviewField
import com.eventmanager.app.portal.ReviewOutcome
import com.eventmanager.app.portal.ReviewRow
import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm
import com.eventmanager.app.portal.existingProfile
import com.eventmanager.app.portal.reviewQueue
import com.eventmanager.app.portal.reviewRows
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.onboarding_prefill_birth_date
import com.eventmanager.app.resources.onboarding_prefill_email
import com.eventmanager.app.resources.onboarding_prefill_gender
import com.eventmanager.app.resources.onboarding_prefill_phone
import com.eventmanager.app.resources.onboarding_send_no_answer
import com.eventmanager.app.resources.signup_review_already
import com.eventmanager.app.resources.signup_review_changed
import com.eventmanager.app.resources.signup_review_failed
import com.eventmanager.app.resources.signup_review_filled_on
import com.eventmanager.app.resources.signup_review_from_onboarding
import com.eventmanager.app.resources.signup_review_intro
import com.eventmanager.app.resources.signup_review_label
import com.eventmanager.app.resources.signup_review_list_empty
import com.eventmanager.app.resources.signup_review_name
import com.eventmanager.app.resources.signup_review_photo
import com.eventmanager.app.resources.signup_review_photo_added
import com.eventmanager.app.resources.signup_review_photo_none
import com.eventmanager.app.resources.signup_review_refuse
import com.eventmanager.app.resources.signup_review_refuse_body
import com.eventmanager.app.resources.signup_review_refuse_title
import com.eventmanager.app.resources.signup_review_refused
import com.eventmanager.app.resources.signup_review_row
import com.eventmanager.app.resources.signup_review_title
import com.eventmanager.app.resources.signup_review_validate
import com.eventmanager.app.resources.signup_review_validated
import com.eventmanager.app.resources.signup_review_will_duplicate
import com.eventmanager.app.resources.signup_review_will_link
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.pillColors
import com.eventmanager.app.ui.screens.onboarding.onboardingReadOnlyMessage
import com.eventmanager.app.ui.screens.onboarding.rememberOnboardingDateFormatter
import com.eventmanager.app.ui.screens.onboarding.rememberOnboardingReadOnlyReason
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

private val REVIEW_WINDOW_WIDTH = 480.dp
private val LIST_WINDOW_WIDTH = 520.dp
private val WINDOW_MARGIN = 24.dp
private val PHOTO_SIZE = 56.dp
private val BlockShape = RoundedCornerShape(16.dp)
private val NoticeShape = RoundedCornerShape(12.dp)

/**
 * A validation or a refusal outlives the window: closing it while « Valider » runs still validates. The result is
 * then simply not shown.
 */
private val reviewWrites = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** The photo of a request, as the window shows it. The bytes live in composition state only. */
internal sealed interface ReviewPhoto {
    data object None : ReviewPhoto
    data object Loading : ReviewPhoto
    data class Loaded(val image: ImageBitmap) : ReviewPhoto

    /** There is a photo, but it could not be read: the initials stand in. */
    data object Unreadable : ReviewPhoto
}

/** The button being pressed. */
internal enum class ReviewAction { VALIDATE, REFUSE }

/** What the window says after an action, or after another device handled the request. */
internal enum class ReviewResult { VALIDATED, REFUSED, ALREADY, FAILED }

/** The review window as plain state. [rows] carry values already formatted for display. */
internal data class ReviewWindowState(
    val firstName: String,
    val fullName: String,
    val rows: List<ReviewRow>,
    val photo: ReviewPhoto,
    val existing: ExistingProfile?,
    val busy: ReviewAction?,
    val result: ReviewResult?,
    /** Why the buttons are off (offline, update); null when they work. */
    val readOnlyReason: String?,
)

/** The review window's buttons. */
internal class ReviewWindowActions(
    val onValidate: () -> Unit = {},
    val onRefuse: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** A date of the form (`yyyy-MM-dd`) in the app's date format; anything else as typed. */
private fun birthDateShown(raw: String, formatMillis: (Long) -> String): String {
    val date = runCatching { java.time.LocalDate.parse(raw.trim()) }.getOrNull() ?: return raw
    val millis = date.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    return formatMillis(millis)
}

/** The rows of [form] with the date and the gender as the app names them. */
@Composable
private fun shownRows(form: SignupFormView): List<ReviewRow> {
    val formatDate = rememberOnboardingDateFormatter()
    return reviewRows(form).map { row ->
        when (row.field) {
            ReviewField.BIRTH_DATE -> row.copy(value = birthDateShown(row.value, formatDate))
            ReviewField.GENDER -> {
                val gender = Gender.entries.firstOrNull { it.name.equals(row.value.trim(), ignoreCase = true) }
                if (gender != null) row.copy(value = genderDisplayLabel(gender)) else row
            }
            else -> row
        }
    }
}

/**
 * The review window of a request: what the person answered, the changes to the prefill, the photo, the profile
 * validation will meet, then « Refuser et supprimer » (after a confirmation) and « Valider ». The window follows
 * the form live: when another device handles it, the buttons go. Nothing of it is logged; the photo is dropped
 * with the window.
 */
@OptIn(ExperimentalResourceApi::class)
@Composable
fun SignupReviewDialog(viewModel: EventManagerViewModel, form: SignupFormView, compact: Boolean, onDismiss: () -> Unit) {
    val forms by viewModel.signupForms.collectAsState()
    val loaded by viewModel.signupFormsLoaded.collectAsState()
    val volunteers by viewModel.volunteers.collectAsState()
    val readOnly = rememberOnboardingReadOnlyReason(viewModel)
    val id = form.formId
    val live = forms.firstOrNull { it.formId == id }
    val shown = live ?: form

    var busy by remember(id) { mutableStateOf<ReviewAction?>(null) }
    var result by remember(id) { mutableStateOf<ReviewResult?>(null) }
    var confirming by remember(id) { mutableStateOf(false) }
    var photo by remember(id) { mutableStateOf<ReviewPhoto>(if (form.photoPath.isBlank()) ReviewPhoto.None else ReviewPhoto.Loading) }
    LaunchedEffect(id, shown.photoPath) {
        if (shown.photoPath.isBlank()) {
            photo = ReviewPhoto.None
            return@LaunchedEffect
        }
        photo = ReviewPhoto.Loading
        val image = try {
            viewModel.signupPhoto(shown)?.decodeToImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        photo = image?.let { ReviewPhoto.Loaded(it) } ?: ReviewPhoto.Unreadable
    }

    // Handled elsewhere: the form left REVIEW (or went away) while nothing of ours was running.
    val handledElsewhere = busy == null && result == null &&
        ((live != null && live.status != VolunteerSignupForm.STATUS_REVIEW) || (live == null && loaded))
    val rows = shownRows(shown)
    val state = ReviewWindowState(
        firstName = shown.firstName.trim(),
        fullName = listOf(shown.firstName, shown.lastName).joinToString(" ") { it.trim() }.trim(),
        rows = rows,
        photo = photo,
        existing = remember(shown, volunteers) { existingProfile(shown, volunteers, viewModel.signupReviewOrgId()) },
        busy = busy,
        result = result ?: ReviewResult.ALREADY.takeIf { handledElsewhere },
        readOnlyReason = readOnly?.let { stringResource(onboardingReadOnlyMessage(it)) },
    )

    fun run(action: ReviewAction) {
        if (busy != null || readOnly != null) return
        busy = action
        result = null
        reviewWrites.launch {
            val outcome = try {
                viewModel.reviewSignupForm(id, accept = action == ReviewAction.VALIDATE)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ReviewOutcome.FAILED
            }
            busy = null
            result = when (outcome) {
                ReviewOutcome.DONE -> if (action == ReviewAction.VALIDATE) ReviewResult.VALIDATED else ReviewResult.REFUSED
                ReviewOutcome.ALREADY_HANDLED -> ReviewResult.ALREADY
                ReviewOutcome.FAILED -> ReviewResult.FAILED
            }
        }
    }

    val actions = ReviewWindowActions(
        onValidate = { run(ReviewAction.VALIDATE) },
        onRefuse = { if (busy == null && readOnly == null) confirming = true },
        onDismiss = onDismiss,
    )
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        DialogWindowFollowsScreenSize()
        SignupReviewWindow(compact = compact, state = state, actions = actions)
    }
    if (confirming) {
        Dialog(onDismissRequest = { confirming = false }) {
            RefuseConfirmCard(
                onConfirm = {
                    confirming = false
                    run(ReviewAction.REFUSE)
                },
                onCancel = { confirming = false },
            )
        }
    }
}

/** The window itself, apart from the view model: 480 dp on a wide screen, the whole screen under the compact width. */
@Composable
internal fun SignupReviewWindow(compact: Boolean, state: ReviewWindowState, actions: ReviewWindowActions) {
    val title = stringResource(Res.string.signup_review_title, state.firstName.ifBlank { state.fullName })
    WindowFrame(
        compact = compact,
        width = REVIEW_WINDOW_WIDTH,
        overline = stringResource(Res.string.signup_review_label),
        title = title,
        intro = stringResource(Res.string.signup_review_intro).takeIf { state.result == null },
        onDismiss = actions.onDismiss,
        footer = { ReviewFooter(state, compact, actions) },
    ) {
        AnswersBlock(state, compact)
    }
}

/** The answers, one per line, then the photo. */
@Composable
private fun AnswersBlock(state: ReviewWindowState, compact: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(BlockShape).background(scheme.surfaceContainerLow)) {
        state.rows.forEach { row ->
            AnswerLine(
                label = stringResource(labelOf(row.field)),
                value = row.value,
                mark = if (row.changed) stringResource(Res.string.signup_review_changed, state.firstName.ifBlank { state.fullName }) else null,
                compact = compact,
            )
            LineDivider()
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.signup_review_photo), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Text(
                    stringResource(if (state.photo == ReviewPhoto.None) Res.string.signup_review_photo_none else Res.string.signup_review_photo_added),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (state.photo == ReviewPhoto.None) scheme.onSurfaceVariant else scheme.onSurface,
                )
            }
            if (state.photo != ReviewPhoto.None) {
                Spacer(Modifier.width(12.dp))
                PhotoThumb(state.photo, state.fullName)
            }
        }
    }
}

@Composable
private fun LineDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
}

private fun labelOf(field: ReviewField): StringResource = when (field) {
    ReviewField.NAME -> Res.string.signup_review_name
    ReviewField.EMAIL -> Res.string.onboarding_prefill_email
    ReviewField.PHONE -> Res.string.onboarding_prefill_phone
    ReviewField.BIRTH_DATE -> Res.string.onboarding_prefill_birth_date
    ReviewField.GENDER -> Res.string.onboarding_prefill_gender
}

/** Label above the value; the change mark on the right, or under the value on a phone. The value wraps. */
@Composable
private fun AnswerLine(label: String, value: String, mark: String?, compact: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val markText: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            mark.orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.primary,
            modifier = modifier,
        )
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            if (value.isBlank()) {
                Text(stringResource(Res.string.onboarding_send_no_answer), style = MaterialTheme.typography.bodyMedium, color = scheme.outline)
            } else {
                Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            }
            if (mark != null && compact) markText(Modifier.padding(top = 2.dp))
        }
        if (mark != null && !compact) {
            Spacer(Modifier.width(12.dp))
            markText(Modifier.widthIn(max = 200.dp))
        }
    }
}

/** 56 dp round: the photo, a spinner while it loads, the initials when it cannot be read. */
@Composable
private fun PhotoThumb(photo: ReviewPhoto, name: String) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(PHOTO_SIZE).clip(CircleShape).background(scheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        when (photo) {
            is ReviewPhoto.Loaded -> Image(
                bitmap = photo.image,
                contentDescription = stringResource(Res.string.signup_review_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(PHOTO_SIZE),
            )
            ReviewPhoto.Loading -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = scheme.onSecondaryContainer)
            else -> Text(
                initials(name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSecondaryContainer,
            )
        }
    }
}

/** The profile notice, the read-only reason, the buttons or the outcome. */
@Composable
private fun ReviewFooter(state: ReviewWindowState, compact: Boolean, actions: ReviewWindowActions) {
    val scheme = MaterialTheme.colorScheme
    val result = state.result
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (result != null && result != ReviewResult.FAILED) {
            when (result) {
                ReviewResult.VALIDATED -> ToneBox(stringResource(Res.string.signup_review_validated), Icons.Outlined.CheckCircle, pillColors(PillTone.OK).container, pillColors(PillTone.OK).content)
                ReviewResult.REFUSED -> ToneBox(stringResource(Res.string.signup_review_refused), Icons.Outlined.Block, scheme.surfaceContainerHighest, scheme.onSurfaceVariant)
                else -> ToneBox(stringResource(Res.string.signup_review_already), Icons.Outlined.Info, pillColors(PillTone.ATTENTION).container, pillColors(PillTone.ATTENTION).content)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                FilledTonalButton(onClick = actions.onDismiss, modifier = if (compact) Modifier.fillMaxWidth() else Modifier) {
                    Text(stringResource(Res.string.close))
                }
            }
            return@Column
        }
        when (val existing = state.existing) {
            is ExistingProfile.WillLink -> ToneBox(
                stringResource(Res.string.signup_review_will_link, existing.name),
                Icons.Outlined.Link,
                scheme.secondaryContainer.copy(alpha = 0.7f),
                scheme.onSecondaryContainer,
            )
            is ExistingProfile.WillDuplicate -> ToneBox(
                stringResource(Res.string.signup_review_will_duplicate, existing.name),
                Icons.Outlined.WarningAmber,
                pillColors(PillTone.ATTENTION).container,
                pillColors(PillTone.ATTENTION).content,
            )
            null -> Unit
        }
        state.readOnlyReason?.let { IconText(it, Icons.Outlined.Info, scheme.onSurfaceVariant) }
        val enabled = state.busy == null && state.readOnlyReason == null
        val validate: @Composable (Modifier) -> Unit = { modifier ->
            Button(
                onClick = actions.onValidate,
                enabled = enabled,
                modifier = modifier,
                contentPadding = PaddingValues(start = 16.dp, end = 22.dp, top = 10.dp, bottom = 10.dp),
            ) {
                ButtonIcon(busy = state.busy == ReviewAction.VALIDATE, icon = Icons.Filled.Check)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.signup_review_validate), fontWeight = FontWeight.SemiBold)
            }
        }
        val refuse: @Composable (Modifier) -> Unit = { modifier ->
            TextButton(
                onClick = actions.onRefuse,
                enabled = enabled,
                modifier = modifier,
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (state.busy == ReviewAction.REFUSE) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = scheme.error)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(Res.string.signup_review_refuse), fontWeight = FontWeight.SemiBold)
            }
        }
        if (compact) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                validate(Modifier.fillMaxWidth())
                refuse(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                refuse(Modifier)
                validate(Modifier)
            }
        }
        if (result == ReviewResult.FAILED) IconText(stringResource(Res.string.signup_review_failed), Icons.Outlined.ErrorOutline, scheme.error)
    }
}

@Composable
private fun ButtonIcon(busy: Boolean, icon: ImageVector) {
    Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

/** A sentence that matters, on a tinted box with its icon. */
@Composable
private fun ToneBox(text: String, icon: ImageVector, container: Color, content: Color) {
    Row(
        Modifier.fillMaxWidth().clip(NoticeShape).background(container).padding(start = 12.dp, end = 14.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = content)
    }
}

/** An icon and a text that wraps, the icon centred on the first line. */
@Composable
private fun IconText(text: String, icon: ImageVector, color: Color, style: TextStyle = MaterialTheme.typography.bodySmall, iconSize: Dp = 16.dp) {
    val top = ((style.lineHeight.value - iconSize.value) / 2f).takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = top.dp).size(iconSize))
        Spacer(Modifier.width(8.dp))
        Text(text, style = style, color = color)
    }
}

/**
 * « Refuser cette demande ? ». « Annuler » takes the focus: the irreversible button is never the default.
 */
@Composable
internal fun RefuseConfirmCard(onConfirm: () -> Unit, onCancel: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { cancelFocus.requestFocus() } }
    Surface(
        modifier = Modifier.widthIn(min = 280.dp, max = 420.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 18.dp)) {
            Text(
                stringResource(Res.string.signup_review_refuse_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Text(
                stringResource(Res.string.signup_review_refuse_body),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel, modifier = Modifier.focusRequester(cancelFocus)) {
                    Text(stringResource(Res.string.cancel))
                }
                TextButton(
                    onClick = onConfirm,
                    colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
                ) {
                    Text(stringResource(Res.string.signup_review_refuse), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * The frame both windows share, as the send window of the fiche: a [width] window on `surfaceContainerHigh` with the
 * overline, the title and the intro over a scrolling body and a fixed footer; on a phone the whole screen, with a
 * close button and the overline in a top bar.
 */
@Composable
private fun WindowFrame(
    compact: Boolean,
    width: Dp,
    overline: String,
    title: String,
    intro: String?,
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)?,
    body: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (compact) {
        Surface(Modifier.fillMaxSize(), color = scheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.close)) }
                    Spacer(Modifier.width(4.dp))
                    Overline(overline, Modifier.weight(1f))
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                    if (intro != null) {
                        Text(intro, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    }
                    Spacer(Modifier.size(16.dp))
                    body()
                }
                if (footer != null) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))
                    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) { footer() }
                }
            }
        }
    } else {
        BoxWithConstraints(Modifier.fillMaxSize().padding(WINDOW_MARGIN), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.width(width).heightIn(max = maxHeight),
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.surfaceContainerHigh,
            ) {
                Column {
                    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp)) {
                        Overline(overline)
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        if (intro != null) {
                            Text(intro, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    Column(
                        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                    ) { body() }
                    if (footer != null) {
                        Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 18.dp)) { footer() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Overline(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

// region « Comptes à valider »

/** One request of the list, as plain state. */
internal data class ReviewListItem(
    val formId: String,
    val name: String,
    val email: String,
    val filledOn: String,
    val fromOnboarding: Boolean,
)

/** « Comptes à valider »: every volunteer request waiting, oldest first; a row opens its review window. */
@Composable
fun SignupReviewListDialog(viewModel: EventManagerViewModel, compact: Boolean, onDismiss: () -> Unit) {
    val forms by viewModel.signupForms.collectAsState()
    val formatDate = rememberOnboardingDateFormatter()
    val queue = reviewQueue(forms)
    var openId by remember { mutableStateOf<String?>(null) }
    // The form is kept once opened: the window stays on it after it leaves the queue.
    var opened by remember { mutableStateOf<SignupFormView?>(null) }
    val items = queue.map { form ->
        ReviewListItem(
            formId = form.formId,
            name = listOf(form.firstName, form.lastName).joinToString(" ") { it.trim() }.trim(),
            email = form.email.trim(),
            filledOn = formatDate(form.submittedAt.takeIf { it > 0 } ?: form.createdAt),
            fromOnboarding = form.onboardingPersonId.isNotBlank(),
        )
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        DialogWindowFollowsScreenSize()
        SignupReviewListWindow(
            compact = compact,
            items = items,
            onOpen = { id ->
                openId = id
                opened = queue.firstOrNull { it.formId == id }
            },
            onDismiss = onDismiss,
        )
    }
    val form = opened
    if (openId != null && form != null) {
        SignupReviewDialog(viewModel, form, compact, onDismiss = {
            openId = null
            opened = null
        })
    }
}

/** The list window apart from the view model. An empty list says so. */
@Composable
internal fun SignupReviewListWindow(compact: Boolean, items: List<ReviewListItem>, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    WindowFrame(
        compact = compact,
        width = LIST_WINDOW_WIDTH,
        overline = stringResource(Res.string.signup_review_label),
        title = stringResource(Res.string.signup_review_row),
        intro = null,
        onDismiss = onDismiss,
        footer = if (compact) {
            null
        } else {
            {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    FilledTonalButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) }
                }
            }
        },
    ) {
        if (items.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(BlockShape).background(scheme.surfaceContainerLow).padding(vertical = 28.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = pillColors(PillTone.OK).content, modifier = Modifier.size(28.dp))
                Text(
                    stringResource(Res.string.signup_review_list_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        } else {
            Column(Modifier.fillMaxWidth().clip(BlockShape).background(scheme.surfaceContainerLow)) {
                items.forEachIndexed { index, item ->
                    if (index > 0) LineDivider()
                    ListLine(item, onOpen)
                }
            }
        }
    }
}

@Composable
private fun ListLine(item: ReviewListItem, onOpen: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(item.formId) }
            .heightIn(min = 64.dp).padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(scheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(initials(item.name), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = scheme.onSecondaryContainer)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name.ifBlank { item.email },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
            )
            if (item.email.isNotBlank() && item.name.isNotBlank()) {
                Text(item.email, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            Row(
                Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(Res.string.signup_review_filled_on, item.filledOn), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                if (item.fromOnboarding) SmallPill(stringResource(Res.string.signup_review_from_onboarding))
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}

@Composable
private fun SmallPill(text: String) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = scheme.onSecondaryContainer,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.background(scheme.secondaryContainer, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** « Comptes à valider » at the top of the Volunteers screen: a full-width tonal row with the count. */
@Composable
fun SignupReviewRow(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = scheme.secondaryContainer,
        contentColor = scheme.onSecondaryContainer,
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Outlined.FactCheck, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                stringResource(Res.string.signup_review_row),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onPrimary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.background(scheme.primary, RoundedCornerShape(50)).widthIn(min = 24.dp)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

// endregion
