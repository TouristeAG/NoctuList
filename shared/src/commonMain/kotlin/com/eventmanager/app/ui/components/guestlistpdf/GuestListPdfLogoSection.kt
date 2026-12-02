package com.eventmanager.app.ui.components.guestlistpdf

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.guestlist.GuestListPartnerLogoStore
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.association_logo_title
import com.eventmanager.app.resources.guest_list_pdf_choose_image
import com.eventmanager.app.resources.guest_list_pdf_image_save_failed
import com.eventmanager.app.resources.guest_list_pdf_image_unreadable
import com.eventmanager.app.resources.guest_list_pdf_partner_logo
import com.eventmanager.app.resources.guest_list_pdf_remove_image
import com.eventmanager.app.resources.guest_list_pdf_replace_image
import com.eventmanager.app.ui.components.rememberProfilePhotoPicker
import com.eventmanager.app.ui.components.settings.certificate.resizeSignatureToPng
import com.eventmanager.app.utils.guestlistpdf.readPdfImageSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

/** Largest side of a stored second logo, in pixels. */
private const val PARTNER_LOGO_MAX_SIDE = 1024

/**
 * Association logo switch (only when the association has a readable logo) and the second logo:
 * a switch, then choose, replace or remove the image. The image is saved on this device.
 * Turning the switch off keeps the image.
 */
@Composable
fun GuestListPdfLogoSection(
    hasAssociationLogo: Boolean,
    showLogo: Boolean,
    onShowLogoChange: (Boolean) -> Unit,
    showPartnerLogo: Boolean,
    onShowPartnerLogoChange: (Boolean) -> Unit,
    partnerLogoPng: ByteArray?,
    /** The new PNG once saved, or null once removed. */
    onPartnerLogoChange: (ByteArray?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var unreadable by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val pick = rememberProfilePhotoPicker { bytes ->
        scope.launch {
            val png = withContext(Dispatchers.Default) {
                resizeSignatureToPng(bytes, PARTNER_LOGO_MAX_SIDE, PARTNER_LOGO_MAX_SIDE)
                    ?.takeIf { readPdfImageSize(it) != null }
            }
            unreadable = png == null
            saveFailed = false
            if (png == null) return@launch
            if (!withContext(Dispatchers.IO) { GuestListPartnerLogoStore.save(png) }) {
                saveFailed = true
                return@launch
            }
            onPartnerLogoChange(png)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (hasAssociationLogo) {
            LogoSwitchRow(stringResource(Res.string.association_logo_title), showLogo, onShowLogoChange)
        }
        LogoSwitchRow(stringResource(Res.string.guest_list_pdf_partner_logo), showPartnerLogo, onShowPartnerLogoChange)
        if (showPartnerLogo) {
            val preview = remember(partnerLogoPng) { partnerLogoPng?.let(::decodePreview) }
            if (preview != null) {
                Image(
                    bitmap = preview,
                    contentDescription = stringResource(Res.string.guest_list_pdf_partner_logo),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(48.dp).widthIn(max = 160.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (partnerLogoPng == null) {
                    OutlinedButton(onClick = pick) { Text(stringResource(Res.string.guest_list_pdf_choose_image)) }
                } else {
                    OutlinedButton(onClick = pick) { Text(stringResource(Res.string.guest_list_pdf_replace_image)) }
                    TextButton(onClick = {
                        unreadable = false
                        saveFailed = false
                        scope.launch {
                            withContext(Dispatchers.IO) { GuestListPartnerLogoStore.clear() }
                            onPartnerLogoChange(null)
                        }
                    }) { Text(stringResource(Res.string.guest_list_pdf_remove_image)) }
                }
            }
            val error = when {
                unreadable -> Res.string.guest_list_pdf_image_unreadable
                saveFailed -> Res.string.guest_list_pdf_image_save_failed
                else -> null
            }
            if (error != null) {
                Text(
                    stringResource(error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun LogoSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalResourceApi::class)
private fun decodePreview(png: ByteArray): ImageBitmap? = try {
    png.decodeToImageBitmap()
} catch (_: Throwable) {
    null
}
