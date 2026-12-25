package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.billetterie_auto_return_description
import com.eventmanager.app.resources.billetterie_auto_return_never
import com.eventmanager.app.resources.billetterie_auto_return_seconds
import com.eventmanager.app.resources.billetterie_auto_return_title
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import org.jetbrains.compose.resources.stringResource

/** "Retour automatique au scanner": never, or after 3, 4 or 6 seconds. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BilleterieAutoReturnSetting(settingsManager: SettingsManager, modifier: Modifier = Modifier) {
    var seconds by remember { mutableStateOf(settingsManager.getBilleterieAutoReturnSeconds()) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text(stringResource(Res.string.billetterie_auto_return_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(Res.string.billetterie_auto_return_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsManager.BILLETERIE_AUTO_RETURN_CHOICES.forEach { choice ->
                AdminFilterPill(
                    label = if (choice == 0) stringResource(Res.string.billetterie_auto_return_never)
                    else stringResource(Res.string.billetterie_auto_return_seconds, choice),
                    selected = seconds == choice,
                    onClick = {
                        seconds = choice
                        settingsManager.setBilleterieAutoReturnSeconds(choice)
                    },
                )
            }
        }
    }
}
