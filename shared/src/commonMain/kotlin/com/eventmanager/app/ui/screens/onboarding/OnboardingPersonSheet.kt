package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.eventmanager.app.ui.components.admin.AdminDialogMotion
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.panelEnter
import com.eventmanager.app.ui.components.admin.panelExit
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Wc
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.data.sync.DateFormatUtils
import com.eventmanager.app.onboarding.BoardColumn
import com.eventmanager.app.onboarding.OnboardingBoard
import com.eventmanager.app.onboarding.OnboardingField
import com.eventmanager.app.onboarding.OnboardingLimits
import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingService
import com.eventmanager.app.onboarding.OnboardingStatus
import com.eventmanager.app.onboarding.OnboardingTarget
import com.eventmanager.app.onboarding.SheetField
import com.eventmanager.app.onboarding.answerNeedsSave
import com.eventmanager.app.onboarding.displayName
import com.eventmanager.app.onboarding.initials
import com.eventmanager.app.onboarding.isWideSheetValue
import com.eventmanager.app.onboarding.noteFromRemote
import com.eventmanager.app.onboarding.noteNeedsSave
import com.eventmanager.app.onboarding.receivedAt
import com.eventmanager.app.onboarding.sheetContent
import com.eventmanager.app.onboarding.sheetKeyRows
import com.eventmanager.app.onboarding.showOtherAnswers
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.edit
import com.eventmanager.app.resources.onboarding_answer_add
import com.eventmanager.app.resources.onboarding_archive
import com.eventmanager.app.resources.onboarding_checked_by
import com.eventmanager.app.resources.onboarding_checked_on
import com.eventmanager.app.resources.onboarding_delete
import com.eventmanager.app.resources.onboarding_follow_up
import com.eventmanager.app.resources.onboarding_move_to
import com.eventmanager.app.resources.onboarding_no_name
import com.eventmanager.app.resources.onboarding_note
import com.eventmanager.app.resources.onboarding_other_answers
import com.eventmanager.app.resources.onboarding_received_on
import com.eventmanager.app.resources.onboarding_restore
import com.eventmanager.app.resources.portal_password_copy
import com.eventmanager.app.resources.save
import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.ui.components.DialogWindowFollowsScreenSize
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.pillColors
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Width from which the sheet is a side panel over the board instead of a full-screen dialog. */
private val PANEL_MIN_WIDTH = 840.dp
private val PANEL_WIDTH = 452.dp

/** Below this width the sheet's rows put their buttons under their text. */
private val COMPACT_WIDTH = 600.dp
private const val NOTE_SAVE_DELAY_MS = 800L
private val BlockShape = RoundedCornerShape(16.dp)

/**
 * Writes started by the sheet. They outlive the sheet so the note and a field being edited are
 * still saved when the sheet closes, even when the whole screen leaves at the same time.
 */
private val sheetWrites = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Formats a date with the date format chosen in the app's settings. */
@Composable
internal fun rememberOnboardingDateFormatter(): (Long) -> String {
    val context = LocalPlatformContext.current
    return remember(context) { { millis: Long -> DateFormatUtils.formatDate(millis, context) } }
}

