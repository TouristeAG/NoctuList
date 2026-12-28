package com.eventmanager.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.ui.components.admin.AdminSurfaceAlpha
import com.eventmanager.app.ui.components.admin.LocalInAdminPhoneHeader
import org.jetbrains.compose.resources.stringResource

/**
 * The one page header of the app: plain back arrow at the far left, title next to it, actions at
 * the end (space actions, keep-awake, sync pill, settings gear last). [compact] is the phone
 * size, [large] the PhotoBooth size (bigger touch targets, same placement), [band] paints the
 * near opaque strip of admin phone pages, [contentColor] is for dark scenes.
 */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    compact: Boolean = defaultCompactHeader(),
    large: Boolean = false,
    band: Boolean = false,
    contentColor: Color = Color.Unspecified,
    backDescription: String? = null,
    titleTrailing: (@Composable RowScope.() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    below: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (contentColor.isSpecified) contentColor else scheme.onSurface
    val body: @Composable () -> Unit = {
        CompositionLocalProvider(LocalContentColor provides ink) {
            Column(
                Modifier.padding(
                    start = if (onBack != null) 4.dp else if (compact) 16.dp else 24.dp,
                    end = 8.dp,
                    top = 10.dp,
                    bottom = if (compact) 12.dp else 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = if (large) 56.dp else 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) PageBackButton(onBack, large = large, tint = ink, description = backDescription)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PageTitleText(title, compact = compact, color = ink, modifier = Modifier.weight(1f, fill = false))
                            titleTrailing?.invoke(this)
                        }
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (contentColor.isSpecified) contentColor.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (actions != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), content = actions)
                }
                if (below != null) {
                    CompositionLocalProvider(LocalInAdminPhoneHeader provides true) {
                        Column(
                            Modifier.padding(start = if (onBack != null) 12.dp else 0.dp, end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            content = below,
                        )
                    }
                }
            }
        }
    }
    if (band) {
        Surface(color = scheme.surface.copy(alpha = AdminSurfaceAlpha), contentColor = ink, modifier = modifier.fillMaxWidth()) { body() }
    } else {
        Column(modifier.fillMaxWidth()) { body() }
    }
}

/** Phone size unless the app runs on a computer or a tablet (a short desktop window stays wide). */
@Composable
fun defaultCompactHeader(): Boolean =
    !(com.eventmanager.app.platform.LocalPlatformContext.current.isDesktop || com.eventmanager.app.ui.utils.isTablet())

/** Title of a page: headlineMedium on wide screens, titleLarge on phones. */
@Composable
fun PageTitleText(text: String, compact: Boolean, modifier: Modifier = Modifier, color: Color = Color.Unspecified, maxLines: Int = 1) {
    Text(
        text,
        style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
        color = if (color.isSpecified) color else MaterialTheme.colorScheme.onSurface,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { heading() },
    )
}

/** Colour of the back arrow when the caller gives none. */
@Composable
internal fun pageBackTint(tint: Color): Color = if (tint.isSpecified) tint else MaterialTheme.colorScheme.onSurface

/** The plain back arrow, no background. */
@Composable
fun PageBackButton(
    onClick: () -> Unit,
    large: Boolean = false,
    tint: Color = Color.Unspecified,
    description: String? = null,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onClick, modifier = modifier.size(if (large) 56.dp else 48.dp)) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = description ?: stringResource(Res.string.back),
            tint = pageBackTint(tint),
        )
    }
}
