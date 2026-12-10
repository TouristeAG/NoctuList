package com.eventmanager.app.ui.components

import com.eventmanager.app.ui.utils.rankStringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.orion_mandate_outside_hint_off
import com.eventmanager.app.resources.orion_mandate_outside_hint_on
import com.eventmanager.app.resources.orion_mandate_outside_label
import org.jetbrains.compose.resources.stringResource

/**
 * Asked for a meeting shift of a volunteer whose Orion mandate is running: on means the meeting is
 * not one of the mandate's duties and is rewarded like any other meeting.
 */
@Composable
fun OrionMandateToggleRow(
    outsideMandate: Boolean,
    onOutsideMandateChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rankStringResource(Res.string.orion_mandate_outside_label),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = rankStringResource(
                    if (outsideMandate) Res.string.orion_mandate_outside_hint_on
                    else Res.string.orion_mandate_outside_hint_off
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = outsideMandate, onCheckedChange = onOutsideMandateChange)
    }
}
