package com.eventmanager.app.ui.components

import com.eventmanager.app.data.models.RankNames
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.sync.DateFormatUtils
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.platform.showPlatformToast
import com.eventmanager.app.ui.util.shiftTimeLabelIfRelevant
import com.eventmanager.app.ui.utils.getVenueDisplayString
import com.eventmanager.app.utils.QRCodeUtils
import com.eventmanager.app.email.PortalAccountBlock
import com.eventmanager.app.email.QrEmailProfile
import com.eventmanager.app.email.QrEmailRecipientCode
import com.eventmanager.app.email.SiteMailRelay
import com.eventmanager.app.email.SiteMailResult
import com.eventmanager.app.data.sync.DesktopQrEmailService
import com.eventmanager.app.data.sync.DesktopQrEmailTemplateStrings
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import java.text.SimpleDateFormat
import java.util.*
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminChoiceTile
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.AdminSuccess
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.fadeThrough
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue

typealias DesktopQrEmailProfile = QrEmailProfile

@Composable
fun DesktopSectionCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
fun DesktopDetailField(label: String, value: String, modifier: Modifier = Modifier) {
    if (value.isBlank()) return
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun DesktopInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End
        )
    }
}

@Composable
fun DesktopNanoIdRow(label: String, value: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp)
            )
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(value))
                    copied = true
                    scope.launch {
                        kotlinx.coroutines.delay(2000)
                        copied = false
                    }
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun desktopGenderLabel(gender: Gender?): String = when (gender) {
    Gender.FEMALE -> stringResource(Res.string.female)
    Gender.MALE -> stringResource(Res.string.male)
    Gender.NON_BINARY -> stringResource(Res.string.non_binary)
    Gender.OTHER -> stringResource(Res.string.other)
    Gender.PREFER_NOT_TO_DISCLOSE -> stringResource(Res.string.prefer_not_to_disclose)
    null -> stringResource(Res.string.not_specified)
}

@Composable
fun desktopRankDisplayName(rank: VolunteerRank?): String = when (rank) {
    VolunteerRank.SPECIAL -> RankNames.display(rank, "✨SPECIAL✨")
    else -> RankNames.customOrNull(rank) ?: rank?.name ?: stringResource(Res.string.no_rank)
}

fun desktopCalculateAge(dateOfBirth: String): Int? {
    if (dateOfBirth.isBlank()) return null
    return runCatching {
        val birthDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateOfBirth) ?: return null
        val today = Calendar.getInstance()
        val birth = Calendar.getInstance().apply { time = birthDate }
        var age = today.get(Calendar.YEAR) - birth.get(Calendar.YEAR)
        if (today.get(Calendar.DAY_OF_YEAR) < birth.get(Calendar.DAY_OF_YEAR)) age--
        age
    }.getOrNull()
}

fun desktopFormatBirthday(dateOfBirth: String, platformContext: PlatformContext): String {
    if (dateOfBirth.isBlank()) return ""
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateOfBirth) ?: return dateOfBirth
        DateFormatUtils.formatDate(parsed.time, platformContext)
    }.getOrElse { dateOfBirth }
}

@Composable
fun DesktopShiftHistorySection(
    jobs: List<Job>,
    venues: List<VenueEntity>,
    jobTypeConfigs: List<JobTypeConfig>,
    platformContext: PlatformContext
) {
    val sorted = remember(jobs) { jobs.sortedByDescending { it.date } }
    DesktopSectionCard(
        title = stringResource(Res.string.shift_history, sorted.size),
        icon = Icons.Default.Work
    ) {
        if (sorted.isEmpty()) {
            Text(
                stringResource(Res.string.no_shifts_recorded),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
            )
        } else {
            sorted.take(10).forEach { job ->
                val shiftTime = shiftTimeLabelIfRelevant(job, jobTypeConfigs)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(job.jobTypeName, fontWeight = FontWeight.Medium)
                            Text(
                                DateFormatUtils.formatDate(job.date, platformContext),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                getVenueDisplayString(job.venueName, venues),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            shiftTime?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (job.notes.isNotBlank()) {
                            Text(
                                job.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                            )
                        }
                    }
                }
            }
            if (sorted.size > 10) {
                Text(
                    stringResource(Res.string.more_shifts, sorted.size - 10),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                )
            }
        }
    }
}

