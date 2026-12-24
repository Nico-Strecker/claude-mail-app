package de.nico.mail.ui

import de.nico.mail.data.*
import de.nico.mail.domain.*

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.text.format.DateFormat
import android.text.format.Formatter
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Unsubscribe as UnsubscribeIcon
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import kotlin.math.sqrt

@Composable
private fun OnShake(enabled: Boolean, action: () -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(action)
    DisposableEffect(enabled) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        var last = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val force = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                // Nur kräftiges Schütteln zählt
                if (force > 2.5f && now - last > 1000) {
                    last = now
                    latest()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (enabled) {
            manager.registerListener(listener, manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER), SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { manager.unregisterListener(listener) }
    }
}

private fun scramble(text: String) = text.map { if (it.isLetterOrDigit()) "ɐqɔpǝɟƃɥᴉɾʞlɯuodbɹsʇnʌʍxʎz".random() else it }
    .joinToString("").reversed()

/** HTML ohne JavaScript; Netzwerkzugriff (Bilder, Zählpixel) erst auf Wunsch. */
@Composable
internal fun HtmlView(html: String, images: Boolean, dark: Boolean, onLink: (Uri) -> Unit, modifier: Modifier) {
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
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (request.hasGesture()) onLink(request.url)
                        return true
                    }
                }
            }
        },
        update = { view ->
            // Wie in Outlook: helle Mails werden farblich umgerechnet, Bilder bleiben erhalten
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, dark)
            }
            view.setBackgroundColor(if (dark) android.graphics.Color.TRANSPARENT else android.graphics.Color.WHITE)
            val img = if (images) "data: https:" else "data:"
            val head = "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src $img; style-src 'unsafe-inline'\">" +
                "<meta name=\"viewport\" content=\"width=device-width\"><style>body{margin:14px;overflow-wrap:anywhere}img{max-width:100%;height:auto}</style>"
            // Weiterleitungen per meta refresh entfernen
            val page = (if (dark) "<!--dunkel-->" else "") + head + html.replace(Regex("(?i)<meta[^>]+http-equiv[^>]*>"), "")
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
    var expanded by remember(mail.key) { mutableStateOf(false) }
    var images by remember(mail.key) { mutableStateOf(false) }
    var light by remember(mail.key) { mutableStateOf(!model.settings.darkMails) }
    var hidden by remember(mail.key) { mutableStateOf(false) }
    var link by remember { mutableStateOf<Uri?>(null) }
    var confirmUnsubscribe by remember { mutableStateOf(false) }
    val body = model.body(mail)
    val spam = mail.box == Mailbox.SPAM || mail.fromAddress.lowercase() in model.settings.blocked
    // Vertraute Absender: Bilder sofort, aber nie bei Spam
    val trusted = mail.fromAddress.lowercase() in model.settings.trusted
    val showImages = images || (trusted && !spam)
    OnShake(model.settings.shake) { hidden = !hidden }

    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    fun leave(action: () -> Unit) {
        model.back()
        action()
    }
    val plain = body?.let { b -> b.text.ifBlank { MailClient.stripHtml(b.html ?: "") } } ?: ""
    fun reply(forward: Boolean) {
        val quote = "\n\n\n--- " + (if (forward) "Weitergeleitete Nachricht" else "Ursprüngliche Nachricht") +
            " ---\nVon: ${mail.from} <${mail.fromAddress}>\nBetreff: ${mail.subject}\n\n" + plain.take(20000)
        val prefix = if (forward) "Fwd: " else "Re: "
        val subject = if (mail.subject.startsWith(prefix, true)) mail.subject else prefix + mail.subject
        val own = mail.box == Mailbox.SENT
        model.go(Screen.Compose(if (forward) "" else mail.fromAddress, subject, quote, if (own) "" else mail.account))
    }

    Column(Modifier.fillMaxSize()) {
        Header(mail.box.label, { model.back() })
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(
                mail.subject, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                maxLines = if (expanded) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().animateContentSize().clickable { expanded = !expanded },
            )
        }
        ActionRow {
            if (body?.unsubscribe != null && !spam) ActionButton(Icons.Outlined.UnsubscribeIcon, "Abmelden") { confirmUnsubscribe = true }
            if (!spam) ActionButton(Icons.Outlined.CalendarMonth, "Kalender") { Calendars.add(context, mail.subject, "Aus Mail von ${mail.from}") }
            ActionButton(Icons.Outlined.FolderIcon, "In Ordner") { model.assigning = listOf(mail) }
            if (mail.box == Mailbox.SPAM) ActionButton(Icons.Outlined.Inbox, "Kein Spam") {
                model.saveSettings(model.settings.copy(blocked = model.settings.blocked - mail.fromAddress.lowercase()))
                leave { model.move(listOf(mail), Mailbox.INBOX) }
            } else {
                ActionButton(Icons.Outlined.Warning, "Spam") { leave { model.move(listOf(mail), Mailbox.SPAM) } }
                ActionButton(Icons.Outlined.Block, "Blockieren") { leave { model.block(mail) } }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(mail.from, mail.fromAddress, model.settings.logos && !spam)
            Column(Modifier.padding(start = 10.dp)) {
                Text(mail.from, fontWeight = FontWeight.Bold)
                Text(mail.fromAddress, color = Grey, fontSize = 13.sp)
                Text(DateFormat.format("dd.MM.yyyy HH:mm", mail.date).toString(), color = Grey, fontSize = 12.sp)
            }
        }
        if (spam) Text(
            "Verdacht auf Spam: Links sind deaktiviert und Bilder werden nicht geladen.",
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel(12).padding(12.dp), color = White, fontSize = 13.sp,
        )
        // Anhänge immer oben
        if (body != null && body.attachments.isNotEmpty() && !spam) {
            ActionRow {
                body.attachments.forEach { a ->
                    ActionButton(Icons.Outlined.AttachFile, "${a.name.take(28)} · ${Formatter.formatShortFileSize(context, a.size.toLong())}") {
                        model.attachment(mail, a) { bytes ->
                            runCatching { openAttachment(context, a, bytes) }.onFailure { model.error = "Keine App zum Öffnen gefunden" }
                        }
                    }
                }
                ActionButton(Icons.Outlined.Download, "Alle speichern") { model.saveAll(mail, body.attachments) }
            }
        }
        if (body?.html != null && !spam && !hidden) ActionRow {
            ActionButton(
                if (light) Icons.Outlined.DarkMode else Icons.Outlined.LightMode, if (light) "Dunkel" else "Hell",
            ) { light = !light }
            if (!showImages) {
                ActionButton(Icons.Outlined.Image, "Bilder laden") { images = true }
                ActionButton(Icons.Outlined.VerifiedUser, "Absender vertrauen") { model.trust(mail.fromAddress, true) }
            } else if (trusted) {
                ActionButton(Icons.Outlined.VerifiedUser, "Vertraut · beenden") {
                    images = false
                    model.trust(mail.fromAddress, false)
                }
            }
        }
        if (hidden) ActionRow { AssistChip({ hidden = false }, { Text("Inhalt ausgeblendet · anzeigen") }) }

        if (body == null) {
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(Modifier.weight(1f)) {}
        } else if (body.html != null && !hidden && !spam) {
            HtmlView(
                body.html, showImages, !light, { link = it },
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp, vertical = 4.dp)
                    .panel(20, if (light) androidx.compose.ui.graphics.Color.White else Panel),
            )
        } else {
            val shown = remember(plain, hidden) { if (hidden) scramble(plain) else plain }
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).panel(20).verticalScrollable()) {
                if (spam) Text(shown, Modifier.padding(16.dp)) else SelectionContainer { Text(shown, Modifier.padding(16.dp)) }
            }
        }

        // Schwebende Antwortleiste
        Row(Modifier.fillMaxWidth().padding(12.dp).panel(28), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (mail.box == Mailbox.DRAFTS) {
                TextButton({ model.go(Screen.Compose(mail.fromAddress, mail.subject, plain, mail.account)) }) { Text("Weiter schreiben") }
            } else if (!spam) {
                IconButton({ reply(false) }) { Icon(Icons.AutoMirrored.Outlined.Reply, "Antworten", tint = Green) }
                IconButton({ reply(true) }) { Icon(Icons.AutoMirrored.Outlined.Forward, "Weiterleiten") }
            }
            IconButton({ leave { model.markRead(listOf(mail), false) } }) { Icon(Icons.Outlined.MarkEmailUnread, "Ungelesen") }
            IconButton({ leave { model.move(listOf(mail), Mailbox.TRASH) } }) { Icon(Icons.Outlined.Delete, "Löschen") }
            IconButton({ leave { model.move(listOf(mail), Mailbox.ARCHIVE) } }) { Icon(Icons.Outlined.Archive, "Archivieren") }
        }
    }

    // Links nie direkt öffnen, sondern erst die echte Adresse zeigen
    link?.let { uri ->
        AlertDialog(
            onDismissRequest = { link = null },
            title = { Text("Dieser Link führt zu") },
            text = { Column(Modifier.widthIn(max = 400.dp).verticalScrollable()) { Text("${uri.host ?: ""}\n\n${uri.toString().take(500)}") } },
            confirmButton = {
                TextButton({
                    when (uri.scheme?.lowercase()) {
                        "http", "https" -> openUrl(uri.toString())
                        "mailto" -> model.go(Screen.Compose(uri.schemeSpecificPart.substringBefore('?')))
                    }
                    link = null
                }) { Text("Öffnen") }
            },
            dismissButton = { TextButton({ link = null }) { Text("Abbrechen") } },
        )
    }
    if (confirmUnsubscribe && body?.unsubscribe != null) {
        AlertDialog(
            onDismissRequest = { confirmUnsubscribe = false },
            title = { Text("Abmelden?") },
            text = { Text("Von ${mail.fromAddress} abmelden.") },
            confirmButton = {
                TextButton({
                    confirmUnsubscribe = false
                    model.unsubscribe(mail, body.unsubscribe, body.oneClick, ::openUrl)
                }) { Text("Abmelden") }
            },
            dismissButton = { TextButton({ confirmUnsubscribe = false }) { Text("Abbrechen") } },
        )
    }
}
