package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import com.eventmanager.app.resources.onboarding_send_mail_bad_address
import com.eventmanager.app.resources.onboarding_send_link_closed
import com.eventmanager.app.portal.PortalInputValidator
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION
import com.eventmanager.app.email.FormMailResult
import com.eventmanager.app.email.SignupMailTexts
import com.eventmanager.app.onboarding.OnboardingField
import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingTarget
import com.eventmanager.app.onboarding.PrefillField
import com.eventmanager.app.onboarding.PrefillRow
import com.eventmanager.app.onboarding.ReviewNotice
import com.eventmanager.app.onboarding.SendFormResult
import com.eventmanager.app.onboarding.prefillMap
import com.eventmanager.app.onboarding.prefillRows
import com.eventmanager.app.onboarding.reviewNotice
import com.eventmanager.app.onboarding.valueOf
import com.eventmanager.app.onboarding.withCorrection
import com.eventmanager.app.portal.ReviewReadiness
import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.edit
import com.eventmanager.app.resources.onboarding_account_action_failed
import com.eventmanager.app.resources.onboarding_account_form_unavailable
import com.eventmanager.app.resources.onboarding_account_send_form
import com.eventmanager.app.resources.onboarding_prefill_birth_date
import com.eventmanager.app.resources.onboarding_prefill_email
import com.eventmanager.app.resources.onboarding_prefill_first_name
import com.eventmanager.app.resources.onboarding_prefill_gender
import com.eventmanager.app.resources.onboarding_prefill_last_name
import com.eventmanager.app.resources.onboarding_prefill_phone
import com.eventmanager.app.resources.onboarding_send_answered
import com.eventmanager.app.resources.onboarding_send_create
import com.eventmanager.app.resources.onboarding_send_failed
import com.eventmanager.app.resources.onboarding_send_intro
import com.eventmanager.app.resources.onboarding_send_intro_named
import com.eventmanager.app.resources.onboarding_send_label
import com.eventmanager.app.resources.onboarding_send_mail
import com.eventmanager.app.resources.onboarding_send_mail_again
import com.eventmanager.app.resources.onboarding_send_mail_failed
import com.eventmanager.app.resources.onboarding_send_mail_no_address
import com.eventmanager.app.resources.onboarding_send_mail_sent
import com.eventmanager.app.resources.onboarding_send_mail_unavailable
import com.eventmanager.app.resources.onboarding_send_no_answer
import com.eventmanager.app.resources.onboarding_send_not_usable
import com.eventmanager.app.resources.onboarding_send_prefill
import com.eventmanager.app.resources.onboarding_send_prefill_old_site
import com.eventmanager.app.resources.onboarding_send_qr
import com.eventmanager.app.resources.onboarding_send_review_off_short
import com.eventmanager.app.resources.onboarding_send_review_old_rules
import com.eventmanager.app.resources.onboarding_send_review_old_site
import com.eventmanager.app.resources.onboarding_send_review_on
import com.eventmanager.app.resources.onboarding_send_review_retry
import com.eventmanager.app.resources.onboarding_send_review_unknown
import com.eventmanager.app.resources.onboarding_send_valid_until
import com.eventmanager.app.resources.save
import com.eventmanager.app.resources.signup_mail_body
import com.eventmanager.app.resources.signup_mail_closing
import com.eventmanager.app.resources.signup_mail_greeting
import com.eventmanager.app.resources.signup_mail_greeting_named
import com.eventmanager.app.resources.signup_mail_subject
import com.eventmanager.app.resources.signup_mail_validity
import com.eventmanager.app.ui.components.CopyableUrlBox
import com.eventmanager.app.ui.components.DialogWindowFollowsScreenSize
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.pillColors
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import com.eventmanager.app.utils.QRCodeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Width of the window on a wide screen; under the compact width it takes the whole screen. */
private val WINDOW_WIDTH = 520.dp
private val WINDOW_MARGIN = 24.dp
private val QR_SIZE = 200.dp
private val NoticeShape = RoundedCornerShape(12.dp)
private val QrShape = RoundedCornerShape(16.dp)

/**
 * The link's creation and its mail outlive the window: closing it while « Créer le lien » runs still
 * marks the card, and a mail being sent still leaves.
 */
private val sendWrites = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Where the mail of the link stands. */
internal enum class SendMailState { IDLE, SENDING, SENT, FAILED, UNAVAILABLE }

