package com.eventmanager.app.ui.components.richdoc

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.eventmanager.app.portal.info.InfoDoc
import com.eventmanager.app.resources.Res
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi

/** The page copied once per run into the cache, as the WebView reads it from disk. */
private object AndroidEditorPage {
    @Volatile
    private var dir: File? = null

    @OptIn(ExperimentalResourceApi::class)
    suspend fun get(context: Context): File = withContext(Dispatchers.IO) {
        dir?.takeIf { File(it, "index.html").exists() } ?: run {
            val target = File(context.cacheDir, "richeditor")
            for (name in WEB_DOC_EDITOR_FILES) {
                val file = File(target, name)
                file.parentFile?.mkdirs()
                file.writeBytes(Res.readBytes("files/richeditor/$name"))
            }
            dir = target
            target
        }
    }
}

actual fun webDocEditorSupported(): Boolean = true

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
actual fun WebDocEditor(title: String, initialJson: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val payload = remember(initialJson) { webDocEditorPayload(initialJson, colors, InfoDoc.MAX_JSON_CHARS) }
    val save by rememberUpdatedState(onSave)
    val dismiss by rememberUpdatedState(onDismiss)
    var page by remember { mutableStateOf<File?>(null) }
    LaunchedEffect(Unit) { page = AndroidEditorPage.get(context) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    Dialog(
        // Back goes through the page, which asks before dropping unsaved changes.
        onDismissRequest = { webView?.evaluateJavascript("window.NoctuEditor && NoctuEditor.requestClose()", null) },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            onDispose { }
        }
        Box(Modifier.fillMaxSize().background(colors.background)) {
            val dir = page ?: return@Box
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = true
                        settings.domStorageEnabled = false
                        settings.setSupportZoom(false)
                        webViewClient = object : WebViewClient() {
                            // Links in the text are never followed inside the editor.
                            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest) = true
                        }
                        val main = Handler(Looper.getMainLooper())
                        val view = this
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun postMessage(text: String) {
                                    main.post { onMessage(view, text, payload, save, dismiss) }
                                }
                            },
                            "NoctuAndroid",
                        )
                        loadUrl(File(dir, "index.html").toURI().toString())
                        webView = this
                    }
                },
            )
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                removeJavascriptInterface("NoctuAndroid")
                destroy()
            }
            webView = null
        }
    }
}

private fun onMessage(view: WebView, text: String, payload: String, save: (String) -> Unit, dismiss: () -> Unit) {
    val message = parseWebDocEditorMessage(text) ?: return
    when (message.type) {
        "ready" -> view.evaluateJavascript(webDocEditorLoadScript(payload), null)
        "save" -> message.doc?.let(InfoDoc::parse)?.let { save(it.toJson()) }
        "cancel" -> dismiss()
        "command" -> if (text.contains("\"paste\"")) {
            val clip = (view.context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip
            val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
            val html = item?.htmlText.orEmpty()
            val plain = item?.coerceToText(view.context)?.toString().orEmpty()
            view.evaluateJavascript(webDocEditorPasteScript(html, plain), null)
        }
    }
}
