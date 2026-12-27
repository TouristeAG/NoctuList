package com.eventmanager.app.ui.components.personform

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.add_profile_photo
import com.eventmanager.app.resources.change_profile_photo
import com.eventmanager.app.resources.remove_profile_photo
import com.eventmanager.app.ui.components.ProfilePhotoAvatar
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.AdminHoverScale
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.rememberProfilePhotoPicker
import org.jetbrains.compose.resources.stringResource

/*
 * Pieces shared by the windows that add and edit a person (guests, volunteers): a label above
 * each field, two fields per row on wide windows, ticked chips and the photo column.
 */

/** From this width the body puts two fields per row and the photo in its own column. */
internal val WideBody = 640.dp

@Composable
internal fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Two fields side by side on a wide window, one under the other on a phone. */
@Composable
internal fun TwoFields(wide: Boolean, content: @Composable (Modifier) -> Unit) {
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) { content(Modifier.weight(1f)) }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) { content(Modifier.fillMaxWidth()) }
    }
}

/** A field with its label above it. [error] wins over [hint] under the field. */
@Composable
internal fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    hint: String? = null,
    error: String? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        val under = error ?: hint
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            placeholder = if (placeholder != null) ({ Text(placeholder) }) else null,
            supportingText = if (under != null) ({ Text(under) }) else null,
            isError = error != null,
            singleLine = singleLine,
            minLines = minLines,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = AdminFieldShape,
            colors = adminTextFieldColors(),
        )
    }
}

/** A chip that is ticked or not, with a check mark when ticked. */
@Composable
internal fun CheckChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    role: Role = Role.Checkbox,
) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) scheme.primaryContainer else adminFieldColor(), adminTween(180), label = "checkChipBg")
    val border by animateColorAsState(if (selected) scheme.primary else adminBorderColor(), adminTween(180), label = "checkChipBorder")
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = AdminShapes.pill,
        color = bg,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .adminPress(interaction, hoverScale = AdminHoverScale)
            .clip(AdminShapes.pill)
            .toggleable(
                value = selected,
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = role,
                onValueChange = { onClick() },
            ),
    ) {
        Row(
            Modifier.height(if (compact) 34.dp else 40.dp).padding(start = if (selected) 10.dp else 14.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(selected) {
                Row {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
            }
            Text(
                label,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** The avatar with a camera badge, and the buttons to add, change or remove the photo. */
@Composable
internal fun PhotoPicker(
    name: String,
    photoUrl: String,
    photoPath: String,
    pending: ByteArray?,
    hasStored: Boolean,
    onPicked: (ByteArray) -> Unit,
    onRemove: () -> Unit,
    size: Dp,
) {
    val scheme = MaterialTheme.colorScheme
    val pick = rememberProfilePhotoPicker(onPicked)
    val hasPhoto = pending != null || hasStored
    val pickLabel = stringResource(if (hasPhoto) Res.string.change_profile_photo else Res.string.add_profile_photo)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box {
            ProfilePhotoAvatar(
                name = name,
                photoUrl = photoUrl,
                photoPath = photoPath,
                pendingBytes = pending,
                size = size,
                onClick = pick,
            )
            Surface(
                onClick = pick,
                shape = CircleShape,
                color = scheme.primary,
                contentColor = scheme.onPrimary,
                border = BorderStroke(3.dp, scheme.surface),
                modifier = Modifier.align(Alignment.BottomEnd).size(if (size > 100.dp) 40.dp else 34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = pickLabel, modifier = Modifier.size(18.dp))
                }
            }
        }
        AdminDialogButton(text = pickLabel, onClick = pick, kind = AdminButtonKind.Text)
        if (hasPhoto) {
            AdminDialogButton(text = stringResource(Res.string.remove_profile_photo), onClick = onRemove, kind = AdminButtonKind.Text)
        }
    }
}

/** The photo column on the left of a wide window, above the fields on a narrow one. */
@Composable
internal fun PhotoAndFields(
    wide: Boolean,
    photo: (@Composable (Dp) -> Unit)?,
    fields: @Composable (Modifier) -> Unit,
) {
    if (wide && photo != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Box(Modifier.width(180.dp).padding(top = 6.dp), contentAlignment = Alignment.TopCenter) { photo(132.dp) }
            fields(Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (photo != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { photo(96.dp) }
            fields(Modifier.fillMaxWidth())
        }
    }
}
