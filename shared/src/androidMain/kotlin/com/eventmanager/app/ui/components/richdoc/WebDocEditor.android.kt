package com.eventmanager.app.ui.components.richdoc

import androidx.compose.runtime.Composable

// The WebView version comes once the desktop window is approved; until then Android keeps the
// Compose editor.
actual fun webDocEditorSupported(): Boolean = false

@Composable
actual fun WebDocEditor(title: String, initialJson: String, onSave: (String) -> Unit, onDismiss: () -> Unit) = Unit
