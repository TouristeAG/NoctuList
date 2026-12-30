package com.eventmanager.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.openExternalUrl
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.ColorThemePicker
import com.eventmanager.app.ui.components.FirebaseAdminProjectConfigCard
import com.eventmanager.app.ui.components.GuidedChecklistItem
import com.eventmanager.app.ui.components.ThemeModePicker
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminButtonState
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.ConfettiBurst
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.SuccessCheck
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMutedColor
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.admin.panelEnter
import com.eventmanager.app.ui.components.admin.panelExit
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.platform.SetupLayoutScalePage
import com.eventmanager.app.ui.platform.SetupQrCamera
import com.eventmanager.app.ui.platform.ServiceAccountKeyUploadButton
import com.eventmanager.app.ui.setup.SetupCameraFrame
import com.eventmanager.app.ui.setup.SetupChoiceTile
import com.eventmanager.app.ui.setup.SetupGrid
import com.eventmanager.app.ui.setup.SetupGuideLine
import com.eventmanager.app.ui.setup.SetupLanguageButton
import com.eventmanager.app.ui.setup.SetupLayout
import com.eventmanager.app.ui.setup.SetupLogoHalo
import com.eventmanager.app.ui.setup.SetupPageTitle
import com.eventmanager.app.ui.setup.SetupSectionLabel
import com.eventmanager.app.ui.setup.SetupSummaryRow
import com.eventmanager.app.ui.setup.SetupTaskCard
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// ---------------------------------------------------------------- welcome

internal data class SetupLanguage(val code: String, val badge: String, val label: StringResource)

internal val setupLanguages = listOf(
    SetupLanguage("fr", "FR", Res.string.language_french),
    SetupLanguage("en", "EN", Res.string.language_english),
    SetupLanguage("es", "ES", Res.string.language_spanish),
    SetupLanguage("zh-TW", "繁", Res.string.language_chinese),
    SetupLanguage("zh-CN", "简", Res.string.language_chinese_simplified),
    SetupLanguage("hi", "हि", Res.string.language_hindi),
    SetupLanguage("la", "LA", Res.string.language_latin),
)

