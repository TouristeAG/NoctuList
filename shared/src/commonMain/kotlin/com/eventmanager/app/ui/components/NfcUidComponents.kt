package com.eventmanager.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.createCardReaderService
import com.eventmanager.app.platform.isDesktop
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.data.nfc.NfcUid
import com.eventmanager.app.ui.platform.NfcUidListenerEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminToneIcon
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import androidx.compose.foundation.layout.padding

@Composable
fun NfcUidInfoRow(uid: String, isPhone: Boolean, modifier: Modifier = Modifier) {
    if (uid.isBlank()) return
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Default.Nfc, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(
                text = stringResource(Res.string.nfc_uid_label),
                style = if (isPhone) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = uid,
                style = if (isPhone) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun NfcUidCaptureContent(
    platformContext: PlatformContext,
    manualUid: String,
    onManualUidChange: (String) -> Unit,
    onConfirmUid: (String) -> Unit,
    onCancel: (() -> Unit)? = null,
    statusMessage: String? = null,
    onStatusMessageChange: ((String?) -> Unit)? = null,
    /**
     * When set, each UID read by the listener goes straight here instead of into the manual
     * field, and the component never stays in its "card detected" state, so every scan fires,
     * the same card included. Null keeps the default behaviour (the scan fills the field).
     */
    onScanned: ((String) -> Unit)? = null,
    /** Forwarded to [NfcUidListenerEffect]: one extra attempt at the full UID on desktop. */
    preferFullUid: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val currentOnScanned by rememberUpdatedState(onScanned)
    var scannedUid by remember { mutableStateOf<String?>(null) }
    var scanStatus by remember { mutableStateOf<String?>(null) }
    val readFailedMsg = stringResource(Res.string.nfc_uid_read_failed)
    val cardReader = remember(platformContext) { createCardReaderService(platformContext) }
    var externalReaderConnected by remember { mutableStateOf(cardReader.isReaderConnected()) }

    LaunchedEffect(platformContext) {
        while (true) {
            externalReaderConnected = withContext(Dispatchers.IO) {
                cardReader.refreshConnectionState()
                cardReader.isReaderConnected()
            }
            delay(800)
        }
    }

    LaunchedEffect(scannedUid) {
        scannedUid?.let { uid -> onManualUidChange(uid.uppercase()) }
    }

    NfcUidListenerEffect(
        platformContext = platformContext,
        enabled = true,
        onUidRead = { uid ->
            val scanned = currentOnScanned
            if (scanned != null) {
                scanned(uid)
            } else {
                scannedUid = uid
                onStatusMessageChange?.invoke(null)
            }
        },
        onScanStatus = { scanStatus = it },
        preferFullUid = preferFullUid,
    )

    val scanHint = when {
        scannedUid != null -> stringResource(Res.string.nfc_card_detected)
        !scanStatus.isNullOrBlank() -> scanStatus!!
        externalReaderConnected -> stringResource(Res.string.usb_reader_waiting_card)
        else -> stringResource(Res.string.scan_nfc_card_title)
    }
    val scanSubHint = when {
        scannedUid != null -> null
        externalReaderConnected -> null
        platformContext.isDesktop -> null
        else -> stringResource(Res.string.place_nfc_card_on_phone)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AdminToneIcon(Icons.Default.Nfc, AdminTone.Primary, size = 52.dp)
        Text(
            text = stringResource(Res.string.add_nfc_card_uid_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        if (externalReaderConnected || scannedUid != null || !scanStatus.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (scannedUid == null && externalReaderConnected) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                Text(
                    text = scanHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (scannedUid != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    fontWeight = if (scannedUid != null) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
        scanSubHint?.let { hint ->
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = stringResource(Res.string.enter_nfc_uid_title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        OutlinedTextField(
            value = manualUid,
            onValueChange = { onManualUidChange(it.uppercase()) },
            label = { Text(stringResource(Res.string.nfc_uid_label)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = AdminFieldShape,
            colors = adminTextFieldColors(),
        )
        statusMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            onCancel?.let { cancel ->
                AdminDialogButton(
                    text = stringResource(Res.string.cancel),
                    onClick = cancel,
                    kind = AdminButtonKind.Secondary,
                )
            }
            AdminDialogButton(
                text = stringResource(Res.string.confirm),
                onClick = {
                    val uid = NfcUid.normalize(manualUid)
                    if (uid.isBlank()) {
                        onStatusMessageChange?.invoke(readFailedMsg)
                    } else {
                        onConfirmUid(uid)
                    }
                },
                kind = AdminButtonKind.Primary,
            )
        }
    }
}

@Composable
fun AddNfcUidDialog(
    platformContext: PlatformContext,
    onDismiss: () -> Unit,
    onConfirmUid: (String) -> Unit
) {
    var manualUid by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    AdminDialog(
        onDismissRequest = onDismiss,
        showClose = false,
        maxWidth = 420.dp,
    ) {
        NfcUidCaptureContent(
            platformContext = platformContext,
            manualUid = manualUid,
            onManualUidChange = { manualUid = it },
            onConfirmUid = { uid -> close { onConfirmUid(uid) } },
            onCancel = { close() },
            statusMessage = statusMessage,
            onStatusMessageChange = { statusMessage = it },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
