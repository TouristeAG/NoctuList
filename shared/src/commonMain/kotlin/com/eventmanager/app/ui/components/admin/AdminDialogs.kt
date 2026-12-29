package com.eventmanager.app.ui.components.admin

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.PopupProperties
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.close
import com.eventmanager.app.ui.utils.getScreenWidthDp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.AdminPressScale
import com.eventmanager.app.ui.components.admin.AdminHoverScale
import com.eventmanager.app.ui.components.admin.AdminRowPressScale
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.SuccessCheck
import kotlin.time.TimeSource

// ---------------------------------------------------------------- tones

/** Colour family of an icon, a tile or a confirmation. */
enum class AdminTone { Neutral, Primary, Danger, Positive }

@Composable
internal fun toneContainer(tone: AdminTone): Color {
    val scheme = MaterialTheme.colorScheme
    return when (tone) {
        AdminTone.Neutral -> scheme.surfaceVariant
        AdminTone.Primary -> scheme.primaryContainer
        AdminTone.Danger -> scheme.errorContainer
        AdminTone.Positive -> positiveContainerColor()
    }
}

@Composable
internal fun toneContent(tone: AdminTone): Color {
    val scheme = MaterialTheme.colorScheme
    return when (tone) {
        AdminTone.Neutral -> scheme.onSurfaceVariant
        AdminTone.Primary -> scheme.onPrimaryContainer
        AdminTone.Danger -> if (isDarkScheme()) scheme.onErrorContainer else scheme.error
        AdminTone.Positive -> onPositiveContainerColor()
    }
}

// ---------------------------------------------------------------- scopes

/** What a dialog's content and buttons can do with the window around them. */
interface AdminDialogScope {
    /** True when the window is drawn as a sheet rising from the bottom (phones). */
    val isSheet: Boolean

    /**
     * Animates the window away, then runs [then] (by default the dialog's onDismissRequest).
     * If [then] keeps the dialog on screen (a refused value, a failed save), it comes back.
     */
    fun close(then: (() -> Unit)? = null)

    /** A short shake of the window: the value was refused. */
    fun shake()
}

class AdminContentScope internal constructor(column: ColumnScope, dialog: AdminDialogScope) :
    ColumnScope by column, AdminDialogScope by dialog

class AdminActionsScope internal constructor(private val row: RowScope, dialog: AdminDialogScope) :
    RowScope by row, AdminDialogScope by dialog {

    /** A button of the dialog's bottom row. On a sheet the buttons share the width. */
    @Composable
    fun Action(
        text: String,
        onClick: () -> Unit,
        kind: AdminButtonKind = AdminButtonKind.Primary,
        enabled: Boolean = true,
        state: AdminButtonState = AdminButtonState.Idle,
        icon: ImageVector? = null,
    ) {
        AdminDialogButton(
            text = text,
            onClick = onClick,
            modifier = if (isSheet) with(row) { Modifier.weight(1f) } else Modifier,
            kind = kind,
            enabled = enabled,
            state = state,
            icon = icon,
        )
    }

    /** "Cancel": closes the window with its animation. */
    @Composable
    fun CancelAction(text: String = stringResource(Res.string.cancel), enabled: Boolean = true) {
        Action(text = text, onClick = { close() }, kind = AdminButtonKind.Secondary, enabled = enabled)
    }
}

internal val LocalAdminInSheet = staticCompositionLocalOf { false }

/** Width below which admin dialogs become bottom sheets. */
val AdminSheetBreakpoint = 600.dp

/** Forces the sheet (true) or the centred window (false); null decides by width. For render tests. */
val LocalAdminSheetOverride = staticCompositionLocalOf<Boolean?> { null }

@Composable
fun adminUsesSheet(): Boolean = LocalAdminSheetOverride.current ?: (getScreenWidthDp() < AdminSheetBreakpoint)

// ---------------------------------------------------------------- the window