/** Step 1, as plain state: what is prefilled, what the window says about validation, and the creation. */
internal data class SendChoiceState(
    val prefillOn: Boolean,
    /** The published page cannot prefill: the switch is off and disabled. */
    val siteOutdated: Boolean,
    val rows: List<PrefillRow>,
    val editing: PrefillField?,
    /** Null while the first check runs: no line yet. */
    val notice: ReviewNotice?,
    val checking: Boolean,
    val creating: Boolean,
    /** A [SendFormResult.Failed] code of the last « Créer le lien ». */
    val failure: String?,
    /** Why « Créer le lien » is off (offline, update, no portal); null when it is on. */
    val blockedReason: String?,
)

/** Why the link of step 2 no longer works. */
internal enum class LinkClosure {
    /** The person answered: the request waits for validation or is being processed. */
    ANSWERED,

    /** Cancelled, replaced, refused, removed or past its date. */
    GONE,
}

/**
 * Whether the form [shownId] of step 2 still works, read from the live list: null while it does. A form
 * absent from the list counts as gone only once the list is [loaded] and the form was [seen] in it (a form
 * just created may arrive a moment after its creation). [createdExpiry] is the form's last moment as its
 * creation returned it (0 when unknown).
 */
internal fun linkClosure(
    shownId: String?,
    live: SignupFormView?,
    seen: Boolean,
    loaded: Boolean,
    createdExpiry: Long,
    now: Long,
): LinkClosure? {
    if (shownId == null) return null
    if (live != null) {
        return when (live.status) {
            VolunteerSignupForm.STATUS_REVIEW, VolunteerSignupForm.STATUS_SUBMITTED, VolunteerSignupForm.STATUS_PROCESSING -> LinkClosure.ANSWERED
            VolunteerSignupForm.STATUS_OPEN -> if (live.expiresAtMillis <= now) LinkClosure.GONE else null
            else -> LinkClosure.GONE
        }
    }
    if (loaded && seen) return LinkClosure.GONE
    if (createdExpiry in 1..now) return LinkClosure.GONE
    return null
}

/** Step 2, as plain state. [address] is the card's e-mail, never a corrected prefill value. */
internal data class SendLinkState(
    val url: String,
    val validUntil: String,
    val reviewRequired: Boolean,
    /** Step 1 said the account would wait for validation, and this form does not ask for it. */
    val reviewDowngraded: Boolean,
    val address: String,
    /** The card's address is not one a mail can go to. */
    val addressValid: Boolean,
    val mail: SendMailState,
    /** This device has Gmail or the site's relay. */
    val canMail: Boolean,
    /** Why the mail cannot leave now (offline, update); null when it can. */
    val blockedReason: String?,
    /** Set when the link no longer works: only this line and « Fermer » remain. */
    val closed: LinkClosure? = null,
)

