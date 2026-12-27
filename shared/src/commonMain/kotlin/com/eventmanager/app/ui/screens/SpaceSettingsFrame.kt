package com.eventmanager.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.settings_nav_title
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.screens.cloakroom.CloakroomPageHeader
import com.eventmanager.app.ui.screens.cloakroom.CloakroomPhoneMaxWidth
import com.eventmanager.app.data.sync.settingsManagerFor
import org.jetbrains.compose.resources.stringResource

/**
 * The settings of a space (Billetterie, POS, Vestiaire, PhotoBooth): the page header of the new
 * screens, a round back button and the title, over the space's own background. [drawBackground]
 * draws the surface and the admin background for a space that has nothing behind its settings.
 */
@Composable
internal fun SpaceSettingsFrame(
    onBack: () -> Unit,
    drawBackground: Boolean = false,
    content: @Composable ColumnScope.(Modifier) -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(if (drawBackground) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier),
    ) {
        if (drawBackground) {
            val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
            val style = remember(settingsManager) { settingsManager.getBackgroundAnimationStyle() }
            val opacity = remember(settingsManager) { settingsManager.getBackgroundAnimationOpacity() }
            AppBackgroundAnimation(style = style, opacity = opacity, settingsManager = settingsManager, isDesktop = platformContext.isDesktop)
        }
        val phone = maxWidth < CloakroomPhoneMaxWidth
        Column(Modifier.fillMaxSize()) {
            CloakroomPageHeader(title = stringResource(Res.string.settings_nav_title), onBack = onBack, phone = phone)
            content(Modifier.weight(1f))
        }
    }
}
