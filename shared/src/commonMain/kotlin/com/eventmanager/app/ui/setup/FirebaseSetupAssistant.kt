package com.eventmanager.app.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.AdminToneIcon
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.isDarkScheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.setup_close
import com.eventmanager.app.resources.setup_phone_note
import com.eventmanager.app.resources.setup_progress
import com.eventmanager.app.resources.setup_tab_automatic
import com.eventmanager.app.resources.setup_tab_manual
import com.eventmanager.app.resources.setup_title
import com.eventmanager.app.setup.SetupStepId
import com.eventmanager.app.setup.StepState
import com.eventmanager.app.setup.createSetupAutomation
import org.jetbrains.compose.resources.stringResource

/**
 * The Firebase setup page: an Automatic tab (desktop only) where the app runs each step, and a
 * Manual tab with the same steps written out. Replaces the old Firebase guide everywhere.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FirebaseSetupAssistant(onDismiss: () -> Unit, projectId: String = "") {
    val platform = LocalPlatformContext.current
    val automation = remember { createSetupAutomation(platform, SettingsManager(platform)) }
    var tab by remember { mutableStateOf(if (automation.available) 0 else 1) }
    var manualTarget by remember { mutableStateOf<SetupStepId?>(null) }
    val states by automation.states.collectAsState()
    val progress by automation.progress.collectAsState()
    val counted = requiredSteps + optionalSteps.filter { it in progress.extras }
    val doneCount = counted.count { states[it] == StepState.Done }
    val autoList = rememberLazyListState()
    // Closing the page in any way (button, Esc, click outside) stops running commands.
    DisposableEffect(automation) { onDispose { automation.close() } }

    val scheme = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth(0.95f).fillMaxHeight(0.92f),
            shape = AdminShapes.panel,
            color = scheme.surfaceContainerLow,
            contentColor = scheme.onSurface,
            shadowElevation = 16.dp,
            border = if (isDarkScheme()) BorderStroke(1.dp, adminBorderColor()) else null,
        ) {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AdminToneIcon(Icons.Default.CloudSync, AdminTone.Primary, size = 44.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(Res.string.setup_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (automation.available) stringResource(Res.string.setup_progress, doneCount, counted.size)
                            else stringResource(Res.string.setup_phone_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.setup_close))
                    }
                }
                if (automation.available) {
                    val fraction by animateFloatAsState(
                        if (counted.isEmpty()) 0f else doneCount.toFloat() / counted.size,
                        tween(300),
                        label = "setupProgress",
                    )
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(AdminShapes.pill),
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        drawStopIndicator = {},
                    )
                    // The same two-part switch as everywhere else in the app.
                    val tabs = listOf(
                        stringResource(Res.string.setup_tab_automatic),
                        stringResource(Res.string.setup_tab_manual),
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.widthIn(max = 360.dp).fillMaxWidth()) {
                        tabs.forEachIndexed { index, label ->
                            SegmentedButton(
                                selected = tab == index,
                                onClick = { tab = index },
                                shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                                icon = {},
                                modifier = Modifier.height(40.dp),
                            ) {
                                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                            }
                        }
                    }
                }
                if (tab == 0 && automation.available) {
                    AutomaticTab(
                        automation = automation,
                        projectId = projectId,
                        listState = autoList,
                        onShowManual = { manualTarget = it; tab = 1 },
                    )
                } else {
                    ManualTab(projectId = progress.projectId.ifBlank { projectId }, scrollTo = manualTarget)
                }
            }
        }
    }
}