/** What the buttons and fields of the window do; the stateless content calls them. */
internal class SendFormActions(
    val onPrefillOn: (Boolean) -> Unit = {},
    val onToggle: (PrefillField) -> Unit = {},
    val onEdit: (PrefillField) -> Unit = {},
    val onConfirmEdit: () -> Unit = {},
    val onCancelEdit: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onCreate: () -> Unit = {},
    val onMail: () -> Unit = {},
    val onToggleQr: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

private fun SignupFormView.openAt(now: Long): Boolean =
    status == VolunteerSignupForm.STATUS_OPEN && expiresAtMillis > now

/**
 * « Envoyer le formulaire », in two steps. Step 1: the admin chooses what the form is prefilled with,
 * correcting a value in place, and creates the link. Step 2 (after a creation, or at once when
 * [existing] is open and in date): the link, its QR code and « Envoyer par e-mail ». Leaving never
 * cancels the form. The window follows [person] live; the caller closes it when the card disappears.
 * Nothing of it is logged.
 */
@Composable
internal fun OnboardingSendFormDialog(
    viewModel: EventManagerViewModel,
    person: OnboardingPerson,
    fields: List<OnboardingField>,
    existing: SignupFormView?,
    compact: Boolean,
    onDismiss: () -> Unit,
) {
    val prefillEnabled by viewModel.onboardingPrefillEnabled.collectAsState()
    val defaults by viewModel.onboardingPrefillFields.collectAsState()
    val reviewOn by viewModel.volunteerSignupReviewEnabled.collectAsState()
    val readiness by viewModel.signupReviewReadiness.collectAsState()
    val checking by viewModel.signupReviewChecking.collectAsState()
    val forms by viewModel.signupForms.collectAsState()
    val formsLoaded by viewModel.signupFormsLoaded.collectAsState()
    val readOnly = rememberOnboardingReadOnlyReason(viewModel)
    val formatDate = rememberOnboardingDateFormatter()
    val id = person.id

    // Step 2 shows the form [shownId], read live from the list: the card's open form at opening, the one
    // just created, or the one the card points to once a creation started elsewhere (a window closed and
    // opened again while « Créer le lien » ran) has landed.
    var shownId by remember(id) {
        mutableStateOf(existing?.takeIf { it.openAt(System.currentTimeMillis()) }?.formId)
    }
    var created by remember(id) { mutableStateOf<VolunteerSignupForm?>(null) }
    var promised by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) { viewModel.refreshSignupReviewReadiness() }
    val live = shownId?.let { formId -> forms.firstOrNull { it.formId == formId } }
    var seen by remember(id, shownId) { mutableStateOf(false) }
    if (live != null && !seen) SideEffect { seen = true }
    val expiry = live?.expiresAtMillis ?: created?.takeIf { it.formId == shownId }?.expiresAtMillis
    val now = rememberAccountClock { t -> expiry?.takeIf { it > t } ?: existing?.expiresAtMillis?.takeIf { it > t } }
    LaunchedEffect(existing?.formId, existing?.status, existing?.expiresAtMillis, now) {
        if (shownId == null && existing != null && existing.openAt(now)) shownId = existing.formId
    }
    val closure = linkClosure(
        shownId = shownId,
        live = live,
        seen = seen,
        loaded = formsLoaded,
        createdExpiry = created?.takeIf { it.formId == shownId }?.expiresAtMillis ?: 0L,
        now = now,
    )
    val link: VolunteerSignupForm? = created?.takeIf { it.formId == shownId } ?: live?.let(viewModel::signupFormOf)
    // Read again when the window comes back to the front and on each press: a Gmail sign-in made meanwhile counts.
    val focused = LocalWindowInfo.current.isWindowFocused
    var canMail by remember(id) { mutableStateOf(viewModel.canSendFormMail()) }
    LaunchedEffect(focused) { canMail = viewModel.canSendFormMail() }

    var prefillOn by remember(id) { mutableStateOf(prefillEnabled) }
    val corrections = remember(id) { mutableStateMapOf<PrefillField, String>() }
    val ticks = remember(id) { mutableStateMapOf<PrefillField, Boolean>() }
    var editing by remember(id) { mutableStateOf<PrefillField?>(null) }
    var editValue by remember(id) { mutableStateOf(TextFieldValue("")) }
    var creating by remember(id) { mutableStateOf(false) }
    var failure by remember(id) { mutableStateOf<String?>(null) }
    var mail by remember(id) { mutableStateOf(SendMailState.IDLE) }
    var qrShown by remember(id) { mutableStateOf(false) }

    // The card is read live; corrections and ticks apply on top of it.
    val base = remember(person, fields, defaults) { prefillRows(person, fields, defaults) }
    val rows = base
        .let { start -> corrections.entries.fold(start) { acc, (field, text) -> withCorrection(acc, field, text) } }
        .map { row -> ticks[row.field]?.let { row.copy(checked = it && row.value != null) } ?: row }
    val firstName = base.first { it.field == PrefillField.FIRST_NAME }.shown.trim()
    val address = valueOf(person, fields, OnboardingTarget.EMAIL).trim()
    val siteOutdated = readiness == ReviewReadiness.SITE_OUTDATED
    val readOnlyText = readOnly?.let { stringResource(onboardingReadOnlyMessage(it)) }
    val unavailableText = stringResource(Res.string.onboarding_account_form_unavailable)
    val linkAvailable = viewModel.isVolunteerSignupLinkAvailable()

    val texts = SignupMailTexts(
        subject = stringResource(Res.string.signup_mail_subject),
        greetingNamed = stringResource(Res.string.signup_mail_greeting_named),
        greeting = stringResource(Res.string.signup_mail_greeting),
        body = stringResource(Res.string.signup_mail_body),
        validity = stringResource(Res.string.signup_mail_validity),
        closing = stringResource(Res.string.signup_mail_closing),
    )

    val choice = if (shownId == null) {
        SendChoiceState(
            prefillOn = prefillOn && !siteOutdated,
            siteOutdated = siteOutdated,
            rows = rows,
            editing = editing,
            notice = if (checking && readiness == null) null else reviewNotice(reviewOn, readiness),
            checking = checking,
            creating = creating,
            failure = failure,
            blockedReason = readOnlyText ?: unavailableText.takeIf { !linkAvailable },
        )
    } else {
        null
    }
    val linkState = if (shownId != null) {
        val reviewRequired = live?.reviewRequired ?: link?.reviewRequired ?: false
        SendLinkState(
            url = link?.let(viewModel::volunteerSignupUrl).orEmpty(),
            validUntil = (live?.expiresAtMillis ?: link?.expiresAtMillis)?.let(formatDate).orEmpty(),
            reviewRequired = reviewRequired,
            reviewDowngraded = promised && !reviewRequired,
            address = address,
            addressValid = address.isBlank() || PortalInputValidator.cleanEmail(address) != null,
            mail = mail,
            canMail = canMail,
            blockedReason = readOnlyText,
            closed = closure ?: LinkClosure.GONE.takeIf { link == null && formsLoaded },
        )
    } else {
        null
    }

    fun confirmEdit() {
        val field = editing ?: return
        corrections[field] = editValue.text
        ticks.remove(field)
        editing = null
    }

    val actions = SendFormActions(
        onPrefillOn = { prefillOn = it },
        onToggle = { field ->
            val row = rows.first { it.field == field }
            if (row.value != null) ticks[field] = !row.checked
        },
        onEdit = { field ->
            val current = rows.first { it.field == field }.shown
            editValue = TextFieldValue(current, TextRange(current.length))
            editing = field
        },
        onConfirmEdit = ::confirmEdit,
        onCancelEdit = { editing = null },
        onRetry = { viewModel.refreshSignupReviewReadiness() },
        onCreate = {
            if (!creating) {
                // A value still being edited counts as saved.
                val final = editing?.let { field -> withCorrection(rows, field, editValue.text) } ?: rows
                if (editing != null) confirmEdit()
                creating = true
                failure = null
                val promise = reviewNotice(reviewOn, readiness) == ReviewNotice.WILL_WAIT
                val prefill = if (prefillOn && !siteOutdated) prefillMap(final) else emptyMap()
                sendWrites.launch {
                    val result = try {
                        viewModel.sendOnboardingForm(id, prefill)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        SendFormResult.Failed(SendFormResult.NOT_CREATED)
                    }
                    creating = false
                    when (result) {
                        is SendFormResult.Sent -> {
                            created = result.form.copy(reviewRequired = result.reviewRequired)
                            promised = promise
                            shownId = result.form.formId
                        }
                        is SendFormResult.Failed -> failure = result.code
                    }
                }
            }
        },
        onMail = {
            val form = link
            canMail = viewModel.canSendFormMail()
            if (!canMail) {
                mail = SendMailState.UNAVAILABLE
            } else if (form != null && closure == null && mail != SendMailState.SENDING) {
                mail = SendMailState.SENDING
                sendWrites.launch {
                    val result = try {
                        viewModel.sendSignupFormMail(address, firstName, form, texts)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        FormMailResult.FAILED
                    }
                    mail = when (result) {
                        FormMailResult.SENT -> SendMailState.SENT
                        FormMailResult.FAILED -> SendMailState.FAILED
                        FormMailResult.UNAVAILABLE -> SendMailState.UNAVAILABLE
                    }
                    canMail = viewModel.canSendFormMail()
                }
            }
        },
        onToggleQr = { qrShown = !qrShown },
        onDismiss = onDismiss,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        DialogWindowFollowsScreenSize()
        OnboardingSendFormWindow(
            compact = compact,
            firstName = firstName,
            choice = choice,
            link = linkState,
            editValue = editValue,
            onEditValue = { editValue = it },
            qrShown = qrShown,
            actions = actions,
        )
    }
}

