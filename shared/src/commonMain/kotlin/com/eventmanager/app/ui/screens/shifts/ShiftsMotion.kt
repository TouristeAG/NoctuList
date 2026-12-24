package com.eventmanager.app.ui.screens.shifts

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.ui.components.admin.AdminControlHeight
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminSurfaceAlpha
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminSpring
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.pushPop as adminPushPop
import com.eventmanager.app.ui.components.admin.rowHighlight as adminRowHighlight

// The shared admin kit lives in ui/components/admin. These names stay for the Shifts files
// (and the pages that borrowed them) until each one imports the kit directly.

internal val LocalShiftsMotion = LocalAdminMotion

@Composable
internal fun <T> shiftsSpring(stiffness: Float = Spring.StiffnessMediumLow): FiniteAnimationSpec<T> = adminSpring(stiffness)

@Composable
internal fun <T> shiftsTween(durationMillis: Int = 260): FiniteAnimationSpec<T> = adminTween(durationMillis)

internal fun fadeThrough(enabled: Boolean): ContentTransform = com.eventmanager.app.ui.components.admin.fadeThrough(enabled)

internal fun <S> AnimatedContentTransitionScope<S>.pushPop(enabled: Boolean, forward: Boolean): ContentTransform = adminPushPop(enabled, forward)

internal fun barEnter(enabled: Boolean): EnterTransition = com.eventmanager.app.ui.components.admin.barEnter(enabled)

internal fun barExit(enabled: Boolean): ExitTransition = com.eventmanager.app.ui.components.admin.barExit(enabled)

@Composable
internal fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = AdminShapes.panel,
    alpha: Float = AdminSurfaceAlpha,
    content: @Composable () -> Unit,
) = com.eventmanager.app.ui.components.admin.GlassCard(modifier, shape, alpha, content)

@Composable
internal fun Modifier.rowHighlight(selected: Boolean, shape: Shape? = null, onClick: () -> Unit): Modifier =
    adminRowHighlight(selected, shape, onClick)

@Composable
internal fun <T> MainSwitch(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    segmentWidth: Dp? = 170.dp,
    height: Dp = 44.dp,
) = com.eventmanager.app.ui.components.admin.MainSwitch(options, selected, onSelect, modifier, segmentWidth, height)

@Composable
internal fun PillSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) = com.eventmanager.app.ui.components.admin.PillSearchField(value, onValueChange, placeholder, modifier, readOnly, AdminControlHeight, onDone, trailing)

@Composable
internal fun SmallClearButton(description: String? = null, onClick: () -> Unit) =
    com.eventmanager.app.ui.components.admin.SmallClearButton(description, onClick)

@Composable
internal fun <T> PillPicker(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    prefix: String? = null,
) = com.eventmanager.app.ui.components.admin.PillPicker(label, value, options, optionLabel, onPick, modifier, prefix = prefix)
