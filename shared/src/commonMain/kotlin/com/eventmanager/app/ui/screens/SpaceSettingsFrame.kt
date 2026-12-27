package com.eventmanager.app.ui.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.settings_nav_title
import com.eventmanager.app.ui.screens.cloakroom.CloakroomPageHeader
import com.eventmanager.app.ui.screens.cloakroom.CloakroomPhoneMaxWidth
import org.jetbrains.compose.resources.stringResource

/**
 * The settings of a space (Billetterie, POS, Vestiaire, PhotoBooth): the page header of the new
 * screens, a round back button and the title, over the background the space draws behind it.
 */
@Composable
internal fun SpaceSettingsFrame(
    onBack: () -> Unit,
    content: @Composable ColumnScope.(Modifier) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val phone = maxWidth < CloakroomPhoneMaxWidth
        Column(Modifier.fillMaxSize()) {
            CloakroomPageHeader(title = stringResource(Res.string.settings_nav_title), onBack = onBack, phone = phone)
            content(Modifier.weight(1f))
        }
    }
}