/**
 * The window itself, apart from the view model: a 520 dp window on a wide screen, the whole screen
 * with a top bar under the compact width. Exactly one of [choice] and [link] is set.
 */
@Composable
internal fun OnboardingSendFormWindow(
    compact: Boolean,
    firstName: String,
    choice: SendChoiceState?,
    link: SendLinkState?,
    editValue: TextFieldValue,
    onEditValue: (TextFieldValue) -> Unit,
    qrShown: Boolean,
    actions: SendFormActions,
) {
    val scheme = MaterialTheme.colorScheme
    val intro = if (firstName.isNotBlank()) {
        stringResource(Res.string.onboarding_send_intro_named, firstName)
    } else {
        stringResource(Res.string.onboarding_send_intro)
    }
    val body: @Composable ColumnScope.() -> Unit = {
        if (choice != null) {
            ChoiceBody(choice, compact, editValue, onEditValue, actions)
        } else if (link != null) {
            LinkBody(link, compact, qrShown, actions)
        }
    }
    val footer: @Composable () -> Unit = {
        if (choice != null) ChoiceFooter(choice, compact, actions) else LinkFooter(actions)
    }

    if (compact) {
        Surface(Modifier.fillMaxSize(), color = scheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = actions.onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.close))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        stringResource(Res.string.onboarding_account_send_form),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                ) {
                    Overline()
                    Text(
                        intro,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
                    )
                    body()
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))
                Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp)) { footer() }
            }
        }
    } else {
        BoxWithConstraints(Modifier.fillMaxSize().padding(WINDOW_MARGIN), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.width(WINDOW_WIDTH).heightIn(max = maxHeight),
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.surfaceContainerHigh,
            ) {
                Column {
                    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp)) {
                        Overline()
                        Text(
                            stringResource(Res.string.onboarding_account_send_form),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        Text(
                            intro,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Column(
                        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                    ) { body() }
                    Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 18.dp)) { footer() }
                }
            }
        }
    }
}

