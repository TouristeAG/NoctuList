package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.onboarding.OnboardingField
import com.eventmanager.app.onboarding.OnboardingLimits
import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingTarget
import com.eventmanager.app.onboarding.archivedPeople
import com.eventmanager.app.onboarding.displayName
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.onboarding_add
import com.eventmanager.app.resources.onboarding_add_more_fields
import com.eventmanager.app.resources.onboarding_add_title
import com.eventmanager.app.resources.onboarding_archived_on
import com.eventmanager.app.resources.onboarding_archives
import com.eventmanager.app.resources.onboarding_archives_empty
import com.eventmanager.app.resources.onboarding_delete
import com.eventmanager.app.resources.onboarding_delete_confirm
import com.eventmanager.app.resources.onboarding_delete_many_confirm
import com.eventmanager.app.resources.onboarding_no_name
import com.eventmanager.app.resources.onboarding_restore
import com.eventmanager.app.resources.onboarding_search_empty
import com.eventmanager.app.ui.components.DialogWindowFollowsScreenSize
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import org.jetbrains.compose.resources.stringResource

/** Largest height of the add dialog; it never comes closer than [AddDialogMargin] to the window's edges. */
private val AddDialogMaxHeight = 640.dp
private val AddDialogMargin = 24.dp

/**
 * Adds a person by hand. The highlighted fields come first; the other active fields wait behind an
 * "Other fields" row, closed at first. The dialog is at most 640 dp tall and 48 dp shorter than the
 * window, and its fields scroll inside. [onAdd] receives the trimmed values, without the blank ones,
 * and is only reachable with at least one value and while [enabled].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingAddDialog(
    fields: List<OnboardingField>,
    enabled: Boolean,
    onAdd: (values: Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val active = remember(fields) { fields.filter { it.active } }
    // Without any highlighted field, every active field shows at once.
    val first = remember(active) { active.filter { it.primary }.ifEmpty { active } }
    val more = remember(active, first) { active.filter { it !in first } }
    var moreOpen by remember { mutableStateOf(false) }
    // Opening "Other fields" scrolls the first of them into view; closing scrolls nothing.
    val firstMore = remember { BringIntoViewRequester() }
    var revealMore by remember { mutableStateOf(0) }
    LaunchedEffect(revealMore) {
        if (revealMore == 0) return@LaunchedEffect
        withFrameNanos { }
        firstMore.bringIntoView()
    }
    val values = remember { mutableStateMapOf<String, String>() }
    val cleaned = active
        .associate { it.id to values[it.id].orEmpty().trim() }
        .filterValues { it.isNotEmpty() }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    val confirm = { if (enabled && cleaned.isNotEmpty()) onAdd(cleaned) }
    val shown = if (moreOpen) first + more else first
    val scheme = MaterialTheme.colorScheme

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        DialogWindowFollowsScreenSize()
        BoxWithConstraints(Modifier.fillMaxSize().padding(AddDialogMargin), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 560.dp)
                    .heightIn(max = minOf(maxHeight, AddDialogMaxHeight)),
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.surfaceContainerHigh,
            ) {
                Column(Modifier.padding(top = 24.dp, bottom = 18.dp)) {
                    Text(
                        stringResource(Res.string.onboarding_add_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        shown.forEachIndexed { index, field ->
                            if (index == first.size) MoreFieldsRow(open = true) { moreOpen = false }
                            AddField(
                                field = field,
                                value = values[field.id].orEmpty(),
                                onValue = { values[field.id] = it.take(OnboardingLimits.TEXT) },
                                last = index == shown.lastIndex,
                                onDone = confirm,
                                modifier = when (index) {
                                    0 -> Modifier.focusRequester(firstFocus)
                                    first.size -> Modifier.bringIntoViewRequester(firstMore)
                                    else -> Modifier
                                },
                            )
                        }
                        if (!moreOpen && more.isNotEmpty()) {
                            MoreFieldsRow(open = false) {
                                moreOpen = true
                                revealMore++
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
                        TextButton(onClick = confirm, enabled = enabled && cleaned.isNotEmpty()) {
                            Text(stringResource(Res.string.onboarding_add))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddField(
    field: OnboardingField,
    value: String,
    onValue: (String) -> Unit,
    last: Boolean,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(field.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = when (field.target) {
                OnboardingTarget.EMAIL, OnboardingTarget.PHONE -> KeyboardCapitalization.None
                OnboardingTarget.FIRST_NAME, OnboardingTarget.LAST_NAME, OnboardingTarget.FULL_NAME ->
                    KeyboardCapitalization.Words
                else -> KeyboardCapitalization.Sentences
            },
            keyboardType = when (field.target) {
                OnboardingTarget.EMAIL -> KeyboardType.Email
                OnboardingTarget.PHONE -> KeyboardType.Phone
                else -> KeyboardType.Text
            },
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = modifier.fillMaxWidth(),
    )
}

/** The row that shows or hides the fields that are not highlighted. */
@Composable
private fun MoreFieldsRow(open: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.onboarding_add_more_fields),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = scheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = scheme.primary,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Asks before deleting [name] for good. */
@Composable
fun OnboardingDeleteDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    DeleteConfirm(stringResource(Res.string.onboarding_delete_confirm, name), onConfirm, onDismiss)

/** The same question for several people at once, from the board's selection. */
@Composable
fun OnboardingDeleteManyDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    DeleteConfirm(stringResource(Res.string.onboarding_delete_many_confirm, count), onConfirm, onDismiss)