/** Logo, welcome, the language buttons and "Commencer"; on desktop also the demo. */
@Composable
internal fun SetupWelcomePage(
    layout: SetupLayout,
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
    onStart: () -> Unit,
    showDemo: Boolean,
    demoStarting: Boolean,
    demoError: String?,
    onStartDemo: () -> Unit,
) {
    val columns = when (layout) {
        SetupLayout.Wide -> 4
        SetupLayout.Tablet -> 3
        SetupLayout.Phone -> 2
    }
    Column(
        Modifier.fillMaxWidth().widthIn(max = if (layout == SetupLayout.Wide) 760.dp else 620.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.adminEntrance(0)) { SetupLogoHalo(if (layout == SetupLayout.Phone) 60.dp else 76.dp) }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(Res.string.setup_welcome_title),
            modifier = Modifier.adminEntrance(1),
            style = if (layout == SetupLayout.Phone) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(Res.string.setup_welcome_prompt),
            modifier = Modifier.adminEntrance(2),
            style = MaterialTheme.typography.bodyLarge,
            color = adminMutedColor(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Box(Modifier.adminEntrance(3)) {
            SetupGrid(count = setupLanguages.size, columns = columns) { index, modifier ->
                val language = setupLanguages[index]
                SetupLanguageButton(
                    code = language.badge,
                    label = stringResource(language.label),
                    selected = language.code == selectedLanguage,
                    onClick = { onSelectLanguage(language.code) },
                    modifier = modifier,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(Res.string.setup_welcome_later),
            style = MaterialTheme.typography.bodySmall,
            color = adminMutedColor(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        AdminDialogButton(
            text = stringResource(Res.string.setup_get_started),
            onClick = onStart,
            icon = Icons.Default.ArrowForward,
            modifier = Modifier.adminEntrance(4).then(
                if (layout == SetupLayout.Phone) Modifier.fillMaxWidth() else Modifier.widthIn(min = 240.dp),
            ),
        )
        if (showDemo) {
            Spacer(Modifier.height(12.dp))
            AdminDialogButton(
                text = stringResource(Res.string.setup_demo_try),
                onClick = onStartDemo,
                kind = AdminButtonKind.Secondary,
                icon = Icons.Outlined.Science,
                state = if (demoStarting) AdminButtonState.Loading else AdminButtonState.Idle,
                modifier = Modifier.adminEntrance(5).widthIn(min = 240.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                demoError ?: stringResource(Res.string.setup_demo_note),
                modifier = Modifier.widthIn(max = 560.dp),
                style = MaterialTheme.typography.bodySmall,
                color = if (demoError != null) MaterialTheme.colorScheme.error else adminMutedColor(),
                textAlign = TextAlign.Center,
            )
        }
    }
}

// ---------------------------------------------------------------- appearance

@Composable
internal fun SetupAppearancePage(
    selectedTheme: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    selectedColorTheme: String,
    previewDark: Boolean,
    onSelectColor: (String) -> Unit,
    showLayoutScale: Boolean,
    resolutionScale: Float,
    onSaveScale: (Float) -> Unit,
    onRecommendedScale: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SetupSectionLabel(stringResource(Res.string.theme_title), Modifier.adminEntrance(0))
        Box(Modifier.adminEntrance(1)) {
            ThemeModePicker(selectedMode = selectedTheme, onSelect = onSelectTheme, showHeader = false)
        }
        Spacer(Modifier.height(8.dp))
        SetupSectionLabel(stringResource(Res.string.setup_color_label), Modifier.adminEntrance(2))
        Box(Modifier.adminEntrance(3)) {
            ColorThemePicker(
                selectedThemeKey = selectedColorTheme,
                previewDark = previewDark,
                onSelect = onSelectColor,
                showHeader = false,
            )
        }
        if (showLayoutScale) {
            Spacer(Modifier.height(8.dp))
            SetupSectionLabel(stringResource(Res.string.setup_layout_label), Modifier.adminEntrance(4))
            Box(Modifier.adminEntrance(5)) {
                SetupLayoutScalePage(
                    resolutionScale = resolutionScale,
                    onSave = onSaveScale,
                    onUseRecommended = onRecommendedScale,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- choose a path

@Composable
internal fun SetupChoosePathPage(selected: SetupPathChoice?, onSelect: (SetupPathChoice) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SetupChoiceTile(
            selected = selected == SetupPathChoice.JOIN,
            title = stringResource(Res.string.setup_path_join),
            body = stringResource(Res.string.setup_join_body),
            icon = Icons.Default.QrCodeScanner,
            onClick = { onSelect(SetupPathChoice.JOIN) },
            modifier = Modifier.adminEntrance(0),
        )
        SetupChoiceTile(
            selected = selected == SetupPathChoice.FIREBASE,
            title = stringResource(Res.string.setup_path_firebase),
            body = stringResource(Res.string.setup_path_firebase_short),
            icon = Icons.Default.Cloud,
            onClick = { onSelect(SetupPathChoice.FIREBASE) },
            chip = stringResource(Res.string.setup_recommended),
            modifier = Modifier.adminEntrance(1),
        )
        SetupChoiceTile(
            selected = selected == SetupPathChoice.SHEETS,
            title = stringResource(Res.string.setup_path_sheets),
            body = stringResource(Res.string.setup_path_sheets_body),
            icon = Icons.Default.TableChart,
            onClick = { onSelect(SetupPathChoice.SHEETS) },
            modifier = Modifier.adminEntrance(2),
        )
    }
}

// ---------------------------------------------------------------- join

/**
 * The join page: the square camera (desktop also reads a QR image), then the configuration
 * code with "Coller". Once a complete code is in, the camera gives way to a confirmation.
 */
@Composable
internal fun SetupJoinPage(
    layout: SetupLayout,
    imported: Boolean,
    orgId: String,
    joinError: String?,
    showInviteField: Boolean,
    canImportImage: Boolean,
    importingImage: Boolean,
    onPayload: (raw: String, fromTyping: Boolean) -> Unit,
    onImportImage: () -> Unit,
    onInviteCodeChange: (String) -> Unit,
    onScanAgain: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf("") }
    var cameraUnavailable by remember { mutableStateOf(false) }
    var inviteOpen by remember(showInviteField) { mutableStateOf(showInviteField) }
    val clipboard = LocalClipboardManager.current
    val motion = adminMotionOn()

    val camera: @Composable (Modifier) -> Unit = { modifier ->
        if (imported) {
            Surface(modifier, shape = AdminShapes.panel, color = adminFieldColor(), border = BorderStroke(1.dp, adminBorderColor())) {
                Column(
                    Modifier.fillMaxSize().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    SuccessCheck(animate = true, diameter = 64.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        stringResource(Res.string.setup_join_received_org, orgId),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = onScanAgain) { Text(stringResource(Res.string.setup_join_scan_again)) }
                }
            }
        } else {
            SetupCameraFrame(hint = stringResource(Res.string.setup_join_aim), modifier = modifier) {
                if (cameraUnavailable) {
                    Text(
                        stringResource(Res.string.setup_camera_unavailable),
                        Modifier.padding(32.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = androidx.compose.ui.graphics.Color.White,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    SetupQrCamera(
                        onPayload = { onPayload(it, false) },
                        onUnavailable = { cameraUnavailable = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    val fields: @Composable ColumnScope.() -> Unit = {
        if (canImportImage && !imported) {
            AdminDialogButton(
                text = stringResource(Res.string.setup_join_import_image),
                onClick = onImportImage,
                kind = AdminButtonKind.Secondary,
                icon = Icons.Outlined.Image,
                state = if (importingImage) AdminButtonState.Loading else AdminButtonState.Idle,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(Modifier.weight(1f), color = adminBorderColor())
                Text(stringResource(Res.string.setup_or), style = MaterialTheme.typography.labelMedium, color = adminMutedColor())
                HorizontalDivider(Modifier.weight(1f), color = adminBorderColor())
            }
        }
        OutlinedTextField(
            value = code,
            onValueChange = {
                code = it
                onPayload(it, true)
            },
            label = { Text(stringResource(Res.string.firebase_join_config_code_label)) },
            placeholder = { Text("noctulist-fb…") },
            singleLine = true,
            isError = joinError != null,
            colors = adminTextFieldColors(),
            shape = AdminShapes.row,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                TextButton(onClick = {
                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                    if (pasted.isNotEmpty()) {
                        code = pasted
                        onPayload(pasted, false)
                    }
                }) {
                    Icon(Icons.Outlined.ContentPaste, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.setup_paste))
                }
            },
        )
        AnimatedVisibility(visible = joinError != null, enter = panelEnter(motion), exit = panelExit(motion)) {
            Text(joinError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (!inviteOpen) {
            TextButton(onClick = { inviteOpen = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(stringResource(Res.string.setup_join_invite_toggle), style = MaterialTheme.typography.labelMedium)
            }
        }
        AnimatedVisibility(visible = inviteOpen, enter = panelEnter(motion), exit = panelExit(motion)) {
            OutlinedTextField(
                value = invite,
                onValueChange = {
                    invite = it
                    onInviteCodeChange(it)
                },
                label = { Text(stringResource(Res.string.firebase_join_invite_code_label)) },
                singleLine = true,
                colors = adminTextFieldColors(),
                shape = AdminShapes.row,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (layout == SetupLayout.Phone) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            camera(Modifier.adminEntrance(0).fillMaxWidth().widthIn(max = 340.dp).aspectRatio(1f))
            Column(Modifier.adminEntrance(1).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = fields)
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
            camera(Modifier.adminEntrance(0).size(if (layout == SetupLayout.Wide) 300.dp else 260.dp))
            Column(Modifier.adminEntrance(1).weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), content = fields)
        }
    }
}

// ---------------------------------------------------------------- Firebase creation

@Composable
internal fun SetupFirebasePage(
    layout: SetupLayout,
    platformContext: PlatformContext,
    settingsManager: com.eventmanager.app.data.sync.SettingsManager,
    orgId: String,
    onOrgIdChange: (String) -> Unit,
    projectId: String,
    onProjectIdChange: (String) -> Unit,
    applicationId: String,
    onApplicationIdChange: (String) -> Unit,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    webClientId: String,
    onWebClientIdChange: (String) -> Unit,
    webClientSecret: String,
    onWebClientSecretChange: (String) -> Unit,
    orgReady: Boolean,
    projectReady: Boolean,
    oauthReady: Boolean,
    onOpenTutorial: () -> Unit,
) {
    val main: @Composable ColumnScope.() -> Unit = {
        OutlinedTextField(
            value = orgId,
            onValueChange = onOrgIdChange,
            label = { Text(stringResource(Res.string.firebase_org_id_label)) },
            supportingText = { Text(stringResource(Res.string.firebase_org_id_hint)) },
            leadingIcon = { Icon(Icons.Default.Business, null) },
            singleLine = true,
            colors = adminTextFieldColors(),
            shape = AdminShapes.row,
            modifier = Modifier.fillMaxWidth().adminEntrance(0),
        )
        Box(Modifier.adminEntrance(1)) {
            FirebaseAdminProjectConfigCard(
                settingsManager = settingsManager,
                projectId = projectId,
                applicationId = applicationId,
                apiKey = apiKey,
                webClientId = webClientId,
                webClientSecret = webClientSecret,
                onProjectIdChange = onProjectIdChange,
                onApplicationIdChange = onApplicationIdChange,
                onApiKeyChange = onApiKeyChange,
                onWebClientIdChange = onWebClientIdChange,
                onWebClientSecretChange = onWebClientSecretChange,
            )
        }
    }
    val side: @Composable ColumnScope.() -> Unit = {
        Surface(shape = AdminShapes.row, color = adminFieldColor(), border = BorderStroke(1.dp, adminBorderColor())) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SetupSectionLabel(stringResource(Res.string.firebase_checklist_title))
                GuidedChecklistItem(stringResource(Res.string.firebase_checklist_org), orgReady)
                GuidedChecklistItem(stringResource(Res.string.firebase_checklist_project), projectReady)
                GuidedChecklistItem(stringResource(Res.string.firebase_checklist_oauth), oauthReady)
            }
        }
        AdminDialogButton(
            text = stringResource(Res.string.firebase_tutorial_title),
            onClick = onOpenTutorial,
            icon = Icons.Outlined.MenuBook,
            modifier = Modifier.fillMaxWidth(),
        )
        AdminDialogButton(
            text = stringResource(Res.string.setup_open_firebase_console),
            onClick = { openExternalUrl(platformContext, "https://console.firebase.google.com/") },
            kind = AdminButtonKind.Secondary,
            icon = Icons.AutoMirrored.Filled.OpenInNew,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (layout == SetupLayout.Wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1.5f), verticalArrangement = Arrangement.spacedBy(14.dp), content = main)
            Column(Modifier.weight(1f).adminEntrance(2), verticalArrangement = Arrangement.spacedBy(10.dp), content = side)
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.adminEntrance(2), verticalArrangement = Arrangement.spacedBy(10.dp), content = side)
            main()
        }
    }
}

// ---------------------------------------------------------------- Google Sheets

internal class SheetNameField(val label: StringResource, val value: String, val onChange: (String) -> Unit)

/**
 * The four Google Sheets tasks on one page, each with its guide. The key and the spreadsheet
 * tick themselves; the Cloud project and the sharing are confirmed with "C'est fait".
 */
@Composable
internal fun SetupSheetsPage(
    platformContext: PlatformContext,
    cloudDone: Boolean,
    onCloudDone: () -> Unit,
    keyDone: Boolean,
    keyStatus: String?,
    onKeyStatus: (String) -> Unit,
    spreadsheetId: String,
    onSpreadsheetIdChange: (String) -> Unit,
    spreadsheetDone: Boolean,
    serviceAccountEmail: String?,
    shareDone: Boolean,
    onShareDone: () -> Unit,
    sheetNames: List<SheetNameField>,
) {
    val firstOpen = when {
        !cloudDone -> 0
        !keyDone -> 1
        !spreadsheetDone -> 2
        !shareDone -> 3
        else -> -1
    }
    var open by remember { mutableStateOf(firstOpen) }
    var showGuide by remember { mutableStateOf(false) }
    var showNames by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val motion = adminMotionOn()

    fun advance(from: Int) {
        open = (from + 1).takeIf { it <= 3 } ?: -1
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.adminEntrance(0)) {
            SetupTaskCard(1, stringResource(Res.string.setup_sheets_cloud_title), cloudDone, stringResource(Res.string.setup_sheets_cloud_done), open == 0, { open = if (open == 0) -1 else 0 }) {
                SetupGuideLine("a", stringResource(Res.string.setup_g_cloud_a), stringResource(Res.string.setup_g_cloud_a_body))
                SetupGuideLine("b", stringResource(Res.string.setup_g_cloud_b), stringResource(Res.string.setup_g_cloud_b_body))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminDialogButton(
                        text = stringResource(Res.string.setup_open_google_cloud),
                        onClick = { openExternalUrl(platformContext, "https://console.cloud.google.com/") },
                        kind = AdminButtonKind.Secondary,
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                    )
                    AdminDialogButton(
                        text = stringResource(Res.string.setup_btn_done),
                        onClick = { onCloudDone(); advance(0) },
                        state = if (cloudDone) AdminButtonState.Done else AdminButtonState.Idle,
                    )
                }
            }
        }
        Box(Modifier.adminEntrance(1)) {
            SetupTaskCard(2, stringResource(Res.string.setup_sheets_key_title), keyDone, stringResource(Res.string.setup_sheets_key_done), open == 1, { open = if (open == 1) -1 else 1 }) {
                SetupGuideLine("a", stringResource(Res.string.setup_g_key_a), stringResource(Res.string.setup_g_key_a_body))
                SetupGuideLine("b", stringResource(Res.string.setup_g_key_b), stringResource(Res.string.setup_g_key_b_body))
                SetupGuideLine("c", stringResource(Res.string.setup_g_key_c), stringResource(Res.string.setup_g_key_c_body))
                ServiceAccountKeyUploadButton(
                    platformContext = platformContext,
                    onStatusUpdate = onKeyStatus,
                    modifier = Modifier.fillMaxWidth(),
                )
                keyStatus?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = if (keyDone) positiveColor() else adminMutedColor())
                }
            }
        }
        Box(Modifier.adminEntrance(2)) {
            SetupTaskCard(3, stringResource(Res.string.setup_sheets_spreadsheet_title), spreadsheetDone, spreadsheetId.takeLast(24), open == 2, { open = if (open == 2) -1 else 2 }) {
                SetupGuideLine("a", stringResource(Res.string.setup_g_sheet_a), stringResource(Res.string.setup_g_sheet_a_body))
                SetupGuideLine("b", stringResource(Res.string.setup_g_sheet_b))
                OutlinedTextField(
                    value = spreadsheetId,
                    onValueChange = onSpreadsheetIdChange,
                    label = { Text(stringResource(Res.string.spreadsheet_id_label)) },
                    supportingText = { Text(stringResource(Res.string.setup_spreadsheet_hint)) },
                    leadingIcon = { Icon(Icons.Default.TableChart, null) },
                    singleLine = true,
                    colors = adminTextFieldColors(),
                    shape = AdminShapes.row,
                    modifier = Modifier.fillMaxWidth(),
                )
                AdminDialogButton(
                    text = stringResource(Res.string.setup_open_google_sheets),
                    onClick = { openExternalUrl(platformContext, "https://sheets.google.com/") },
                    kind = AdminButtonKind.Secondary,
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                )
            }
        }
        Box(Modifier.adminEntrance(3)) {
            SetupTaskCard(4, stringResource(Res.string.setup_sheets_share_title), shareDone, stringResource(Res.string.setup_sheets_share_done), open == 3, { open = if (open == 3) -1 else 3 }) {
                SetupGuideLine("a", stringResource(Res.string.setup_g_share_a))
                SetupGuideLine("b", stringResource(Res.string.setup_g_share_b), stringResource(Res.string.setup_g_share_b_body))
                if (!serviceAccountEmail.isNullOrBlank()) {
                    Surface(shape = AdminShapes.tile, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                serviceAccountEmail,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(serviceAccountEmail))
                                copied = true
                            }) {
                                Icon(if (copied) Icons.Default.Check else Icons.Default.ContentCopy, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(if (copied) Res.string.setup_copied else Res.string.setup_copy))
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminDialogButton(
                        text = stringResource(Res.string.setup_open_google_sheets),
                        onClick = { openExternalUrl(platformContext, "https://sheets.google.com/") },
                        kind = AdminButtonKind.Secondary,
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                    )
                    AdminDialogButton(
                        text = stringResource(Res.string.setup_btn_done),
                        onClick = { onShareDone(); advance(3) },
                        state = if (shareDone) AdminButtonState.Done else AdminButtonState.Idle,
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().adminEntrance(4),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { showGuide = true }) {
                Icon(Icons.Outlined.MenuBook, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.setup_full_guide))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showNames = !showNames }) {
                Text(stringResource(Res.string.setup_sheets_customize))
                Icon(if (showNames) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, Modifier.size(18.dp))
            }
        }
        AnimatedVisibility(visible = showNames, enter = panelEnter(motion), exit = panelExit(motion)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                sheetNames.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { field ->
                            OutlinedTextField(
                                value = field.value,
                                onValueChange = field.onChange,
                                label = { Text(stringResource(field.label)) },
                                singleLine = true,
                                colors = adminTextFieldColors(),
                                shape = AdminShapes.row,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (showGuide) SheetsFullGuideDialog(onDismiss = { showGuide = false })
}

/** Every step of the Google Sheets set-up in one window, in order. */
@Composable
private fun SheetsFullGuideDialog(onDismiss: () -> Unit) {
    val steps = listOf(
        Res.string.step_1_title to Res.string.step_1_description,
        Res.string.step_2_title to Res.string.step_2_description,
        Res.string.step_3_title to Res.string.step_3_description,
        Res.string.step_4_title to Res.string.step_4_description,
        Res.string.step_5_title to Res.string.step_5_description,
        Res.string.step_8_title to Res.string.step_8_description,
    )
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.setup_sheets_guide_title),
        subtitle = stringResource(Res.string.setup_sheets_guide_body),
        maxWidth = 560.dp,
    ) {
        steps.forEachIndexed { index, (title, body) ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                Box(
                    Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(body), style = MaterialTheme.typography.bodySmall, color = adminMutedColor())
                }
            }
        }
    }
}

// ---------------------------------------------------------------- sign in

@Composable
internal fun SetupSignInPage(
    authEmail: String?,
    orgId: String,
    feedback: String?,
    signingIn: Boolean,
    onSignIn: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val signedIn = !authEmail.isNullOrBlank()
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.adminEntrance(0).size(112.dp).background(scheme.primary.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (signedIn) {
                SuccessCheck(animate = true, diameter = 72.dp)
            } else {
                Surface(Modifier.size(72.dp), shape = CircleShape, color = scheme.primary.copy(alpha = 0.18f)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, null, Modifier.size(38.dp), tint = scheme.primary)
                    }
                }
            }
        }
        Column(Modifier.adminEntrance(1), horizontalAlignment = Alignment.CenterHorizontally) {
            SetupPageTitle(
                title = stringResource(Res.string.setup_firebase_signin_title),
                body = stringResource(Res.string.setup_signin_why),
                centered = true,
            )
        }
        if (orgId.isNotBlank()) {
            Surface(
                modifier = Modifier.adminEntrance(2).widthIn(max = 420.dp).fillMaxWidth(),
                shape = AdminShapes.row,
                color = adminFieldColor(),
                border = BorderStroke(1.dp, adminBorderColor()),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.Business, null, tint = scheme.primary)
                    Text(stringResource(Res.string.setup_org_label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = adminMutedColor())
                    Text(orgId, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (signedIn) {
            Text(
                stringResource(Res.string.setup_signed_in_as, authEmail.orEmpty()),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = positiveColor(),
                textAlign = TextAlign.Center,
            )
        } else {
            AdminDialogButton(
                text = stringResource(Res.string.setup_signin_google),
                onClick = onSignIn,
                icon = Icons.AutoMirrored.Filled.Login,
                state = if (signingIn) AdminButtonState.Loading else AdminButtonState.Idle,
                modifier = Modifier.adminEntrance(3).widthIn(min = 260.dp),
            )
        }
        if (!feedback.isNullOrBlank() && !signedIn) {
            Text(feedback, style = MaterialTheme.typography.bodySmall, color = scheme.error, textAlign = TextAlign.Center)
        }
    }
}

// ---------------------------------------------------------------- first sync

/** What the first sync brought down, read from the database once it is over. */
internal data class SetupSyncCounts(val volunteers: Int, val shifts: Int, val guests: Int, val venues: Int)

/**
 * The first sync. The sync gives no per-part progress, so the ring turns while it runs and
 * every row ticks with its real count once it is over.
 */
@Composable
internal fun SetupSyncPage(running: Boolean, done: Boolean, error: String?, counts: SetupSyncCounts?) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
            when {
                done -> SuccessCheck(animate = true, diameter = 84.dp)
                error != null -> Surface(Modifier.size(84.dp), shape = CircleShape, color = scheme.errorContainer) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ErrorOutline, null, Modifier.size(42.dp), tint = scheme.error)
                    }
                }
                else -> {
                    CircularProgressIndicator(Modifier.size(104.dp), strokeWidth = 6.dp, trackColor = scheme.primary.copy(alpha = 0.12f))
                    Icon(Icons.Default.CloudDownload, null, Modifier.size(36.dp), tint = scheme.primary)
                }
            }
        }
        SetupPageTitle(
            title = when {
                error != null -> stringResource(Res.string.setup_wizard_first_sync_error_title)
                else -> stringResource(Res.string.setup_wizard_first_sync_title)
            },
            body = when {
                error != null -> error
                running -> stringResource(Res.string.setup_sync_keep_open)
                else -> null
            },
            centered = true,
        )
        if (error == null) {
            GlassCard(Modifier.widthIn(max = 440.dp).fillMaxWidth(), shape = AdminShapes.row) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    SyncRow(Icons.Default.People, stringResource(Res.string.setup_sync_volunteers), counts?.volunteers, done, 0)
                    SyncRow(Icons.Default.Schedule, stringResource(Res.string.setup_sync_shifts), counts?.shifts, done, 1)
                    SyncRow(Icons.Default.ConfirmationNumber, stringResource(Res.string.setup_sync_guests), counts?.guests, done, 2)
                    SyncRow(Icons.Default.Place, stringResource(Res.string.setup_sync_venues), counts?.venues, done, 3)
                }
            }
        }
    }
}