/** « COMPTE NOCTULIST, PAR FORMULAIRE », the mockup's small label above the title. */
@Composable
private fun Overline() {
    Text(
        stringResource(Res.string.onboarding_send_label).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// region Step 1

@Composable
private fun ChoiceBody(
    state: SendChoiceState,
    compact: Boolean,
    editValue: TextFieldValue,
    onEditValue: (TextFieldValue) -> Unit,
    actions: SendFormActions,
) {
    val scheme = MaterialTheme.colorScheme
    // Once the person answered, nothing here can be sent any more.
    val enabled = !state.creating && state.failure != SendFormResult.ANSWERED
    Block {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = state.prefillOn,
                    enabled = enabled && !state.siteOutdated,
                    role = Role.Switch,
                    onValueChange = actions.onPrefillOn,
                )
                .heightIn(min = 56.dp)
                .padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.onboarding_send_prefill),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (state.siteOutdated) scheme.onSurfaceVariant else scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(16.dp))
            Switch(checked = state.prefillOn, onCheckedChange = null, enabled = enabled && !state.siteOutdated)
        }
        if (state.siteOutdated) {
            IconLine(
                text = stringResource(Res.string.onboarding_send_prefill_old_site),
                icon = Icons.Outlined.Info,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            )
        }
        AnimatedVisibility(
            visible = state.prefillOn,
            enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(220, delayMillis = 60)),
            exit = fadeOut(animationSpec = tween(120)) + shrinkVertically(animationSpec = tween(200)),
        ) {
            Column {
                state.rows.forEach { row ->
                    RowDivider()
                    PrefillRowView(
                        row = row,
                        editing = state.editing == row.field,
                        enabled = enabled,
                        editValue = editValue,
                        onEditValue = onEditValue,
                        actions = actions,
                    )
                }
            }
        }
    }
}

private fun labelOf(field: PrefillField): StringResource = when (field) {
    PrefillField.FIRST_NAME -> Res.string.onboarding_prefill_first_name
    PrefillField.LAST_NAME -> Res.string.onboarding_prefill_last_name
    PrefillField.EMAIL -> Res.string.onboarding_prefill_email
    PrefillField.PHONE -> Res.string.onboarding_prefill_phone
    PrefillField.BIRTH_DATE -> Res.string.onboarding_prefill_birth_date
    PrefillField.GENDER -> Res.string.onboarding_prefill_gender
}