/**
 * The one window of the admin pages: a centred card on tablets and computers, a sheet that
 * rises from the bottom on phones. It fades and settles in, leaves the same way, and follows
 * the "page animations" setting.
 *
 * [icon] draws a round tinted icon above the title (confirmations); [leading] sits left of the
 * title instead (an avatar). [dismissible] false keeps it open (while saving).
 */
@Composable
fun AdminDialog(
    onDismissRequest: () -> Unit,
    title: String? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTone: AdminTone = AdminTone.Primary,
    leading: (@Composable () -> Unit)? = null,
    maxWidth: Dp = 440.dp,
    dismissible: Boolean = true,
    showClose: Boolean = icon == null,
    scrollable: Boolean = true,
    /** Drawn in the title row, before the close button, on a centred window only. */
    headerTrailing: (@Composable (AdminDialogScope) -> Unit)? = null,
    actions: (@Composable AdminActionsScope.() -> Unit)? = null,
    content: @Composable AdminContentScope.() -> Unit = {},
) {
    val body: @Composable (AdminDialogScope) -> Unit = { scope ->
        AdminDialogBody(scope, title, subtitle, icon, iconTone, leading, showClose && dismissible, scrollable, actions, content, headerTrailing)
    }
    if (adminUsesSheet()) {
        AdminSheetWindow(onDismissRequest, dismissible, modifier, body)
    } else {
        AdminCenteredWindow(onDismissRequest, dismissible, maxWidth, modifier, body)
    }
}

private suspend fun awaitFrames(count: Int) = repeat(count) { withFrameNanos { } }