@Composable
fun DesktopQrCodeDialog(
    title: String,
    displayName: String,
    qrPayload: String,
    onDismiss: () -> Unit,
    onRequestSendEmail: () -> Unit,
    staffSafeMode: Boolean = false
) {
    val qrImage = remember(qrPayload, staffSafeMode) {
        if (staffSafeMode) {
            QRCodeUtils.generateStaffObfuscatedQrImageBitmap(qrPayload, 512)
        } else {
            QRCodeUtils.generateQrImageBitmap(qrPayload, 512)
        }
    }

    AdminDialog(
        onDismissRequest = onDismiss,
        title = title,
        maxWidth = 420.dp,
        actions = { Action(text = stringResource(Res.string.close), onClick = { close() }, kind = AdminButtonKind.Secondary) },
    ) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (qrImage != null) {
                Image(
                    bitmap = qrImage,
                    contentDescription = if (staffSafeMode) null else title,
                    modifier = Modifier
                        .adminEntrance(1)
                        .size(280.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White)
                        .border(1.dp, adminBorderColor(), RoundedCornerShape(16.dp))
                        .then(if (staffSafeMode) Modifier.blur(24.dp) else Modifier)
                )
                Text(displayName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AdminDialogButton(
                    text = stringResource(if (staffSafeMode) Res.string.email_send_api else Res.string.send_by_mail),
                    onClick = onRequestSendEmail,
                    modifier = Modifier.fillMaxWidth().adminEntrance(2),
                    kind = if (staffSafeMode) AdminButtonKind.Primary else AdminButtonKind.Secondary,
                    icon = if (staffSafeMode) Icons.Default.CloudUpload else Icons.Default.Email,
                )
            } else {
                Text(
                    stringResource(Res.string.failed_to_generate_qr_code),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun DesktopGuestEmailInputDialog(
    emailValue: String,
    onEmailChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onContinue: () -> Unit
) {
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.guest_email_input_title),
        icon = Icons.Default.Email,
        actions = {
            CancelAction(text = stringResource(Res.string.cancel))
            Action(text = stringResource(Res.string.continue_button), onClick = { close { onContinue() } }, kind = AdminButtonKind.Primary, enabled = emailValue.isNotBlank() && emailValue.contains("@"))
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.guest_email_input_message))
            OutlinedTextField(
                value = emailValue,
                onValueChange = onEmailChange,
                label = { Text(stringResource(Res.string.guest_email)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = AdminFieldShape,
                colors = adminTextFieldColors()
            )
        }
    }
}

@Composable
fun DesktopEmailConfirmDialog(
    profile: QrEmailProfile,
    recipientEmail: String,
    recipientName: String,
    qrPayload: String,
    settingsManager: SettingsManager,
    platformContext: PlatformContext,
    onDismiss: () -> Unit,
    onSent: () -> Unit,
    staffSafeMode: Boolean = false,
    /** More than one entry turns the mail into a grouped artist guest list. */
    codes: List<QrEmailRecipientCode> = emptyList(),
    /** Sign-in block of the group's web space, for a group mail while its space is open. */
    portalAccount: PortalAccountBlock? = null,
) {
    val emailService = remember(platformContext) { DesktopQrEmailService(platformContext) }
    val portalAccountLabels = rememberPortalAccountLabels()
    // On a computer the association's site sends the mail; Gmail sign-in stays on phones.
    val siteAvailable = remember { SiteMailRelay.isAvailable() }
    var isSending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val successMsg = stringResource(Res.string.email_api_success)
    val siteUnavailableMsg = stringResource(Res.string.email_site_unavailable)
    val manualFailedMsg = stringResource(Res.string.email_error_message, "Unknown error")
    val siteNoAnswerMsg = stringResource(Res.string.email_site_no_answer)
    val siteTooLargeMsg = stringResource(Res.string.email_site_too_large)
    val siteRejectedMsg = stringResource(Res.string.email_site_rejected)
    val siteRateMsg = stringResource(Res.string.email_site_rate)
    val template = DesktopQrEmailTemplateStrings(
        volunteerHeader = stringResource(Res.string.email_html_header),
        guestHeader = stringResource(Res.string.guest_email_html_header),
        volunteerFooter = stringResource(Res.string.email_html_footer),
        guestFooter = stringResource(Res.string.guest_email_html_footer),
        volunteerSubjectDefault = stringResource(Res.string.email_subject_default),
        guestSubjectDefault = stringResource(Res.string.guest_email_subject_default),
        volunteerContentBeforeDefault = stringResource(Res.string.email_content_before_default),
        guestContentBeforeDefault = stringResource(Res.string.guest_email_content_before_default),
        volunteerContentAfterDefault = stringResource(Res.string.email_content_after_default),
        guestContentAfterDefault = stringResource(Res.string.guest_email_content_after_default),
        signatureDefault = stringResource(Res.string.email_signature_default),
        qrAttachmentText = stringResource(Res.string.email_qr_attachment_text),
        qrAttachmentNote = stringResource(Res.string.email_qr_attachment_note),
        walletPassTitle = stringResource(Res.string.email_wallet_section_title),
        walletPassDescription = stringResource(Res.string.email_wallet_section_description),
        walletPassCompatibility = stringResource(Res.string.email_wallet_section_compatibility),
        tempGuestHeader = stringResource(Res.string.temp_guest_email_html_header),
        tempGuestFooter = stringResource(Res.string.guest_email_html_footer),
        tempGuestSubjectDefault = stringResource(Res.string.temp_guest_email_subject_default),
        tempGuestContentBeforeDefault = stringResource(Res.string.temp_guest_email_content_before_default),
        tempGuestContentAfterDefault = stringResource(Res.string.temp_guest_email_content_after_default),
    )

    var sent by remember { mutableStateOf(false) }
    val motion = adminMotionOn()
    AdminDialog(
        onDismissRequest = onDismiss,
        title = if (sent) null else stringResource(Res.string.email_confirm_send_title),
        subtitle = if (sent) null else stringResource(Res.string.email_confirm_send_message, recipientEmail),
        icon = if (sent) null else Icons.Default.Email,
        showClose = false,
        dismissible = !isSending,
        actions = if (sent) null else {
            { CancelAction(enabled = !isSending) }
        },
    ) {
        val dialog = this
        AnimatedContent(targetState = sent, transitionSpec = { fadeThrough(motion) }, label = "mailSent") { done ->
            if (done) {
                AdminSuccess(
                    title = successMsg,
                    detail = recipientEmail,
                    onFinished = { dialog.close { onSent() } },
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!staffSafeMode) {
                        AdminChoiceTile(
                            icon = Icons.AutoMirrored.Filled.Send,
                            title = stringResource(Res.string.email_send_manual),
                            description = stringResource(Res.string.email_send_manual_description),
                            tone = AdminTone.Neutral,
                            enabled = !isSending,
                            modifier = Modifier.adminEntrance(1),
                            onClick = {
                                scope.launch {
                                    val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        emailService.sendManually(
                                            profile = profile,
                                            settingsManager = settingsManager,
                                            recipientEmail = recipientEmail,
                                            recipientName = recipientName,
                                            qrPayload = qrPayload,
                                            template = template,
                                            codes = codes,
                                            portalAccount = portalAccount,
                                            portalAccountLabels = portalAccountLabels,
                                        )
                                    }
                                    if (ok) {
                                        dialog.close { onSent() }
                                    } else {
                                        showPlatformToast(platformContext, manualFailedMsg)
                                    }
                                }
                            },
                        )
                    }

                    if (siteAvailable) {
                        AdminChoiceTile(
                            icon = Icons.Default.CloudUpload,
                            title = if (isSending) stringResource(Res.string.email_sending) else stringResource(Res.string.email_send_site),
                            description = stringResource(Res.string.email_send_site_description),
                            enabled = !isSending,
                            modifier = Modifier.adminEntrance(2),
                            onClick = {
                                scope.launch {
                                    isSending = true
                                    val result = emailService.sendViaSite(
                                        profile = profile,
                                        settingsManager = settingsManager,
                                        recipientEmail = recipientEmail,
                                        recipientName = recipientName,
                                        qrPayload = qrPayload,
                                        template = template,
                                        codes = codes,
                                        portalAccount = portalAccount,
                                        portalAccountLabels = portalAccountLabels,
                                    )
                                    isSending = false
                                    when (result) {
                                        SiteMailResult.Sent -> sent = true
                                        SiteMailResult.TooLarge -> showPlatformToast(platformContext, siteTooLargeMsg)
                                        SiteMailResult.Rejected -> showPlatformToast(platformContext, siteRejectedMsg)
                                        SiteMailResult.RateLimited -> showPlatformToast(platformContext, siteRateMsg)
                                        SiteMailResult.NoAnswer,
                                        SiteMailResult.Unavailable -> showPlatformToast(platformContext, siteNoAnswerMsg)
                                    }
                                }
                            },
                        )
                        AnimatedVisibility(visible = isSending, enter = barEnter(motion), exit = barExit(motion)) {
                            LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(2.dp)))
                        }
                    } else {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(AdminShapes.row)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                siteUnavailableMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