private fun targetOf(field: PrefillField): OnboardingTarget = when (field) {
    PrefillField.FIRST_NAME -> OnboardingTarget.FIRST_NAME
    PrefillField.LAST_NAME -> OnboardingTarget.LAST_NAME
    PrefillField.EMAIL -> OnboardingTarget.EMAIL
    PrefillField.PHONE -> OnboardingTarget.PHONE
    PrefillField.BIRTH_DATE -> OnboardingTarget.BIRTH_DATE
    PrefillField.GENDER -> OnboardingTarget.GENDER
}

/**
 * One value: checkbox, label above the value, edit button. Without a usable value the checkbox is off
 * and disabled, and the line says why. The value wraps; nothing is cut.
 */
@Composable
private fun PrefillRowView(
    row: PrefillRow,
    editing: Boolean,
    enabled: Boolean,
    editValue: TextFieldValue,
    onEditValue: (TextFieldValue) -> Unit,
    actions: SendFormActions,
) {
    val scheme = MaterialTheme.colorScheme
    val usable = row.value != null
    val blank = row.shown.isBlank()
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = row.checked && usable,
            onCheckedChange = { actions.onToggle(row.field) },
            enabled = enabled && usable && !editing,
        )
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(stringResource(labelOf(row.field)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            when {
                editing -> InlineEditor(
                    value = editValue,
                    onValue = onEditValue,
                    target = targetOf(row.field),
                    onConfirm = actions.onConfirmEdit,
                    onCancel = actions.onCancelEdit,
                )
                blank -> Text(
                    stringResource(Res.string.onboarding_send_no_answer),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.outline,
                )
                else -> Text(
                    row.shown.trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (row.checked) scheme.onSurface else scheme.onSurfaceVariant,
                )
            }
            if (!editing && !blank && !usable) {
                Text(
                    stringResource(Res.string.onboarding_send_not_usable),
                    style = MaterialTheme.typography.bodySmall,
                    color = pillColors(PillTone.ATTENTION).content,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        if (editing) {
            IconButton(onClick = actions.onConfirmEdit, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Check, contentDescription = stringResource(Res.string.save), tint = scheme.primary)
            }
            IconButton(onClick = actions.onCancelEdit, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.cancel), tint = scheme.onSurfaceVariant)
            }
        } else {
            IconButton(onClick = { actions.onEdit(row.field) }, enabled = enabled, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Outlined.Edit,
                    contentDescription = stringResource(Res.string.edit),
                    tint = scheme.outline,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** The validation line, the reason « Créer le lien » is off, the buttons, then the failure. */
@Composable
private fun ChoiceFooter(state: SendChoiceState, compact: Boolean, actions: SendFormActions) {
    val scheme = MaterialTheme.colorScheme
    val answered = state.failure == SendFormResult.ANSWERED
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!answered) {
            state.notice?.let { ReviewNoticeLine(it, compact, retryEnabled = !state.checking, onRetry = actions.onRetry) }
            state.blockedReason?.let { IconLine(text = it, icon = Icons.Outlined.Info, color = scheme.onSurfaceVariant) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (answered) {
                FilledTonalButton(onClick = actions.onDismiss) { Text(stringResource(Res.string.close)) }
            } else {
                TextButton(onClick = actions.onDismiss) { Text(stringResource(Res.string.cancel)) }
                val busy = state.creating || state.checking
                Button(
                    onClick = actions.onCreate,
                    enabled = !busy && state.blockedReason == null,
                    contentPadding = PaddingValues(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                        } else {
                            Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.onboarding_send_create), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        state.failure?.let { code ->
            val text = when (code) {
                SendFormResult.ANSWERED -> stringResource(Res.string.onboarding_send_answered)
                SendFormResult.UNAVAILABLE -> state.blockedReason ?: stringResource(Res.string.onboarding_account_action_failed)
                else -> stringResource(Res.string.onboarding_send_failed)
            }
            IconLine(text = text, icon = Icons.Outlined.ErrorOutline, color = scheme.error)
        }
    }
}

/**
 * What happens to the account: neutral when it will wait for validation, amber with its reason when
 * it will not. UNKNOWN carries « Vérifier à nouveau », under the text on a phone.
 */
@Composable
private fun ReviewNoticeLine(notice: ReviewNotice, compact: Boolean, retryEnabled: Boolean, onRetry: () -> Unit) {
    if (notice == ReviewNotice.OFF) return
    val scheme = MaterialTheme.colorScheme
    val warn = notice != ReviewNotice.WILL_WAIT
    val attention = pillColors(PillTone.ATTENTION)
    val color = if (warn) attention.content else scheme.onSurfaceVariant
    val text = when (notice) {
        ReviewNotice.WILL_WAIT -> stringResource(Res.string.onboarding_send_review_on)
        ReviewNotice.SITE_OUTDATED -> stringResource(Res.string.onboarding_send_review_old_site)
        ReviewNotice.RULES_OUTDATED -> stringResource(Res.string.onboarding_send_review_old_rules, NOCTULIST_FIRESTORE_RULES_VERSION)
        ReviewNotice.UNKNOWN -> stringResource(Res.string.onboarding_send_review_unknown)
        ReviewNotice.OFF -> return
    }
    val icon = if (warn) Icons.Outlined.WarningAmber else Icons.Outlined.VerifiedUser
    val retry: @Composable (Modifier) -> Unit = { modifier ->
        TextButton(
            onClick = onRetry,
            enabled = retryEnabled,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = modifier.heightIn(min = 36.dp),
        ) {
            Text(
                stringResource(Res.string.onboarding_send_review_retry),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (retryEnabled) attention.content else attention.content.copy(alpha = 0.5f),
            )
        }
    }
    val withRetry = notice == ReviewNotice.UNKNOWN
    NoticeBox(
        text = text,
        icon = icon,
        warn = warn,
        trailing = if (withRetry && !compact) retry else null,
        below = if (withRetry && compact) retry else null,
    )
}

/**
 * One line that matters: plain with its icon when [warn] is false, on the amber container otherwise.
 * [trailing] sits at the end of the text, [below] under it (a phone puts its button there).
 */
@Composable
internal fun NoticeBox(
    text: String,
    icon: ImageVector,
    warn: Boolean,
    trailing: (@Composable (Modifier) -> Unit)? = null,
    below: (@Composable (Modifier) -> Unit)? = null,
) {
    val attention = pillColors(PillTone.ATTENTION)
    val color = if (warn) attention.content else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.fillMaxWidth().clip(NoticeShape)
            .then(if (warn) Modifier.background(attention.container) else Modifier)
            .padding(start = if (warn) 12.dp else 0.dp, end = if (warn) 6.dp else 0.dp, top = if (warn) 10.dp else 0.dp, bottom = if (warn) 10.dp else 0.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).padding(end = if (warn && trailing == null) 6.dp else 0.dp), verticalAlignment = Alignment.Top) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing(Modifier)
            }
        }
        below?.invoke(Modifier.padding(start = 16.dp, top = 2.dp))
    }
}

// endregion

// region Step 2

@Composable
private fun LinkBody(state: SendLinkState, compact: Boolean, qrShown: Boolean, actions: SendFormActions) {
    val scheme = MaterialTheme.colorScheme
    state.closed?.let { closed ->
        // The link, its QR code and the mail go: only why, and « Fermer » in the footer.
        NoticeBox(
            text = stringResource(
                when (closed) {
                    LinkClosure.ANSWERED -> Res.string.onboarding_send_answered
                    LinkClosure.GONE -> Res.string.onboarding_send_link_closed
                },
            ),
            icon = Icons.Outlined.LinkOff,
            warn = true,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            IconLine(
                text = stringResource(Res.string.onboarding_send_valid_until, state.validUntil),
                icon = Icons.Outlined.Schedule,
                color = scheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
            val reviewText = stringResource(
                if (state.reviewRequired) Res.string.onboarding_send_review_on else Res.string.onboarding_send_review_off_short,
            )
            if (state.reviewDowngraded) {
                // Step 1 said the opposite: the change must not be missed.
                Spacer(Modifier.height(2.dp))
                NoticeBox(text = reviewText, icon = Icons.Outlined.WarningAmber, warn = true)
            } else {
                IconLine(
                    text = reviewText,
                    icon = if (state.reviewRequired) Icons.Outlined.VerifiedUser else Icons.Outlined.Info,
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        CopyableUrlBox(url = state.url)
        if (compact) {
            // On a phone the mail comes first; the QR code waits behind its button. A mail sent ends the
            // block with « Renvoyer », a text button like « Code QR »: no extra gap between the two.
            Column(verticalArrangement = Arrangement.spacedBy(if (state.mail == SendMailState.SENT) 0.dp else 14.dp)) {
                MailBlock(state, actions, Modifier.fillMaxWidth())
                TextButton(
                    onClick = actions.onToggleQr,
                    contentPadding = PaddingValues(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    // The icon lines up with the texts above it.
                    modifier = Modifier.offset(x = (-12).dp),
                ) {
                    Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.onboarding_send_qr), fontWeight = FontWeight.SemiBold)
                }
            }
            if (qrShown) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrCode(state.url) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QrCode(state.url)
                Spacer(Modifier.width(20.dp))
                MailBlock(state, actions, Modifier.weight(1f))
            }
        }
    }
}

/** The QR code on white, so that it scans in the dark theme too. */
@Composable
private fun QrCode(url: String) {
    val bitmap = remember(url) { url.takeIf { it.isNotBlank() }?.let { QRCodeUtils.generateQrImageBitmap(it, 512) } }
    Box(
        Modifier.clip(QrShape).background(Color.White).padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = stringResource(Res.string.onboarding_send_qr), modifier = Modifier.size(QR_SIZE))
        } else {
            Spacer(Modifier.size(QR_SIZE))
        }
    }
}

/**
 * « Envoyer par e-mail » and the card's address under it. Disabled with its reason when the card has
 * no address or the device cannot send; after a mail, the line says where it went and the button
 * becomes « Renvoyer ».
 */
@Composable
private fun MailBlock(state: SendLinkState, actions: SendFormActions, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val noAddress = state.address.isBlank()
    val badAddress = !noAddress && !state.addressValid
    // A refusal does not stick: the button stays pressable as long as the device can send.
    val unavailable = !state.canMail || state.mail == SendMailState.UNAVAILABLE
    val sending = state.mail == SendMailState.SENDING
    val enabled = !noAddress && !badAddress && state.canMail && !sending && state.blockedReason == null
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.mail == SendMailState.SENT) {
            IconLine(
                text = stringResource(Res.string.onboarding_send_mail_sent, state.address),
                icon = Icons.Outlined.CheckCircle,
                color = pillColors(PillTone.OK).content,
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(
                onClick = actions.onMail,
                enabled = enabled,
                contentPadding = PaddingValues(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                modifier = Modifier.offset(x = (-12).dp),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.onboarding_send_mail_again), fontWeight = FontWeight.SemiBold)
            }
        } else {
            Button(
                onClick = actions.onMail,
                enabled = enabled,
                contentPadding = PaddingValues(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
            ) {
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    if (sending) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                    } else {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.onboarding_send_mail), fontWeight = FontWeight.SemiBold)
            }
            when {
                noAddress -> IconLine(
                    text = stringResource(Res.string.onboarding_send_mail_no_address),
                    icon = Icons.Outlined.Info,
                    color = scheme.onSurfaceVariant,
                )
                badAddress -> IconLine(
                    text = stringResource(Res.string.onboarding_send_mail_bad_address),
                    icon = Icons.Outlined.Info,
                    color = scheme.onSurfaceVariant,
                )
                unavailable -> IconLine(
                    text = stringResource(Res.string.onboarding_send_mail_unavailable),
                    icon = Icons.Outlined.Info,
                    color = scheme.onSurfaceVariant,
                )
                else -> Text(
                    state.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            if (!noAddress && !badAddress && !unavailable && state.blockedReason != null) {
                IconLine(text = state.blockedReason, icon = Icons.Outlined.Info, color = scheme.onSurfaceVariant)
            }
            if (state.mail == SendMailState.FAILED && !badAddress) {
                IconLine(
                    text = stringResource(Res.string.onboarding_send_mail_failed),
                    icon = Icons.Outlined.ErrorOutline,
                    color = scheme.error,
                )
            }
        }
    }
}

@Composable
private fun LinkFooter(actions: SendFormActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        FilledTonalButton(onClick = actions.onDismiss) { Text(stringResource(Res.string.close)) }
    }
}

// endregion

/** An icon and a text that wraps, aligned on the text's first line. */
@Composable
internal fun IconLine(
    text: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodySmall,
    iconSize: Dp = 16.dp,
) {
    // Centred on the first line of the text.
    val top = ((style.lineHeight.value - iconSize.value) / 2f).takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
    Row(modifier, verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = top.dp).size(iconSize))
        Spacer(Modifier.width(8.dp))
        Text(text, style = style, color = color)
    }
}