@Composable
private fun AdminCenteredWindow(
    onDismissRequest: () -> Unit,
    dismissible: Boolean,
    maxWidth: Dp,
    modifier: Modifier,
    body: @Composable (AdminDialogScope) -> Unit,
) {
    val motion = adminMotionOn()
    val progress = remember { Animatable(if (motion) 0f else 1f) }
    val shakeX = remember { Animatable(0f) }
    val coroutines = rememberCoroutineScope()
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestDismissible by rememberUpdatedState(dismissible)
    var closing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (motion) progress.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 520f))
    }

    val scope = remember(motion) {
        object : AdminDialogScope {
            override val isSheet = false
            override fun close(then: (() -> Unit)?) {
                if (closing) return
                closing = true
                coroutines.launch {
                    if (motion) progress.animateTo(0f, tween(160, easing = FastOutLinearInEasing))
                    (then ?: latestDismiss)()
                    // Still on screen after the action: it kept the window open, show it again.
                    awaitFrames(2)
                    closing = false
                    if (motion) progress.animateTo(1f, tween(220, easing = AdminEasing)) else progress.snapTo(1f)
                }
            }
            override fun shake() {
                if (!motion) return
                coroutines.launch {
                    for (x in floatArrayOf(-7f, 7f, -6f, 5f, -3f, 0f)) shakeX.animateTo(x, tween(45))
                }
            }
        }
    }

    Dialog(onDismissRequest = { if (latestDismissible) scope.close() }, properties = adminDialogProperties()) {
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (adminDialogDrawsScrim) {
                        Modifier.drawBehind { drawRect(Color.Black.copy(alpha = 0.32f * progress.value.coerceIn(0f, 1f))) }
                    } else Modifier,
                )
                .pointerInput(Unit) { detectTapGestures { if (latestDismissible) scope.close() } }
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = modifier
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = progress.value
                        alpha = p.coerceIn(0f, 1f)
                        val s = 0.96f + 0.04f * p
                        scaleX = s
                        scaleY = s
                        translationX = shakeX.value.dp.toPx()
                    }
                    // Taps on the card itself must not reach the scrim behind it.
                    .pointerInput(Unit) { detectTapGestures { } },
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 2.dp,
                shadowElevation = 16.dp,
                border = if (isDarkScheme()) BorderStroke(1.dp, adminBorderColor()) else null,
            ) {
                OpaquePopupSurfaces { body(scope) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminSheetWindow(
    onDismissRequest: () -> Unit,
    dismissible: Boolean,
    modifier: Modifier,
    body: @Composable (AdminDialogScope) -> Unit,
) {
    val motion = adminMotionOn()
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestDismissible by rememberUpdatedState(dismissible)
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || latestDismissible },
    )
    val coroutines = rememberCoroutineScope()
    val shakeX = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }

    val scope = remember(motion) {
        object : AdminDialogScope {
            override val isSheet = true
            override fun close(then: (() -> Unit)?) {
                if (closing) return
                closing = true
                coroutines.launch {
                    if (motion) runCatching { state.hide() }
                    (then ?: latestDismiss)()
                    awaitFrames(2)
                    closing = false
                    if (!state.isVisible) runCatching { state.show() }
                }
            }
            override fun shake() {
                if (!motion) return
                coroutines.launch {
                    for (x in floatArrayOf(-7f, 7f, -6f, 5f, -3f, 0f)) shakeX.animateTo(x, tween(45))
                }
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = { latestDismiss() },
        modifier = modifier,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surface,
        contentColor = scheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { AdminSheetHandle() },
    ) {
        CompositionLocalProvider(LocalAdminInSheet provides true, LocalUiOpacityOverride provides 1f) {
            Box(Modifier.graphicsLayer { translationX = shakeX.value.dp.toPx() }) {
                body(scope)
            }
        }
    }
}

@Composable
private fun AdminSheetHandle() {
    Box(
        Modifier
            .padding(top = 10.dp, bottom = 6.dp)
            .size(width = 36.dp, height = 4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
    )
}

/**
 * A bottom sheet in the admin style for content that lays itself out (its own padding and
 * scroll). For a titled window with buttons, use [AdminDialog].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surface,
        contentColor = scheme.onSurface,
        tonalElevation = 0.dp,
        dragHandle = { AdminSheetHandle() },
    ) {
        CompositionLocalProvider(LocalAdminInSheet provides true, LocalUiOpacityOverride provides 1f) {
            Column(Modifier.adminEntrance(0)) { content() }
        }
    }
}

@Composable
private fun AdminDialogBody(
    scope: AdminDialogScope,
    title: String?,
    subtitle: String?,
    icon: ImageVector?,
    iconTone: AdminTone,
    leading: (@Composable () -> Unit)?,
    showClose: Boolean,
    scrollable: Boolean,
    actions: (@Composable AdminActionsScope.() -> Unit)?,
    content: @Composable AdminContentScope.() -> Unit,
    headerTrailing: (@Composable (AdminDialogScope) -> Unit)? = null,
) {
    val sheet = scope.isSheet
    val closeButton = showClose && !sheet
    Column(Modifier.padding(top = if (sheet) 6.dp else 22.dp, bottom = if (sheet) 24.dp else 20.dp)) {
        if (title != null || icon != null || leading != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = if (closeButton) 12.dp else 24.dp)
                    .adminEntrance(0),
                verticalAlignment = if (icon != null) Alignment.Top else Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (icon != null) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        AdminToneIcon(icon, iconTone)
                        DialogTitle(title, subtitle)
                    }
                } else {
                    leading?.invoke()
                    Box(Modifier.weight(1f)) { DialogTitle(title, subtitle) }
                }
                if (!sheet) headerTrailing?.invoke(scope)
                if (closeButton) {
                    IconButton(onClick = { scope.close() }, modifier = Modifier.offset(y = if (icon != null) (-6).dp else 0.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
                    }
                }
            }
        }
        Column(
            Modifier
                .weight(1f, fill = false)
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 24.dp)
                .padding(top = 16.dp, bottom = 4.dp)
                .adminEntrance(1),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AdminContentScope(this, scope).content()
        }
        if (actions != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 16.dp)
                    .adminEntrance(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AdminActionsScope(this, scope).actions()
            }
        }
    }
}

@Composable
private fun DialogTitle(title: String?, subtitle: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() },
            )
        }
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A round tinted icon that pops in when the window opens. */
@Composable
fun AdminToneIcon(icon: ImageVector, tone: AdminTone, size: Dp = 48.dp) {
    val motion = adminMotionOn()
    val scale = remember { Animatable(if (motion) 0.4f else 1f) }
    LaunchedEffect(Unit) {
        if (motion) {
            awaitFrames(3)
            scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 480f))
        }
    }
    Box(
        Modifier
            .size(size)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = ((scale.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }
            .clip(CircleShape)
            .background(toneContainer(tone)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = toneContent(tone), modifier = Modifier.size(size * 0.46f))
    }
}

// ---------------------------------------------------------------- confirmation

/**
 * "Are you sure?" in the admin style: a tinted icon, the question, what it applies to, and two
 * pill buttons. [items] lists the people or things concerned (five at most are shown).
 */
@Composable
fun AdminConfirmDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    message: String? = null,
    items: List<String> = emptyList(),
    danger: Boolean = false,
    icon: ImageVector? = if (danger) Icons.Outlined.Delete else null,
    dismissLabel: String? = null,
    confirmEnabled: Boolean = true,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    AdminDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = icon,
        iconTone = if (danger) AdminTone.Danger else AdminTone.Primary,
        maxWidth = 420.dp,
        actions = {
            CancelAction(text = dismissLabel ?: stringResource(Res.string.cancel))
            Action(
                text = confirmLabel,
                onClick = { close { onConfirm() } },
                kind = if (danger) AdminButtonKind.Danger else AdminButtonKind.Primary,
                enabled = confirmEnabled,
            )
        },
    ) {
        if (message != null) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (items.isNotEmpty()) AdminItemList(items)
        extra?.invoke(this)
    }
}