/** Initials in a circle: primary container while the person is unseen, secondary container otherwise. */
@Composable
internal fun OnboardingAvatar(name: String, unseen: Boolean, size: Dp) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (unseen) scheme.primaryContainer else scheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val fontSize = (size.value * 0.35f).sp
        Text(
            initials(name),
            style = centeredLabelStyle(fontSize, fontSize),
            color = if (unseen) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * The sheet of the person [openId], or nothing when it is null. The person is read from [people]
 * on every recomposition, so the sheet always shows the live data; when the person disappears the
 * sheet closes. From [PANEL_MIN_WIDTH] it is a panel sliding in from the end side over a scrim,
 * narrower a full-screen dialog. [columns] is the unfiltered board, used to move a person to the
 * top of a column. Opening an unseen person marks it seen, once.
 */
@Composable
internal fun OnboardingPersonSheetHost(
    viewModel: EventManagerViewModel,
    openId: String?,
    people: List<OnboardingPerson>,
    board: OnboardingBoard,
    columns: List<BoardColumn>,
    fields: List<OnboardingField>,
    editable: Boolean,
    service: OnboardingService,
    onClose: () -> Unit,
    onSendForm: (OnboardingPerson) -> Unit,
    onShowLink: (OnboardingPerson) -> Unit,
    onReview: (SignupFormView) -> Unit,
    onWorkspace: (OnboardingPerson) -> Unit = {},
    onWorkspaceFinish: (OnboardingPerson) -> Unit = {},
) {
    val person = openId?.let { id -> people.firstOrNull { it.id == id } }
    LaunchedEffect(openId, person == null) {
        if (openId != null && person == null) onClose()
    }
    // Once per opening, and only when the person is still unseen: closing a seen person writes nothing.
    var markedId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(openId, editable, person?.seen) {
        val current = person ?: return@LaunchedEffect
        if (editable && !current.seen && markedId != current.id) {
            markedId = current.id
            sheetWrites.launch { service.markSeen(current.id) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= PANEL_MIN_WIDTH
        val compact = maxWidth < COMPACT_WIDTH
        // The id stays shown while the panel slides out; the person is still read live.
        val last = remember { arrayOfNulls<String>(1) }
        if (openId != null) last[0] = openId
        val shownId = openId ?: last[0]
        // The last argument closes the sheet: on a phone it plays the window's exit first.
        val sheet: @Composable (Boolean, () -> Unit, () -> Unit) -> Unit = { isWide, refocus, close ->
            val shown = shownId?.let { id -> people.firstOrNull { it.id == id } }
            if (shown != null) {
                key(shown.id) {
                    PersonSheet(
                        viewModel = viewModel,
                        person = shown,
                        board = board,
                        columns = columns,
                        fields = fields,
                        editable = editable,
                        service = service,
                        wide = isWide,
                        compact = compact,
                        onClose = close,
                        refocus = refocus,
                        onSendForm = { onSendForm(shown) },
                        onShowLink = { onShowLink(shown) },
                        onReview = onReview,
                        onWorkspace = { onWorkspace(shown) },
                        onWorkspaceFinish = { onWorkspaceFinish(shown) },
                    )
                }
            }
        }
        if (wide) {
            SidePanel(open = openId != null, onClose = onClose, sheet = sheet)
        } else if (openId != null) {
            // The system back goes through the same close as the sheet's own button, so it plays the exit too.
            val dismiss = remember { arrayOf(onClose) }
            Dialog(
                onDismissRequest = { dismiss[0]() },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = false,
                ),
            ) {
                DialogWindowFollowsScreenSize()
                AdminDialogMotion(onDismissed = onClose) { close ->
                    dismiss[0] = close
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                        sheet(false, {}, close)
                    }
                }
            }
        }
    }
}

/**
 * The wide sheet: a scrim that closes on a tap, then a 452 dp panel from the end side. Escape
 * closes it on desktop, the system back on Android. Escape inside a field being edited is taken by
 * that field first.
 */
@Composable
private fun SidePanel(open: Boolean, onClose: () -> Unit, sheet: @Composable (Boolean, () -> Unit, () -> Unit) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    val focus = remember { FocusRequester() }
    val refocus = { runCatching { focus.requestFocus() }; Unit }
    PlatformBackHandler(enabled = open, onBack = onClose)
    LaunchedEffect(open) { if (open) refocus() }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = open,
            enter = if (motion) fadeIn(adminTween(200)) else EnterTransition.None,
            exit = if (motion) fadeOut(adminTween(200)) else ExitTransition.None,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(scheme.scrim.copy(alpha = 0.32f))
                    .pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) },
            )
        }
        AnimatedVisibility(
            visible = open,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            enter = panelEnter(motion),
            exit = panelExit(motion),
        ) {
            Surface(
                modifier = Modifier
                    .width(PANEL_WIDTH)
                    .fillMaxHeight()
                    .onKeyEvent { event ->
                        if (open && event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            onClose()
                            true
                        } else {
                            false
                        }
                    }
                    // A tap on empty space gives the focus back to the panel, so Escape still closes it.
                    .pointerInput(Unit) { detectTapGestures(onTap = { refocus() }) }
                    .focusRequester(focus)
                    .focusable(),
                shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
                color = scheme.surface,
                shadowElevation = 12.dp,
            ) {
                sheet(true, refocus, onClose)
            }
        }
    }
}

/** What the person's sheet holds that is not saved yet: the note and the value being edited. */
private class SheetDraft(note: String) {
    var note by mutableStateOf(note)

    /** The note text last sent or taken from a snapshot. */
    var savedNote by mutableStateOf(note)
    var editingId by mutableStateOf<String?>(null)
    var editValue by mutableStateOf(TextFieldValue(""))
    var editOriginal = ""

