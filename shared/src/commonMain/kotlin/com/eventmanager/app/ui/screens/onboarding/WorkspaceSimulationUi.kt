package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.onboarding_workspace_sim_banner
import com.eventmanager.app.resources.onboarding_workspace_sim_domains
import com.eventmanager.app.resources.onboarding_workspace_sim_label
import com.eventmanager.app.resources.onboarding_workspace_sim_unreadable
import org.jetbrains.compose.resources.stringResource

private val SimulationShape = RoundedCornerShape(12.dp)

/** « Workspace fictif »: a small tag next to a title, in the tertiary colours no real state uses. */
@Composable
internal fun WorkspaceSimulationTag(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(scheme.tertiaryContainer).padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Science, contentDescription = null, tint = scheme.onTertiaryContainer, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            stringResource(Res.string.onboarding_workspace_sim_label),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onTertiaryContainer,
        )
    }
}

/**
 * The band that says the simulated Workspace acts here: what it means, and its domain (taken from the scenario,
 * never from the organisation's settings). [domains] empty: the scenario file cannot be read. [note]: one more line.
 */
@Composable
internal fun WorkspaceSimulationBanner(domains: List<String>, modifier: Modifier = Modifier, note: String? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(SimulationShape).background(scheme.tertiaryContainer.copy(alpha = 0.55f))
            .border(1.dp, scheme.tertiary.copy(alpha = 0.45f), SimulationShape)
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Outlined.Science, contentDescription = null, tint = scheme.tertiary, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                stringResource(Res.string.onboarding_workspace_sim_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = scheme.onTertiaryContainer,
            )
            Text(
                if (domains.isEmpty()) {
                    stringResource(Res.string.onboarding_workspace_sim_unreadable)
                } else {
                    stringResource(Res.string.onboarding_workspace_sim_banner)
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurface,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (domains.isNotEmpty()) {
                Text(
                    stringResource(Res.string.onboarding_workspace_sim_domains, domains.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (note != null) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