@Composable
private fun DeleteConfirm(question: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Text(
                question,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(Res.string.onboarding_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

/**
 * The archived people, most recently archived first, with a search on name or e-mail. Full screen
 * under 600 dp, a large rounded window otherwise, as the PhotoBooth admin windows. [editable] false
 * keeps the list readable and disables Restore and Delete. Delete asks first.
 */
@Composable
fun OnboardingArchivesDialog(
    people: List<OnboardingPerson>,
    fields: List<OnboardingField>,
    editable: Boolean,
    onRestore: (OnboardingPerson) -> Unit,
    onDelete: (OnboardingPerson) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<OnboardingPerson?>(null) }
    val rows = remember(people, fields, query) { archivedPeople(people, fields, query) }
    val formatDate = rememberOnboardingDateFormatter()
    val noName = stringResource(Res.string.onboarding_no_name)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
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
                shape = RoundedCornerShape(if (compact) 0.dp else 24.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                // The list keeps a readable width, centred in the large window; the close button sits
                // in the window's corner.
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.fillMaxHeight().widthIn(max = ArchivesMaxWidth).fillMaxWidth()) {
                        ArchivesHeader(compact = compact, query = query, onQuery = { query = it }, onDismiss = onDismiss)
                        if (rows.isEmpty()) {
                            Box(
                                Modifier.fillMaxWidth().weight(1f).padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    stringResource(
                                        if (query.isBlank()) Res.string.onboarding_archives_empty else Res.string.onboarding_search_empty,
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            val motion = adminMotionOn()
                            val entrance = rememberAdminEntrance(query.trim())
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentPadding = PaddingValues(
                                    start = if (compact) 16.dp else 24.dp,
                                    end = if (compact) 16.dp else 24.dp,
                                    bottom = 24.dp,
                                ),
                            ) {
                                itemsIndexed(rows, key = { _, person -> person.id }) { index, person ->
                                    ArchiveRow(
                                        name = displayName(person, fields),
                                        noName = noName,
                                        archivedOn = person.archivedAt.takeIf { it > 0L }?.let(formatDate),
                                        first = index == 0,
                                        last = index == rows.lastIndex,
                                        compact = compact,
                                        editable = editable,
                                        onRestore = { onRestore(person) },
                                        onDelete = { deleting = person },
                                        modifier = (if (motion) Modifier.animateItem() else Modifier)
                                            .adminEntrance(index, query.trim(), entrance),
                                    )
                                }
                            }
                        }
                    }
                    if (!compact) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp),
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(Res.string.close),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        deleting?.let { person ->
            val name = displayName(person, fields).ifBlank { noName }
            OnboardingDeleteDialog(
                name = name,
                onConfirm = {
                    deleting = null
                    onDelete(person)
                },
                onDismiss = { deleting = null },
            )
        }
    }
}

@Composable
private fun ArchivesHeader(compact: Boolean, query: String, onQuery: (String) -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (compact) 4.dp else 24.dp,
                // In the large window the close button sits in the corner: the search field stays clear of it
                // when the list column takes the whole width.
                end = if (compact) 16.dp else ArchivesCloseClearance,
                top = if (compact) 8.dp else 18.dp,
                bottom = 14.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (compact) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
                }
                Spacer(Modifier.width(4.dp))
            }
            Text(
                stringResource(Res.string.onboarding_archives),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!compact) SearchPill(query = query, onQuery = onQuery, modifier = Modifier.width(240.dp))
        }
        if (compact) {
            SearchPill(query = query, onQuery = onQuery, modifier = Modifier.fillMaxWidth().padding(start = 12.dp))
        }
    }
}

/** Room kept at the end of the archives header for the corner close button (12 dp margin, 48 dp button, 12 dp gap). */
private val ArchivesCloseClearance = 72.dp

/** Width of the archives list inside the large window. */
private val ArchivesMaxWidth = 720.dp

/** One archived person, inside a rounded block shared with its neighbours. */
@Composable
private fun ArchiveRow(
    name: String,
    noName: String,
    archivedOn: String?,
    first: Boolean,
    last: Boolean,
    compact: Boolean,
    editable: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(
        topStart = if (first) 16.dp else 0.dp,
        topEnd = if (first) 16.dp else 0.dp,
        bottomStart = if (last) 16.dp else 0.dp,
        bottomEnd = if (last) 16.dp else 0.dp,
    )
    Column(modifier.fillMaxWidth().background(scheme.surfaceContainerLow, shape)) {
        if (!first) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = scheme.outlineVariant.copy(alpha = 0.45f),
            )
        }
        val buttons: @Composable () -> Unit = {
            TextButton(
                onClick = onRestore,
                enabled = editable,
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.onSurfaceVariant),
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Icon(Icons.Outlined.Unarchive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.onboarding_restore), maxLines = 1)
            }
            TextButton(
                onClick = onDelete,
                enabled = editable,
                colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.onboarding_delete), maxLines = 1)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(start = 16.dp, end = if (compact) 16.dp else 8.dp, top = 10.dp, bottom = if (compact) 4.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OnboardingAvatar(name = name, unseen = false, size = 36.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name.ifBlank { noName },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (name.isBlank()) scheme.onSurfaceVariant else scheme.onSurface,
                )
                if (archivedOn != null) {
                    Text(
                        stringResource(Res.string.onboarding_archived_on, archivedOn),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (!compact) {
                Spacer(Modifier.width(8.dp))
                buttons()
            }
        }
        if (compact) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 58.dp, end = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) { buttons() }
        }
    }
}
