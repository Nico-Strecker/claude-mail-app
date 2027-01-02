package de.nico.mail.core.designsystem

import de.nico.mail.core.model.Mail
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

/**
 * Blättert durch einen riesigen Text aus Dateien: Angezeigt wird immer nur eine kleine Seite.
 * [load] baut die Seiten und liefert null, wenn es nicht klappt.
 */
@Composable
fun FullTextDialog(load: suspend () -> List<File>?, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    var pages by remember { mutableStateOf<List<File>?>(null) }
    var index by remember { mutableStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { load().let { if (it == null) failed = true else pages = it } }
    Surface(Modifier.fillMaxSize()) {
        Column {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(close) { Icon(Icons.Outlined.Close, "Schließen") }
                Text("Ganzer Text", fontSize = 16.sp)
            }
            val all = pages
            when {
                failed -> Text("Der Text konnte nicht geladen werden. Über das Menü der Mail kannst du sie exportieren.", Modifier.padding(16.dp))
                all == null -> Column {
                    LoadingBar()
                    Text("Der ganze Text wird geladen. Das kann dauern.", Modifier.padding(16.dp))
                }
                else -> Column(Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = false
                                settings.blockNetworkLoads = true
                                settings.allowContentAccess = false
                                // Nur für die selbst gebaute, entschärfte Datei
                                settings.allowFileAccess = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                showScrollbar()
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                        failed = true
                                        return true
                                    }
                                }
                            }
                        },
                        update = { view ->
                            val url = android.net.Uri.fromFile(all[index]).toString()
                            if (view.tag != url) {
                                view.tag = url
                                view.loadUrl(url)
                            }
                        },
                        onRelease = { it.destroy() },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ index-- }, enabled = index > 0) { Text("Zurück") }
                        Text("Seite ${index + 1} von ${all.size}", Modifier.weight(1f), fontSize = 14.sp, textAlign = TextAlign.Center)
                        TextButton({ index++ }, enabled = index < all.size - 1) { Text("Weiter") }
                    }
                }
            }
        }
    }
}
