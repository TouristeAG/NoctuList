package com.eventmanager.app.ui.screens.cloakroom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.close
import com.eventmanager.app.ui.components.DialogFractionSizer
import com.eventmanager.app.ui.components.FractionalDialogProfile
import com.eventmanager.app.ui.components.phoneFractionDialogProperties
import com.eventmanager.app.ui.utils.isTablet
import org.jetbrains.compose.resources.stringResource

/**
 * The card dialog of the cloakroom, laid out like the announcement dialog: a bold title with a
 * close button, the scrolling [content] between two dividers, then Cancel and the main action.
 * Without [confirmLabel] there is no bottom row and [content] brings its own actions.
 */
@Composable
fun CloakroomDialogShell(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    confirmLabel: String? = null,
    onConfirm: () -> Unit = {},
    confirmEnabled: Boolean = true,
    confirmIcon: ImageVector? = null,
    destructive: Boolean = false,
    dismissLabel: String = stringResource(Res.string.cancel),
    desktopMaxWidth: Dp = 480.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = phoneFractionDialogProperties(dismissOnClickOutside = false),
    ) {
        DialogFractionSizer(
            profile = FractionalDialogProfile.Card,
            desktopMaxWidth = desktopMaxWidth,
        ) { maxDialogWidth, maxDialogHeight ->
            CloakroomDialogCard(
                title = title,
                onDismiss = onDismiss,
                subtitle = subtitle,
                confirmLabel = confirmLabel,
                onConfirm = onConfirm,
                confirmEnabled = confirmEnabled,
                confirmIcon = confirmIcon,
                destructive = destructive,
                dismissLabel = dismissLabel,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxDialogWidth)
                    .heightIn(max = maxDialogHeight.coerceAtMost(680.dp))
                    .padding(16.dp),
                content = content,
            )
        }
    }
}

/** The card of [CloakroomDialogShell] without its window, so it can also be laid out on a page. */
@Composable
internal fun CloakroomDialogCard(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    confirmLabel: String? = null,
    onConfirm: () -> Unit = {},
    confirmEnabled: Boolean = true,
    confirmIcon: ImageVector? = null,
    destructive: Boolean = false,
    dismissLabel: String = stringResource(Res.string.cancel),
    content: @Composable ColumnScope.() -> Unit,
) {
    val compactLayout = !isTablet()
    val contentPadding = if (compactLayout) 16.dp else 20.dp
    Card(modifier = modifier, shape = RoundedCornerShape(20.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )

            if (confirmLabel != null) {
                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text(dismissLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        modifier = Modifier.weight(1.4f),
                        shape = RoundedCornerShape(12.dp),
                        colors = if (destructive) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        contentPadding = PaddingValues(
                            horizontal = if (compactLayout) 10.dp else 16.dp,
                            vertical = 10.dp,
                        ),
                    ) {
                        if (confirmIcon != null) {
                            Icon(confirmIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(confirmLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** A question with Cancel and one action, in the same card as the other cloakroom dialogs. */
@Composable
fun CloakroomConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmIcon: ImageVector? = null,
    destructive: Boolean = false,
    dismissLabel: String = stringResource(Res.string.cancel),
) {
    CloakroomDialogShell(
        title = title,
        onDismiss = onDismiss,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        confirmIcon = confirmIcon,
        destructive = destructive,
        dismissLabel = dismissLabel,
        desktopMaxWidth = 420.dp,
    ) {
        Text(message, style = MaterialTheme.typography.bodyLarge)
    }
}
