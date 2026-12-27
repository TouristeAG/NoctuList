package com.eventmanager.app.ui.components.richdoc

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The document editor page (composeResources/files/richeditor, built from shared/richeditor-web)
 * shown by the platform: its own window on a computer, a WebView on Android. False where the
 * platform has no web engine to show it; the Compose editor is used then.
 */
expect fun webDocEditorSupported(): Boolean

/**
 * Shows [initialJson] (an InfoDoc) in the web editor while this is in the composition. [onSave]
 * gets the saved InfoDoc JSON; [onDismiss] runs when the editor is left without saving.
 */
@Composable
expect fun WebDocEditor(title: String, initialJson: String, onSave: (String) -> Unit, onDismiss: () -> Unit)

/** Files of the editor page, as composeResources/files/richeditor holds them. */
internal val WEB_DOC_EDITOR_FILES = listOf(
    "index.html",
    "editor.js",
    "editor.css",
    "fonts/nunito-400.ttf",
    "fonts/nunito-700.ttf",
    "fonts/nunito-800.ttf",
    "fonts/nunito-300-italic.ttf",
    "fonts/OFL.txt",
)

internal fun Color.cssHex(): String = "#" + (toArgb() and 0xFFFFFF).toString(16).padStart(6, '0')

/** What the page's NoctuEditor.load() expects: the document and the app's colours. */
internal fun webDocEditorPayload(initialJson: String, colors: ColorScheme, maxJsonChars: Int): String {
    val dark = colors.background.luminance() < 0.5f
    val payload = buildJsonObject {
        put("doc", initialJson)
        put("maxJsonChars", maxJsonChars)
        put(
            "theme",
            buildJsonObject {
                put("background", colors.background.cssHex())
                put("surface", colors.surface.cssHex())
                put("onSurface", colors.onSurface.cssHex())
                put("onSurfaceVariant", colors.onSurfaceVariant.cssHex())
                put("surfaceVariant", colors.surfaceVariant.cssHex())
                put("primary", colors.primary.cssHex())
                put("onPrimary", colors.onPrimary.cssHex())
                put("primaryContainer", colors.primaryContainer.cssHex())
                put("onPrimaryContainer", colors.onPrimaryContainer.cssHex())
                put("outline", colors.outline.cssHex())
                put("outlineVariant", colors.outlineVariant.cssHex())
                put("error", colors.error.cssHex())
                // The sheet stays white in both themes, like a printed page; the app around it follows the theme.
                put("page", "#ffffff")
                put("ink", "#1d1b20")
                put("dark", dark.toString())
            },
        )
    }
    return payload.toString()
}

/** A call of NoctuEditor.load() with [payload] as a JavaScript string literal. */
internal fun webDocEditorLoadScript(payload: String): String =
    "window.NoctuEditor && NoctuEditor.load(${Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(payload))})"

/** A call of NoctuEditor.pasteHtml() with clipboard content the app read for the page. */
internal fun webDocEditorPasteScript(html: String, text: String): String {
    fun literal(value: String) = Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(value))
    return "window.NoctuEditor && NoctuEditor.pasteHtml(${literal(html)}, ${literal(text)})"
}

/** A message from the page: ready, dirty, save (with the InfoDoc JSON), cancel, closed. */
internal data class WebDocEditorMessage(val type: String, val doc: String?)

internal fun parseWebDocEditorMessage(text: String): WebDocEditorMessage? = try {
    val obj = Json.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
    val type = (obj?.get("type") as? JsonPrimitive)?.content
    if (type == null) null else WebDocEditorMessage(type, (obj["doc"] as? JsonPrimitive)?.content)
} catch (_: Exception) {
    null
}
