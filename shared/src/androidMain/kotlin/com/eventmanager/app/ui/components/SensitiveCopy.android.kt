package com.eventmanager.app.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString

@Composable
actual fun rememberSensitiveCopy(): (String) -> Unit {
    val context = LocalContext.current
    val fallback = LocalClipboardManager.current
    return remember(context, fallback) {
        { text: String ->
            val manager = context.getSystemService(ClipboardManager::class.java)
            if (manager == null) {
                fallback.setText(AnnotatedString(text))
            } else {
                val clip = ClipData.newPlainText("", text)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                }
                manager.setPrimaryClip(clip)
            }
        }
    }
}
