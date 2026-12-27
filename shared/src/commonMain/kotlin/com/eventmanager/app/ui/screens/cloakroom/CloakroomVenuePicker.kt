package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cloakroom_choose_venue
import com.eventmanager.app.resources.cloakroom_no_venue
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.adminFieldColor
import org.jetbrains.compose.resources.stringResource

/**
 * Full screen choice of the venue whose cards this device checks. [selected] is marked as the
 * current choice. With [showOrg] every row also names its organisation through [orgLabel].
 */
@Composable
fun CloakroomVenuePickerScreen(
    options: List<CloakroomVenueRef>,
    selected: CloakroomVenueRef?,
    showOrg: Boolean,
    onPick: (CloakroomVenueRef) -> Unit,
    onBack: () -> Unit,
    orgLabel: (String) -> String = { it },
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val phone = maxWidth < CloakroomPhoneMaxWidth
        Column(Modifier.fillMaxSize()) {
            CloakroomPageHeader(title = stringResource(Res.string.cloakroom_choose_venue), onBack = onBack, phone = phone)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = if (phone) 8.dp else 24.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (options.isEmpty()) {
                    GlassCard(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                        Text(
                            stringResource(Res.string.cloakroom_no_venue),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                } else {
                    GlassCard(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(if (phone) 8.dp else 10.dp).selectableGroup(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            options.forEach { option ->
                                CloakroomVenueOption(
                                    option = option,
                                    isSelected = option == selected,
                                    orgName = if (showOrg && option.orgId.isNotBlank()) orgLabel(option.orgId) else null,
                                    onClick = { onPick(option) },
                                    phone = phone,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloakroomVenueOption(
    option: CloakroomVenueRef,
    isSelected: Boolean,
    orgName: String?,
    onClick: () -> Unit,
    phone: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = AdminShapes.row,
        color = if (isSelected) scheme.primary.copy(alpha = 0.16f) else adminFieldColor(),
        contentColor = scheme.onSurface,
        border = BorderStroke(1.dp, if (isSelected) scheme.primary else scheme.primary.copy(alpha = 0f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(AdminShapes.row)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.heightIn(min = if (phone) 68.dp else 76.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(shape = AdminShapes.tile, color = scheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Place, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    option.venueName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (orgName != null) {
                    Text(
                        orgName,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isSelected) {
                Surface(shape = CircleShape, color = scheme.primary, modifier = Modifier.size(24.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                Box(Modifier.size(24.dp).border(2.dp, scheme.outline, CircleShape))
            }
        }
    }
}