/** Short list of names in soft rows, "+n" when there are more than [max]. */
@Composable
fun AdminItemList(items: List<String>, max: Int = 5) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.take(max).forEachIndexed { index, item ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .adminEntrance(index + 1)
                    .clip(AdminShapes.tile)
                    .background(scheme.onSurface.copy(alpha = if (isDarkScheme()) 0.08f else 0.05f))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(scheme.primary))
                Text(item, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (items.size > max) {
            Text(
                "+${items.size - max}",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- buttons

enum class AdminButtonKind { Primary, Secondary, Danger, Text }

enum class AdminButtonState { Idle, Loading, Done }

/**
 * Pill button of the admin dialogs. Sinks a little when pressed; [state] shows a spinner while
 * working and a green check once done.
 */
@Composable
fun AdminDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: AdminButtonKind = AdminButtonKind.Primary,
    enabled: Boolean = true,
    state: AdminButtonState = AdminButtonState.Idle,
    icon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    val interaction = remember { MutableInteractionSource() }
    val done = state == AdminButtonState.Done
    val (container, content) = when {
        done -> positiveColor() to (if (isDarkScheme()) Color(0xFF0F3D22) else Color.White)
        !enabled && state == AdminButtonState.Idle -> when (kind) {
            AdminButtonKind.Secondary, AdminButtonKind.Text -> Color.Transparent to scheme.onSurface.copy(alpha = 0.38f)
            else -> scheme.onSurface.copy(alpha = 0.12f) to scheme.onSurface.copy(alpha = 0.38f)
        }
        else -> when (kind) {
            AdminButtonKind.Primary -> scheme.primary to scheme.onPrimary
            AdminButtonKind.Danger -> scheme.error to scheme.onError
            AdminButtonKind.Secondary -> scheme.surface to scheme.onSurface
            AdminButtonKind.Text -> Color.Transparent to scheme.primary
        }
    }
    val containerColor by animateColorAsState(container, adminTween(220), label = "buttonColor")
    val contentColor by animateColorAsState(content, adminTween(220), label = "buttonContent")
    val height = if (LocalAdminInSheet.current) 48.dp else 44.dp
    Surface(
        onClick = onClick,
        enabled = enabled && state == AdminButtonState.Idle,
        modifier = modifier.adminPress(interaction, AdminPressScale, AdminHoverScale),
        shape = AdminShapes.pill,
        color = containerColor,
        contentColor = contentColor,
        border = if (kind == AdminButtonKind.Secondary && !done) BorderStroke(1.dp, adminBorderColor()) else null,
        interactionSource = interaction,
    ) {
        Box(
            Modifier.defaultMinSize(minWidth = 88.dp, minHeight = height).padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    if (!motion) noContentTransform()
                    else (fadeIn(tween(180)) + scaleIn(spring(dampingRatio = 0.55f, stiffness = 520f), initialScale = 0.6f)) togetherWith fadeOut(tween(100))
                },
                label = "buttonState",
            ) { shown ->
                when (shown) {
                    AdminButtonState.Loading -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = contentColor,
                        strokeWidth = 2.2.dp,
                    )
                    AdminButtonState.Done -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    AdminButtonState.Idle -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- choices

/**
 * A big choice inside a dialog: icon in a rounded square, title, one line of explanation and an
 * arrow that slides on hover.
 */
@Composable
fun AdminChoiceTile(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    tone: AdminTone = AdminTone.Primary,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val active = (hovered || pressed) && enabled
    val border by animateColorAsState(if (active) scheme.primary else adminBorderColor(), adminTween(180), label = "tileBorder")
    val fill by animateColorAsState(
        if (active) scheme.primaryContainer.copy(alpha = 0.35f) else adminCardColor(),
        adminTween(180),
        label = "tileFill",
    )
    val arrow by animateDpAsState(if (active) 4.dp else 0.dp, adminSpring(), label = "tileArrow")
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().adminPress(interaction, AdminRowPressScale).graphicsLayer { alpha = if (enabled) 1f else 0.5f },
        shape = RoundedCornerShape(18.dp),
        color = fill,
        border = BorderStroke(1.dp, border),
        interactionSource = interaction,
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(toneContainer(tone)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = toneContent(tone), modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (description != null) {
                    Text(description, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.offset(x = arrow),
            )
        }
    }
}

/** A row of pills for common values (amounts, percentages). The picked one fills with the accent. */
@Composable
fun <T> AdminQuickChips(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            val on = option == selected
            val fill by animateColorAsState(if (on) scheme.primary else scheme.surface, adminTween(180), label = "chipFill")
            val text by animateColorAsState(if (on) scheme.onPrimary else scheme.onSurface, adminTween(180), label = "chipText")
            val pop = remember { Animatable(1f) }
            LaunchedEffect(on) {
                if (on && motion) {
                    pop.snapTo(0.9f)
                    pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 600f))
                }
            }
            Surface(
                onClick = { onPick(option) },
                modifier = Modifier.weight(1f).height(38.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                shape = AdminShapes.pill,
                color = fill,
                contentColor = text,
                border = BorderStroke(1.dp, if (on) scheme.primary else adminBorderColor()),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(label(option), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- fields

/** Corner of the text fields inside admin dialogs. */
val AdminFieldShape = RoundedCornerShape(14.dp)

/**
 * Lies over a read-only drop-down field (inside a Box that holds the field) so that any click on
 * it opens the menu. Without it the click lands on the field's text, shows a text cursor, and a
 * click that moves by a pixel is lost.
 *
 * It reads the gesture before its parents: in a bottom sheet the sheet takes any move as the start
 * of a drag and would cancel a plain clickable. A press that stays within the touch slop opens the
 * menu; a longer move is left to the sheet.
 *
 * Pass [expanded] so a tap on the field closes an open menu. On Android the touch first closes the
 * menu as a touch outside it, then reaches this area: without [expanded] the toggle would open the
 * menu again. A tap that lands while the menu is closed, or less than [REOPEN_GUARD_MS] after it
 * closed, only leaves it closed.
 */
@Composable
fun BoxScope.AdminDropdownTapArea(expanded: Boolean? = null, onClick: () -> Unit) {
    val latestOnClick by rememberUpdatedState(onClick)
    val latestExpanded by rememberUpdatedState(expanded)
    val closedAt = remember { arrayOf<TimeSource.Monotonic.ValueTimeMark?>(null) }
    val wasExpanded = remember { booleanArrayOf(false) }
    SideEffect {
        if (expanded != null) {
            if (wasExpanded[0] && !expanded) closedAt[0] = TimeSource.Monotonic.markNow()
            wasExpanded[0] = expanded
        }
    }
    Box(
        Modifier
            .matchParentSize()
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val openAtDown = latestExpanded == true
                    val slop = viewConfiguration.touchSlop
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > slop) break
                        if (!change.pressed) {
                            change.consume()
                            if (!dropdownTapJustClosed(openAtDown, latestExpanded, closedAt[0])) latestOnClick()
                            break
                        }
                    }
                }
            }
            .semantics { role = Role.DropdownList; onClick { latestOnClick(); true } },
    )
}

/** How long after a menu closes a tap on its field counts as the tap that closed it. */
internal const val REOPEN_GUARD_MS = 400L

/**
 * True when the tap on a drop-down field must not toggle it: the menu was open when the finger
 * went down and is closed now, or it closed a moment ago (the popup took the touch as outside).
 */
internal fun dropdownTapJustClosed(
    openAtDown: Boolean,
    expandedNow: Boolean?,
    closedAt: TimeSource.Monotonic.ValueTimeMark?,
): Boolean {
    if (expandedNow != false) return false
    if (openAtDown) return true
    return closedAt != null && closedAt.elapsedNow().inWholeMilliseconds < REOPEN_GUARD_MS
}

/** Colours of the text fields inside admin dialogs: visible border, accent ring when focused. */
@Composable
fun adminTextFieldColors(): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = scheme.primary,
        unfocusedBorderColor = adminBorderColor(),
        focusedContainerColor = scheme.surface,
        unfocusedContainerColor = scheme.surface,
        disabledContainerColor = scheme.surface,
    )
}

