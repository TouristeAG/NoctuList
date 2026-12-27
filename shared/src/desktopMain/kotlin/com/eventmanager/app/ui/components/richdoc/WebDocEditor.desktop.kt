package com.eventmanager.app.ui.components.richdoc

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.eventmanager.app.portal.info.InfoDoc
import com.eventmanager.app.resources.Res
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi

/** The macOS window (shared/nativeengines/macos/WebEditorWindow.m). */
private interface MacEditorWindow : Library {
    fun interface MessageCallback : Callback {
        fun invoke(json: String)
    }

    fun nl_editor_open(
        title: String,
        indexPath: String,
        readDir: String,
        width: Int,
        height: Int,
        dark: Int,
        background: Int,
        callback: MessageCallback,
    ): Int

    fun nl_editor_eval(script: String)

    fun nl_editor_close()

    fun nl_editor_is_open(): Int
}

private object MacEditor {
    val library: MacEditorWindow? by lazy {
        if (!System.getProperty("os.name").orEmpty().startsWith("Mac OS")) return@lazy null
        runCatching {
            val stream = MacEditor::class.java.classLoader.getResourceAsStream("WebEditorWindow.dylib") ?: return@runCatching null
            val file = File.createTempFile("WebEditorWindow", ".dylib").apply { deleteOnExit() }
            stream.use { input -> file.outputStream().use { input.copyTo(it) } }
            Native.load(file.absolutePath, MacEditorWindow::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"))
        }.onFailure { println("Document editor window unavailable: ${it.message}") }.getOrNull()
    }

    /** The page copied once per run to a temporary folder, as WebKit reads it from disk. */
    @Volatile
    private var pageDir: File? = null

    @OptIn(ExperimentalResourceApi::class)
    suspend fun page(): File = withContext(Dispatchers.IO) {
        pageDir?.takeIf { File(it, "index.html").exists() } ?: run {
            val dir = Files.createTempDirectory("noctulist-editor").toFile()
            for (name in WEB_DOC_EDITOR_FILES) {
                val target = File(dir, name)
                target.parentFile.mkdirs()
                target.writeBytes(Res.readBytes("files/richeditor/$name"))
            }
            dir.deleteOnExit()
            pageDir = dir
            dir
        }
    }

    /** Kept alive while the window is open: JNA must not lose the callback. */
    @Volatile
    var callback: MacEditorWindow.MessageCallback? = null
}

actual fun webDocEditorSupported(): Boolean = MacEditor.library != null

@Composable
actual fun WebDocEditor(title: String, initialJson: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val library = MacEditor.library ?: return
    val colors = MaterialTheme.colorScheme
    val payload = remember(initialJson) { webDocEditorPayload(initialJson, colors, InfoDoc.MAX_JSON_CHARS) }
    val save by rememberUpdatedState(onSave)
    val dismiss by rememberUpdatedState(onDismiss)
    val messages = remember { Channel<String>(Channel.UNLIMITED) }

    LaunchedEffect(Unit) {
        val dir = MacEditor.page()
        // Runs on the AppKit thread: hand the message over and return at once.
        val callback = MacEditorWindow.MessageCallback { json -> messages.trySend(json) }
        MacEditor.callback = callback
        library.nl_editor_open(
            title,
            File(dir, "index.html").absolutePath,
            dir.absolutePath,
            1100,
            820,
            if (colors.background.luminance() < 0.5f) 1 else 0,
            colors.background.toArgb() and 0xFFFFFF,
            callback,
        )
        for (text in messages) {
            val message = parseWebDocEditorMessage(text) ?: continue
            when (message.type) {
                "ready" -> library.nl_editor_eval(webDocEditorLoadScript(payload))
                "save" -> {
                    val doc = message.doc?.let(InfoDoc::parse)
                    if (doc != null) {
                        save(doc.toJson())
                        library.nl_editor_close()
                    }
                }
                "cancel" -> library.nl_editor_close()
                "closed" -> {
                    MacEditor.callback = null
                    dismiss()
                    break
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (library.nl_editor_is_open() != 0) library.nl_editor_close() }
    }
}
