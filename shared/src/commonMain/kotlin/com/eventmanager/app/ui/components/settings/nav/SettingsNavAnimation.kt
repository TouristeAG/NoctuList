package com.eventmanager.app.ui.components.settings.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.eventmanager.app.ui.components.admin.AdminEasing
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.adminMotionOn

/** Same timings as the admin pages' kit (AdminMotion): the settings move like every other page. */
const val SETTINGS_SCROLL_MS = 220

/**
 * Whether the settings animate: the "page animations" setting given by the screen, and never
 * when the admin shell around it has the animations off.
 */
@Composable
fun settingsNavAnimated(enabled: Boolean): Boolean = enabled && adminMotionOn()

/**
 * Gives [enabled] to the settings menus and to the admin kit below, so the settings' own
 * animations and the kit's (rows rising in, chevrons) follow the one setting.
 */
@Composable
fun ProvideSettingsMotion(enabled: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSettingsNavAnimated provides enabled,
        LocalAdminMotion provides enabled,
        content = content,
    )
}

/**
 * The children of a category: they open and close like every other block of the admin pages
 * (the kit's barEnter / barExit), from the top. Nothing runs once it has settled. [animated]
 * follows the "page animations" setting.
 */
@Composable
fun SettingsExpand(
    visible: Boolean,
    animated: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val on = animated && adminMotionOn()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (on) {
            expandVertically(spring(dampingRatio = 0.9f, stiffness = 500f), expandFrom = Alignment.Top) + fadeIn(tween(180))
        } else {
            EnterTransition.None
        },
        exit = if (on) {
            shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 500f), shrinkTowards = Alignment.Top) + fadeOut(tween(140))
        } else {
            ExitTransition.None
        },
    ) {
        Column(content = content)
    }
}

/**
 * Degrees of the chevron of a category: 0 closed, [openDegrees] open. The same turn as every
 * other arrow of the admin pages (adminChevronRotation), on the settings' own switch.
 */
@Composable
fun settingsChevronRotation(expanded: Boolean, animated: Boolean, openDegrees: Float = 90f): Float {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) openDegrees else 0f,
        animationSpec = if (animated && adminMotionOn()) tween(200, easing = AdminEasing) else snap(),
        label = "settingsChevron",
    )
    return rotation
}