    /** Set once the person is being deleted from this sheet: nothing more is written. */
    var discarded = false
}

@Composable
private fun PersonSheet(
    viewModel: EventManagerViewModel,
    person: OnboardingPerson,
    board: OnboardingBoard,
    columns: List<BoardColumn>,
    fields: List<OnboardingField>,
    editable: Boolean,
    service: OnboardingService,
    wide: Boolean,
    compact: Boolean,
    onClose: () -> Unit,
    refocus: () -> Unit,
    onSendForm: () -> Unit,
    onShowLink: () -> Unit,
    onReview: (SignupFormView) -> Unit,
    onWorkspace: () -> Unit = {},
    onWorkspaceFinish: () -> Unit = {},
) {
    val id = person.id
    val draft = remember(id) { SheetDraft(person.note) }
    var deleting by remember(id) { mutableStateOf(false) }

    fun saveNote() {
        // Read-only (offline, update lock): nothing is written, not even queued for later.
        if (!editable) return
        val text = draft.note
        val before = draft.savedNote
        draft.savedNote = text
        if (draft.discarded || !noteNeedsSave(text, before)) return
        sheetWrites.launch {
            if (!service.setNote(id, text) && draft.savedNote == text) draft.savedNote = before
        }
    }

    fun commitEdit() {
        val fieldId = draft.editingId ?: return
        val value = draft.editValue.text
        draft.editingId = null
        if (!editable || draft.discarded || !answerNeedsSave(value, draft.editOriginal)) return
        sheetWrites.launch { service.setField(id, fieldId, value) }
    }

    fun startEdit(fieldId: String, current: String) {
        commitEdit()
        draft.editOriginal = current
        draft.editValue = TextFieldValue(current, TextRange(current.length))
        draft.editingId = fieldId
    }

    // A remote note shows only while nothing typed here is waiting to be saved.
    LaunchedEffect(draft, person.note) {
        noteFromRemote(draft.note, draft.savedNote, person.note)?.let {
            draft.note = it
            draft.savedNote = it
        }
    }
    // The latest functions: they read whether the board is still editable.
    val currentSaveNote by rememberUpdatedState(::saveNote)
    val currentCommitEdit by rememberUpdatedState(::commitEdit)
    LaunchedEffect(draft) {
        snapshotFlow { draft.note }.collectLatest {
            if (noteNeedsSave(it, draft.savedNote)) {
                delay(NOTE_SAVE_DELAY_MS)
                currentSaveNote()
            }
        }
    }
    DisposableEffect(draft) {
        onDispose {
            currentCommitEdit()
            currentSaveNote()
        }
    }
    // The board turned read-only: the edit in progress is abandoned, never written later.
    LaunchedEffect(editable) {
        if (!editable) draft.editingId = null
    }
    PlatformBackHandler(enabled = draft.editingId != null) {
        draft.editingId = null
        refocus()
    }

    val formatDate = rememberOnboardingDateFormatter()
    val name = displayName(person, fields)
    val content = remember(person, fields) { sheetContent(person, fields) }
    val archived = person.status == OnboardingStatus.ARCHIVED

    Column(Modifier.fillMaxSize()) {
        if (!wide) {
            IconButton(onClick = onClose, modifier = Modifier.padding(start = 4.dp, top = 4.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
            }
        }
        SheetHeader(
            person = person,
            name = name,
            received = receivedAt(person)?.let(formatDate),
            board = board,
            columns = columns,
            enabled = editable && !archived,
            wide = wide,
            onMove = { columnId ->
                val first = columns.firstOrNull { it.column.id == columnId }?.cards?.firstOrNull { it.id != id }
                sheetWrites.launch { service.movePerson(id, columnId, before = null, after = first) }
            },
            onClose = onClose,
        )
        val side = if (wide) Modifier.padding(start = 24.dp, end = 20.dp) else Modifier.padding(horizontal = 16.dp)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .then(side)
                .padding(bottom = 16.dp),
        ) {
            if (content.primary.isNotEmpty()) {
                Block {
                    // Short values two by two, e-mail and phone on their own row with their copy button;
                    // the value being edited takes the whole width.
                    val primaryRow: @Composable (SheetField, Modifier) -> Unit = { item, modifier ->
                        PrimaryRow(
                            field = item.field,
                            value = item.value,
                            editable = editable,
                            editing = draft.editingId == item.field.id,
                            editValue = draft.editValue,
                            onEditValue = { draft.editValue = it },
                            onStartEdit = { startEdit(item.field.id, item.value) },
                            onConfirm = {
                                if (editable) {
                                    commitEdit()
                                    refocus()
                                }
                            },
                            onCancel = {
                                draft.editingId = null
                                refocus()
                            },
                            showIcon = isWideSheetValue(item.field),
                            modifier = modifier,
                        )
                    }
                    sheetKeyRows(content.primary, draft.editingId).forEachIndexed { index, row ->
                        if (index > 0) RowDivider()
                        if (row.size == 1) {
                            primaryRow(row[0], Modifier)
                        } else {
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                                primaryRow(row[0], Modifier.weight(1f).fillMaxHeight())
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                primaryRow(row[1], Modifier.weight(1f).fillMaxHeight())
                            }
                        }
                    }
                }
            }
            if (board.checks.isNotEmpty()) {
                Section(stringResource(Res.string.onboarding_follow_up), soft = false) {
                    Block {
                        board.checks.forEachIndexed { index, check ->
                            if (index > 0) RowDivider()
                            val mark = person.checks[check.id]
                            val on = mark?.on == true
                            val line = when {
                                mark == null || !mark.on || mark.at <= 0L -> null
                                mark.by.isNotBlank() -> stringResource(Res.string.onboarding_checked_by, formatDate(mark.at), mark.by)
                                else -> stringResource(Res.string.onboarding_checked_on, formatDate(mark.at))
                            }
                            CheckRow(
                                label = check.name,
                                line = line,
                                on = on,
                                enabled = editable,
                                onToggle = { sheetWrites.launch { service.setCheck(id, check.id, !on) } },
                            )
                        }
                    }
                }
            }
            OnboardingAccountBlock(
                viewModel = viewModel,
                service = service,
                person = person,
                fields = fields,
                compact = compact,
                enabled = editable,
                onSendForm = onSendForm,
                onShowLink = onShowLink,
                onReview = onReview,
                onWorkspace = onWorkspace,
                onWorkspaceFinish = onWorkspaceFinish,
            )
            if (showOtherAnswers(content, editable)) {
                Section(stringResource(Res.string.onboarding_other_answers), soft = true) {
                    Block {
                        // Every answer is corrected in place, as in the first block; an answer being added
                        // shows as an empty row in edition until it is saved or abandoned.
                        val adding = content.toFill.firstOrNull { it.id == draft.editingId }
                        val rows = content.secondary + listOfNotNull(adding?.let { SheetField(it, "") })
                        rows.forEachIndexed { index, item ->
                            if (index > 0) RowDivider()
                            PrimaryRow(
                                field = item.field,
                                value = item.value,
                                editable = editable,
                                editing = draft.editingId == item.field.id,
                                editValue = draft.editValue,
                                onEditValue = { draft.editValue = it },
                                onStartEdit = { startEdit(item.field.id, item.value) },
                                onConfirm = {
                                    if (editable) {
                                        commitEdit()
                                        refocus()
                                    }
                                },
                                onCancel = {
                                    draft.editingId = null
                                    refocus()
                                },
                                showIcon = false,
                            )
                        }
                        val choices = content.toFill.filter { it.id != draft.editingId }
                        if (editable && choices.isNotEmpty()) {
                            if (rows.isNotEmpty()) RowDivider()
                            AddAnswerRow(choices = choices, onPick = { startEdit(it.id, "") })
                        }
                    }
                }
            }
            Section(stringResource(Res.string.onboarding_note), soft = true) {
                NoteField(
                    value = draft.note,
                    onValue = { draft.note = it.take(OnboardingLimits.TEXT) },
                    enabled = editable,
                )
            }
        }
        SheetActions(
            archived = archived,
            enabled = editable,
            onArchive = {
                saveNote()
                onClose()
                sheetWrites.launch { service.archive(id) }
            },
            onRestore = { sheetWrites.launch { service.restore(id) } },
            onDelete = { deleting = true },
        )
    }

    if (deleting) {
        OnboardingDeleteDialog(
            name = name.ifBlank { stringResource(Res.string.onboarding_no_name) },
            onConfirm = {
                deleting = false
                if (!editable) return@OnboardingDeleteDialog
                draft.discarded = true
                onClose()
                sheetWrites.launch { service.delete(id) }
            },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun SheetHeader(
    person: OnboardingPerson,
    name: String,
    received: String?,
    board: OnboardingBoard,
    columns: List<BoardColumn>,
    enabled: Boolean,
    wide: Boolean,
    onMove: (columnId: String) -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // The column the board shows the person in: a card of a removed column sits in the arrival column.
    val currentId = columns.firstOrNull { column -> column.cards.any { it.id == person.id } }?.column?.id
        ?: person.columnId.takeIf { id -> board.columns.any { it.id == id } }
        ?: board.arrivalColumnId
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (wide) 24.dp else 16.dp,
                end = if (wide) 12.dp else 16.dp,
                top = if (wide) 20.dp else 4.dp,
                bottom = 14.dp,
            ),
        verticalAlignment = Alignment.Top,
    ) {
        OnboardingAvatar(name = name, unseen = !person.seen, size = 52.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name.ifBlank { stringResource(Res.string.onboarding_no_name) },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (name.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
            )
            if (received != null) {
                Text(
                    stringResource(Res.string.onboarding_received_on, received),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            ColumnSelector(
                board = board,
                currentId = currentId,
                enabled = enabled,
                onMove = onMove,
            )
        }
        if (wide) {
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.close), tint = scheme.onSurfaceVariant)
            }
        }
    }
}

