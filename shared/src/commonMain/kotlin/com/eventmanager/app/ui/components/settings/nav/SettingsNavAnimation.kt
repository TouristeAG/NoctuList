package com.eventmanager.app.ui.components.settings.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

const val SETTINGS_EXPAND_MS = 160
const val SETTINGS_PAGE_MS = 180
const val SETTINGS_SCROLL_MS = 220

/**
 * The children of a category. Only this block is animated, and nothing runs once it has settled.
 * [animated] follows the "page animations" setting.
 */
@Composable
fun SettingsExpand(
    visible: Boolean,
    animated: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (animated) {
            expandVertically(tween(SETTINGS_EXPAND_MS), expandFrom = Alignment.Top) + fadeIn(tween(SETTINGS_EXPAND_MS))
        } else {
            EnterTransition.None
        },
        exit = if (animated) {
            shrinkVertically(tween(SETTINGS_EXPAND_MS), shrinkTowards = Alignment.Top) + fadeOut(tween(SETTINGS_EXPAND_MS))
        } else {
            ExitTransition.None
        },
    ) {
        Column(content = content)
    }
}

/** Degrees of the chevron of a category: 0 closed, 90 open. */
@Composable
fun settingsChevronRotation(expanded: Boolean, animated: Boolean): Float {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = if (animated) tween(SETTINGS_EXPAND_MS) else snap(),
        label = "settingsChevron",
    )
    return rotation
}
