package de.nico.mail

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.sqrt

@Composable
private fun OnShake(enabled: Boolean, action: () -> Unit) {
    val context = LocalContext.current
    DisposableEffect(enabled) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        var last = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                val force = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                // Nur kräftiges Schütteln zählt
                if (force > 2.5f && now - last > 1000) {
                    last = now
                    action()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (enabled) {
            manager.registerListener(
                listener, manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_UI,
            )
        }
        onDispose { manager.unregisterListener(listener) }
    }
}

private fun scramble(text: String) = text.map { if (it.isLetterOrDigit()) "ɐqɔpǝɟƃɥᴉɾʞlɯuodbɹsʇnʌʍxʎz".random() else it }
    .joinToString("").reversed()

/** HTML ohne JavaScript; Netzwerkzugriff (Bilder, Zählpixel) erst auf Wunsch. */
@Composable
private fun HtmlView(html: String, images: Boolean, onLink: (Uri) -> Unit, modifier: Modifier) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (request.hasGesture()) onLink(request.url)
                        return true
                    }
                }
            }
        },
        update = { view ->
            val img = if (images) "data: https:" else "data:"
            val csp = "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src $img; style-src 'unsafe-inline'\">"
            val page = csp + html
            if (view.tag != page) {
                view.tag = page
                view.settings.blockNetworkLoads = !images
                view.loadDataWithBaseURL(null, page, "text/html", "UTF-8", null)
            }
        },
        onRelease = { it.destroy() },
        modifier = modifier,
    )
}

@Composable
fun ReadScreen(model: AppModel, mail: Mail) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var images by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(false) }
    var link by remember { mutableStateOf<Uri?>(null) }
    val body = model.body
    OnShake(model.settings.shake) { hidden = !hidden }

    Column(Modifier.fillMaxSize()) {
        Header("") { model.screen = Screen.Inbox }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(
                mail.subject, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                maxLines = if (expanded) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { expanded = !expanded },
            )
            Text("${mail.from} <${mail.fromAddress}>", color = Grey, fontSize = 13.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    { model.screen = Screen.Compose(mail.fromAddress, "Re: ${mail.subject}") },
                    { Text("Antworten") },
                )
                AssistChip({ model.markRead(mail, false); model.screen = Screen.Inbox }, { Text("Ungelesen") })
                AssistChip({ model.act(mail, SwipeAction.TRASH); model.screen = Screen.Inbox }, { Text("Löschen") })
                AssistChip({ model.act(mail, SwipeAction.ARCHIVE); model.screen = Screen.Inbox }, { Text("Archivieren") })
                if (body?.html != null && !images) AssistChip({ images = true }, { Text("Bilder laden") })
            }
            body?.attachments?.forEach { Text("📎 $it", color = Green, fontSize = 13.sp) }
            if (hidden) AssistChip({ hidden = false }, { Text("Inhalt ausgeblendet · anzeigen") })
        }
        if (body == null) {
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        } else if (body.html != null && !hidden) {
            HtmlView(body.html, images, { link = it }, Modifier.fillMaxWidth().weight(1f))
        } else {
            val text = body.text.ifBlank { body.html?.replace(Regex("<[^>]*>"), " ") ?: "" }
            val shown = remember(text, hidden) { if (hidden) scramble(text) else text }
            SelectionContainer(Modifier.weight(1f)) {
                Text(shown, Modifier.verticalScroll(rememberScrollState()).padding(16.dp))
            }
        }
    }

    // Links nie direkt öffnen, sondern erst die echte Adresse zeigen
    link?.let { uri ->
        AlertDialog(
            onDismissRequest = { link = null },
            title = { Text("Link öffnen?") },
            text = { Text(uri.toString().take(500)) },
            confirmButton = {
                TextButton({
                    if (uri.scheme in listOf("http", "https")) {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    } else if (uri.scheme == "mailto") {
                        model.screen = Screen.Compose(uri.schemeSpecificPart.substringBefore('?'))
                    }
                    link = null
                }) { Text("Öffnen") }
            },
            dismissButton = { TextButton({ link = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
fun ComposeScreen(model: AppModel, start: Screen.Compose) {
    var from by rememberSaveable { mutableStateOf(model.accounts.first().email) }
    var to by rememberSaveable { mutableStateOf(start.to) }
    var subject by rememberSaveable { mutableStateOf(start.subject) }
    var text by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Header("Neue Mail") { model.screen = Screen.Inbox }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            model.accounts.forEach { FilterChip(from == it.email, { from = it.email }, { Text(it.email) }) }
        }
        Field("An", to) { to = it }
        Field("Betreff", subject) { subject = it }
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().weight(1f), label = { Text("Nachricht") })
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(
            { model.send(from, to.trim(), subject, text) },
            Modifier.fillMaxWidth().padding(bottom = 12.dp), enabled = to.contains('@') && !model.busy,
        ) { Text("Senden") }
    }
}
