package de.nico.mail.core.designsystem

import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

/**
 * Zeigt eine riesige Seite aus einer Datei: Die App hält sie nie im Speicher, das Zeichnen macht
 * der abgeschottete Anzeige-Prozess. [load] baut die Datei und liefert null, wenn es nicht klappt.
 */
@Composable
fun FullTextDialog(load: suspend () -> File?, close: () -> Unit) = Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
    var file by remember { mutableStateOf<File?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { load().let { if (it == null) failed = true else file = it } }
    Surface(Modifier.fillMaxSize()) {
        Column {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(close) { Icon(Icons.Outlined.Close, "Schließen") }
                Text("Ganzer Text", fontSize = 16.sp)
            }
            val page = file
            when {
                failed -> Text("Der Text ist zu groß für die Anzeige oder konnte nicht geladen werden. Speichere ihn als Datei.", Modifier.padding(16.dp))
                page == null -> Column {
                    LoadingBar()
                    Text("Der ganze Text wird geladen. Das kann dauern.", Modifier.padding(16.dp))
                }
                else -> Box(Modifier.fillMaxSize()) {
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
                                loadUrl(android.net.Uri.fromFile(page).toString())
                            }
                        },
                        onRelease = { it.destroy() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