/** The tonal chip naming the person's column; it opens the list of columns. */
@Composable
private fun ColumnSelector(board: OnboardingBoard, currentId: String, enabled: Boolean, onMove: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    val currentName = board.columns.firstOrNull { it.id == currentId }?.name.orEmpty()
    val moveTo = stringResource(Res.string.onboarding_move_to)
    Box(Modifier.padding(top = 4.dp)) {
        Box(
            modifier = Modifier
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled, role = Role.DropdownList, onClickLabel = moveTo) { open = true },
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(scheme.secondaryContainer)
                    .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    currentName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (enabled) {
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Spacer(Modifier.width(6.dp))
                }
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                moveTo,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            board.columns.forEach { column ->
                val current = column.id == currentId
                DropdownMenuItem(
                    text = {
                        Text(
                            column.name,
                            fontWeight = if (current) FontWeight.SemiBold else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = if (current) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        if (!current) onMove(column.id)
                    },
                )
            }
        }
    }
}

@Composable
internal fun Section(title: String, soft: Boolean, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (soft) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        content()
    }
}

@Composable
internal fun Block(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(BlockShape).background(MaterialTheme.colorScheme.surfaceContainerLow),
        content = content,
    )
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun iconFor(target: OnboardingTarget): ImageVector = when (target) {
    OnboardingTarget.FIRST_NAME, OnboardingTarget.LAST_NAME, OnboardingTarget.FULL_NAME -> Icons.Outlined.Person
    OnboardingTarget.EMAIL -> Icons.Outlined.Mail
    OnboardingTarget.PHONE -> Icons.Outlined.Call
    OnboardingTarget.BIRTH_DATE, OnboardingTarget.AGE -> Icons.Outlined.Cake
    OnboardingTarget.GENDER -> Icons.Outlined.Wc
    OnboardingTarget.CUSTOM -> Icons.Outlined.TextFields
}