@Composable
private fun SyncRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, count: Int?, done: Boolean, index: Int) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).adminEntrance(index, key = done),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (done && count != null) {
            RollingNumber(count, style = MaterialTheme.typography.bodyMedium)
            Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = positiveColor())
        } else {
            Text(
                if (done) "" else stringResource(Res.string.setup_sync_downloading),
                style = MaterialTheme.typography.bodySmall,
                color = adminMutedColor(),
            )
        }
    }
}

// ---------------------------------------------------------------- ready

@Composable
internal fun SetupReadyPage(
    layout: SetupLayout,
    rows: List<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, String>>,
    onOpen: () -> Unit,
) {
    var burst by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { burst = 1 }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.fillMaxWidth().widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SuccessCheck(animate = true, diameter = if (layout == SetupLayout.Phone) 84.dp else 100.dp)
            Text(
                stringResource(Res.string.setup_ready_title),
                modifier = Modifier.adminEntrance(1),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            if (rows.isNotEmpty()) {
                GlassCard(Modifier.adminEntrance(2).fillMaxWidth(), shape = AdminShapes.row) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        rows.forEachIndexed { index, (icon, label, value) ->
                            if (index > 0) HorizontalDivider(color = adminBorderColor())
                            SetupSummaryRow(icon, label, value)
                        }
                    }
                }
            }
            AdminDialogButton(
                text = stringResource(Res.string.setup_ready_open),
                onClick = onOpen,
                icon = Icons.Default.ArrowForward,
                modifier = Modifier.adminEntrance(3).then(
                    if (layout == SetupLayout.Phone) Modifier.fillMaxWidth() else Modifier.widthIn(min = 260.dp),
                ),
            )
        }
        ConfettiBurst(burst, Modifier.matchParentSize())
    }
}
