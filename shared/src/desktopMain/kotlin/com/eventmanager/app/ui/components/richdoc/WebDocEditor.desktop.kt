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
import com.sun.jna.Pointer
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi

/** Messages from the page, as UTF-8 JSON. Called on the window's own thread. */
fun interface EditorMessageCallback : Callback {
    fun invoke(json: String)
}

/** The macOS window (shared/nativeengines/macos/WebEditorWindow.m), system WebKit. */
private interface MacEditorWindow : Library {
    fun nl_editor_open(
        title: String,
        indexPath: String,
        readDir: String,
        width: Int,
        height: Int,
        dark: Int,
        background: Int,
        callback: EditorMessageCallback,
    ): Int

    fun nl_editor_eval(script: String)

    fun nl_editor_close()

    fun nl_editor_is_open(): Int
}

/** The Windows window (shared/nativeengines/windows/WebEditorWindow.cpp), system WebView2. */
private interface WindowsEditorWindow : Library {
    fun nl_editor_set_loader(path: String)

    /** 1 when the Edge WebView2 runtime is installed (always on Windows 11). */
    fun nl_editor_runtime_available(): Int

    fun nl_editor_open(
        title: String,
        url: String,
        width: Int,
        height: Int,
        dark: Int,
        background: Int,
        callback: EditorMessageCallback,
        owner: Pointer?,
    ): Int

    fun nl_editor_eval(script: String)

    fun nl_editor_close()

    fun nl_editor_is_open(): Int
}

/** One platform window, whatever library draws it. */
private interface EditorHost {
    /** The macOS window pastes natively; elsewhere the app reads the clipboard for the page. */
    val nativePaste: Boolean

    fun open(title: String, page: File, dark: Boolean, background: Int, owner: java.awt.Window?, callback: EditorMessageCallback)

    fun eval(script: String)

    fun close()

    fun isOpen(): Boolean
}

private val osName = System.getProperty("os.name").orEmpty()

private fun extract(resource: String, suffix: String, dir: File? = null): File? {
    val stream = EditorHost::class.java.classLoader.getResourceAsStream(resource) ?: return null
    val file = if (dir != null) File(dir, resource) else File.createTempFile(resource.substringBefore('.'), suffix)
    file.deleteOnExit()
    stream.use { input -> file.outputStream().use { input.copyTo(it) } }
    return file
}

private object Hosts {
    val current: EditorHost? by lazy {
        runCatching {
            when {
                osName.startsWith("Mac OS") -> mac()
                osName.startsWith("Windows") -> windows()
                else -> null
            }
        }.onFailure { println("Document editor window unavailable: ${it.message}") }.getOrNull()
    }

    private fun mac(): EditorHost? {
        val file = extract("WebEditorWindow.dylib", ".dylib") ?: return null
        val lib = Native.load(file.absolutePath, MacEditorWindow::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"))
        return object : EditorHost {
            override val nativePaste = true

            override fun open(title: String, page: File, dark: Boolean, background: Int, owner: java.awt.Window?, callback: EditorMessageCallback) {
                lib.nl_editor_open(title, File(page, "index.html").absolutePath, page.absolutePath, 1100, 820, if (dark) 1 else 0, background, callback)
            }

            override fun eval(script: String) = lib.nl_editor_eval(script)

            override fun close() = lib.nl_editor_close()

            override fun isOpen() = lib.nl_editor_is_open() != 0
        }
    }

    private fun windows(): EditorHost? {
        // 64-bit only: the bundled loader and window are x64 builds.
        if (!System.getProperty("os.arch").orEmpty().contains("64")) return null
        val dir = Files.createTempDirectory("noctulist-webview2").toFile().apply { deleteOnExit() }
        val loader = extract("WebView2Loader.dll", ".dll", dir) ?: return null
        val window = extract("WebEditorWindow.dll", ".dll", dir) ?: return null
        val lib = Native.load(window.absolutePath, WindowsEditorWindow::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"))
        lib.nl_editor_set_loader(loader.absolutePath)
        // Windows 10 machines without the Edge runtime keep the Compose editor.
        if (lib.nl_editor_runtime_available() == 0) return null
        return object : EditorHost {
            override val nativePaste = false

            override fun open(title: String, page: File, dark: Boolean, background: Int, owner: java.awt.Window?, callback: EditorMessageCallback) {
                val hwnd = owner?.let { runCatching { Native.getWindowPointer(it) }.getOrNull() }
                lib.nl_editor_open(title, File(page, "index.html").toURI().toString(), 1100, 820, if (dark) 1 else 0, background, callback, hwnd)
            }

            override fun eval(script: String) = lib.nl_editor_eval(script)

            override fun close() = lib.nl_editor_close()

            override fun isOpen() = lib.nl_editor_is_open() != 0
        }
    }

    /** The page copied once per run to a temporary folder, as the engines read it from disk. */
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

    /** Kept alive while a window is open: JNA must not lose the callback. */
    @Volatile
    var callback: EditorMessageCallback? = null
}

/** The clipboard as HTML (Google Docs, Word) and as plain text, for a paste from the page's menu. */
private fun clipboardForPaste(): Pair<String, String> {
    val clipboard = runCatching { Toolkit.getDefaultToolkit().systemClipboard }.getOrNull() ?: return "" to ""
    val html = runCatching {
        val flavor = DataFlavor("text/html;class=java.lang.String")
        if (clipboard.isDataFlavorAvailable(flavor)) clipboard.getData(flavor) as? String else null
    }.getOrNull().orEmpty()
    val text = runCatching {
        if (clipboard.isDataFlavorAvailable(DataFlavor.stringFlavor)) clipboard.getData(DataFlavor.stringFlavor) as? String else null
    }.getOrNull().orEmpty()
    return html to text
}

actual fun webDocEditorSupported(): Boolean = Hosts.current != null

@Composable
actual fun WebDocEditor(title: String, initialJson: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val host = Hosts.current ?: return
    val colors = MaterialTheme.colorScheme
    val payload = remember(initialJson) { webDocEditorPayload(initialJson, colors, InfoDoc.MAX_JSON_CHARS) }
    val save by rememberUpdatedState(onSave)
    val dismiss by rememberUpdatedState(onDismiss)
    val messages = remember { Channel<String>(Channel.UNLIMITED) }

    LaunchedEffect(Unit) {
        val dir = Hosts.page()
        // Runs on the window's thread: hand the message over and return at once.
        val callback = EditorMessageCallback { json -> messages.trySend(json) }
        Hosts.callback = callback
        // The NoctuList window the editor is opened from (it owns the editor window on Windows).
        val owner = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
            ?: java.awt.Window.getWindows().firstOrNull { it.isShowing }
        host.open(title, dir, colors.background.luminance() < 0.5f, colors.background.toArgb() and 0xFFFFFF, owner, callback)
        for (text in messages) {
            val message = parseWebDocEditorMessage(text) ?: continue
            when (message.type) {
                "ready" -> host.eval(webDocEditorLoadScript(payload))
                "save" -> {
                    val doc = message.doc?.let(InfoDoc::parse)
                    if (doc != null) {
                        save(doc.toJson())
                        host.close()
                    }
                }
                "cancel" -> host.close()
                "command" -> if (!host.nativePaste && text.contains("\"paste\"")) {
                    val (html, plain) = withContext(Dispatchers.IO) { clipboardForPaste() }
                    host.eval(webDocEditorPasteScript(html, plain))
                }
                // The engine could not start (Windows without WebView2): leave like Cancel.
                "failed", "closed" -> {
                    Hosts.callback = null
                    dismiss()
                    break
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (host.isOpen()) host.close() }
    }
}
