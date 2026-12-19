package com.eventmanager.app.ui.platform

import androidx.compose.runtime.Composable
import com.eventmanager.app.platform.PlatformContext

expect fun isAppIconChangeSupported(): Boolean

@Composable
expect fun rememberServiceAccountJsonPicker(
    platformContext: PlatformContext,
    onPicked: (Result<String>) -> Unit
): () -> Unit

/**
 * A file picker for the Intégration CSV import: the file's name and its bytes, at most
 * [com.eventmanager.app.onboarding.CSV_MAX_BYTES] + 1 read (one more byte than allowed says the file is too big).
 * [onPicked] is not called when the picker is cancelled; a file that cannot be read is a failure.
 */
@Composable
expect fun rememberOnboardingCsvPicker(
    platformContext: PlatformContext,
    onPicked: (Result<Pair<String, ByteArray>>) -> Unit,
): () -> Unit

@Composable
expect fun SettingsWebView(url: String, modifier: androidx.compose.ui.Modifier)

expect fun showPlatformToast(platformContext: PlatformContext, message: String)