/**
 * One primary field: icon, label above value. A click on the row edits the value in place; Enter
 * or the tick saves, Escape or the cross abandons. E-mail and phone have a copy button.
 */
@Composable
private fun PrimaryRow(
    field: OnboardingField,
    value: String,
    editable: Boolean,
    editing: Boolean,
    editValue: TextFieldValue,
    onEditValue: (TextFieldValue) -> Unit,
    onStartEdit: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    showIcon: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val copyable = (field.target == OnboardingTarget.EMAIL || field.target == OnboardingTarget.PHONE) && value.isNotBlank()
    val hasButton = editing || copyable
    // Every row is at least 56 dp and its buttons 40 dp, so rows with and without a copy button match.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = editable && !editing, onClickLabel = stringResource(Res.string.edit), onClick = onStartEdit)
            .padding(start = 16.dp, end = if (hasButton) 8.dp else 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showIcon) {
            Icon(iconFor(field.target), contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            FieldLabel(field.label)
            if (editing) {
                InlineEditor(
                    value = editValue,
                    onValue = onEditValue,
                    target = field.target,
                    onConfirm = onConfirm,
                    onCancel = onCancel,
                )
            } else if (value.isNotBlank()) {
                Text(
                    value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                )
            } else if (editable) {
                Text(
                    stringResource(Res.string.edit),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.outline,
                )
            }
        }
        if (editing) {
            Spacer(Modifier.width(4.dp))
            IconButton(onClick = onConfirm, enabled = editable, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Check, contentDescription = stringResource(Res.string.save), tint = scheme.primary)
            }
            IconButton(onClick = onCancel, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.cancel), tint = scheme.onSurfaceVariant)
            }
        } else if (copyable) {
            CopyButton(value)
        }
    }
}