// ---------------------------------------------------------------- success

/**
 * A green check that pops and draws itself, with a short line under it. Calls [onFinished]
 * after [holdMillis] (straight away when animations are off and [holdMillis] is 0).
 */
@Composable
fun AdminSuccess(
    title: String,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String? = null,
    holdMillis: Long = 1200,
) {
    val motion = adminMotionOn()
    val latestFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (withFrameNanos { it } - start < holdMillis * 1_000_000L) Unit
        latestFinished()
    }
    Column(
        modifier.fillMaxWidth().padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SuccessCheck(animate = true, diameter = 72.dp)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

// ---------------------------------------------------------------- menus

/** Drop-down menu of the admin pages: rounded, bordered, soft shadow. */
@Composable
fun AdminMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 4.dp),
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = 200.dp),
        offset = offset,
        properties = properties,
        shape = RoundedCornerShape(14.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, adminBorderColor()),
        content = content,
    )
}

/** One line of an [AdminMenu]; [danger] paints it in the error colour. */
@Composable
fun AdminMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    selected: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val color = if (danger) scheme.error else scheme.onSurface
    DropdownMenuItem(
        text = {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        },
        onClick = onClick,
        modifier = modifier
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(if (selected) Modifier.background(scheme.primaryContainer.copy(alpha = 0.45f)) else Modifier),
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(20.dp)) } },
        trailingIcon = trailing ?: if (selected) {
            { Icon(Icons.Default.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp)) }
        } else null,
        enabled = enabled,
        colors = MenuDefaults.itemColors(
            textColor = color,
            leadingIconColor = if (danger) scheme.error else scheme.onSurfaceVariant,
            trailingIconColor = scheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp),
    )
}

@Composable
fun AdminMenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp, horizontal = 12.dp), color = adminBorderColor())
}
