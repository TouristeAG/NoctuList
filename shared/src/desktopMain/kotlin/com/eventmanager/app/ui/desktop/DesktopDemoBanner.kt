package com.eventmanager.app.ui.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.platform.DesktopDemoMode
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.setup_demo_banner
import com.eventmanager.app.resources.setup_demo_quit
import com.eventmanager.app.resources.setup_demo_quit_body
import com.eventmanager.app.resources.setup_demo_quit_title
import org.jetbrains.compose.resources.stringResource

/** A small pill at the bottom of the window while the demo runs, with the way out. */
@Composable
fun BoxScope.DesktopDemoBanner() {
    if (!DesktopDemoMode.active) return
    var confirm by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
        shape = AdminShapes.pill,
        color = adminCardColor(),
        border = BorderStroke(1.dp, adminBorderColor()),
        shadowElevation = 4.dp,
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Science, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
            Text(
                stringResource(Res.string.setup_demo_banner),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = { confirm = true }) {
                Text(stringResource(Res.string.setup_demo_quit), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    if (confirm) {
        AdminConfirmDialog(
            title = stringResource(Res.string.setup_demo_quit_title),
            message = stringResource(Res.string.setup_demo_quit_body),
            confirmLabel = stringResource(Res.string.setup_demo_quit),
            onConfirm = { DesktopDemoMode.quit() },
            onDismiss = { confirm = false },
        )
    }
}