/** Last row of the other answers: a menu of the active fields this person has no value for. */
@Composable
private fun AddAnswerRow(choices: List<OnboardingField>, onPick: (OnboardingField) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.DropdownList) { open = true }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(Res.string.onboarding_answer_add),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { field ->
                DropdownMenuItem(
                    text = { Text(field.label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        open = false
                        onPick(field)
                    },
                )
            }
        }
    }
}

/** The sheet's in-place editor: Enter or the tick saves, Escape or the cross abandons. Also used by the send window. */
@Composable
internal fun InlineEditor(
    value: TextFieldValue,
    onValue: (TextFieldValue) -> Unit,
    target: OnboardingTarget,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BasicTextField(
        value = value,
        onValueChange = { next -> onValue(next.cappedTo(OnboardingLimits.TEXT)) },
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface, fontWeight = FontWeight.Medium),
        cursorBrush = SolidColor(scheme.primary),
        maxLines = 6,
        keyboardOptions = KeyboardOptions(
            keyboardType = when (target) {
                OnboardingTarget.EMAIL -> KeyboardType.Email
                OnboardingTarget.PHONE -> KeyboardType.Phone
                else -> KeyboardType.Text
            },
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onConfirm() }),
        modifier = Modifier
            .padding(top = 4.dp)
            .fillMaxWidth()
            .focusRequester(focus)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.Enter, Key.NumPadEnter -> {
                        onConfirm()
                        true
                    }
                    Key.Escape -> {
                        onCancel()
                        true
                    }
                    else -> false
                }
            },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(scheme.surfaceContainerLowest)
                    .border(2.dp, scheme.primary, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) { inner() }
        },
    )
}

/** Copies [value]; the icon turns into a tick for a moment. */
@Composable
private fun CopyButton(value: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }
    IconButton(
        onClick = {
            clipboard.setText(AnnotatedString(value))
            copied = true
        },
        modifier = Modifier.size(40.dp),
    ) {
        Icon(
            if (copied) Icons.Filled.Check else Icons.Outlined.ContentCopy,
            contentDescription = stringResource(Res.string.portal_password_copy),
            tint = if (copied) pillColors(PillTone.OK).content else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** A follow-up check: a box ticked in the OK green, and under it who ticked it and when. */
@Composable
private fun CheckRow(label: String, line: String?, on: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ok = pillColors(PillTone.OK)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .toggleable(value = on, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(start = 14.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = on,
            onCheckedChange = null,
            enabled = enabled,
            colors = CheckboxDefaults.colors(
                checkedColor = ok.content,
                checkmarkColor = ok.container,
                uncheckedColor = scheme.outline,
            ),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
            )
            if (line != null) {
                Text(line, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun NoteField(value: String, onValue: (String) -> Unit, enabled: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValue,
        readOnly = !enabled,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant),
        cursorBrush = SolidColor(scheme.primary),
        interactionSource = interaction,
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 88.dp)
                    .clip(shape)
                    .background(scheme.surfaceContainerLow)
                    .then(if (focused && enabled) Modifier.border(2.dp, scheme.primary, shape) else Modifier)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) { inner() }
        },
    )
}

@Composable
private fun SheetActions(
    archived: Boolean,
    enabled: Boolean,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        RowDivider()
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Archive and restore in a neutral colour: only Delete, which cannot be undone, is in the error colour.
            val neutral = ButtonDefaults.textButtonColors(contentColor = scheme.onSurfaceVariant)
            if (archived) {
                TextButton(onClick = onRestore, enabled = enabled, colors = neutral) {
                    Icon(Icons.Outlined.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.onboarding_restore), maxLines = 1)
                }
            } else {
                TextButton(onClick = onArchive, enabled = enabled, colors = neutral) {
                    Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.onboarding_archive), maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = onDelete,
                enabled = enabled,
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.onboarding_delete), maxLines = 1)
            }
        }
    }
}
