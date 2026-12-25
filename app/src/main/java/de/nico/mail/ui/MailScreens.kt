package de.nico.mail.ui

import de.nico.mail.data.*
import de.nico.mail.domain.*

import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.text.format.Formatter
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

/** HTML ohne JavaScript; Netzwerkzugriff (Bilder, Zählpixel) erst auf Wunsch. */
@Composable
internal fun HtmlView(
    html: String, images: Boolean, dark: Boolean, onLink: (Uri) -> Unit, modifier: Modifier,
    onScroll: (y: Int, room: Int) -> Unit = { _, _ -> },
) {
    AndroidView(
        factory = { context ->
            MailWebView(context).apply {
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

                    // Bilder treffen nach und nach ein, deshalb zweimal nachmessen
                    override fun onPageFinished(view: WebView, url: String?) {
                        view.postDelayed({ fit() }, 250)
                        view.postDelayed({ fit() }, 1500)
                    }
                }
            }
        },
        update = { view ->
            view.onScroll = onScroll
            // Wie in Outlook: helle Mails werden farblich umgerechnet, Bilder bleiben erhalten
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(view.settings, dark)
            }
            view.setBackgroundColor(if (dark) android.graphics.Color.TRANSPARENT else android.graphics.Color.WHITE)
            val img = if (images) "data: https:" else "data:"
            // Fest gebaute Mails (z. B. 600 px) ganz zeigen und verkleinern statt abschneiden
            val fixed = Layout.fixedWidth(html)
            val screen = view.resources.configuration.screenWidthDp - 24
            val width = if (fixed != null && fixed + 24 > screen) (fixed + 24).toString() else "device-width"
            val head = "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src $img; style-src 'unsafe-inline'\">" +
                "<meta name=\"viewport\" content=\"width=$width, minimum-scale=0.1\"><style>body{margin:12px;overflow-wrap:break-word}pre{white-space:pre-wrap}img{max-width:100%;height:auto}</style>"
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

private class MailWebView(context: android.content.Context) : WebView(context) {
    var onScroll: (Int, Int) -> Unit = { _, _ -> }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        onScroll(t, computeVerticalScrollRange() - height)
    }

    /** Was trotzdem noch übersteht, herauszoomen. */
    fun fit() {
        val range = computeHorizontalScrollRange()
        if (width > 0 && range > width * 1.02f) zoomBy((width.toFloat() / range).coerceAtLeast(0.2f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReadScreen(model: AppModel, mail: Mail) {
    val context = LocalContext.current
    var expanded by remember(mail.key) { mutableStateOf(false) }
    var images by remember(mail.key) { mutableStateOf(false) }
    var light by remember(mail.key) { mutableStateOf(!model.settings.darkMails) }
    var link by remember { mutableStateOf<Uri?>(null) }
    var confirmUnsubscribe by remember { mutableStateOf(false) }
    val body = model.body(mail)
    val verdict = model.verdict(mail)
    val spam = mail.box == Mailbox.SPAM || mail.fromAddress.lowercase() in model.settings.blocked || verdict.risk == Risk.DANGER
    // Vertraute Absender: Bilder sofort, aber nie bei Spam
    val trusted = mail.fromAddress.lowercase() in model.settings.trusted
    val showImages = images || (trusted && !spam && verdict.risk == Risk.NONE)

    val plain = body?.let { b -> b.text.ifBlank { MailClient.stripHtml(b.html ?: "") } } ?: ""
    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    fun leave(action: () -> Unit) {
        model.back()
        action()
    }
    fun reply(forward: Boolean) {
        val quote = "\n\n\n--- " + (if (forward) "Weitergeleitete Nachricht" else "Ursprüngliche Nachricht") +
            " ---\nVon: ${mail.from} <${mail.fromAddress}>\nBetreff: ${mail.subject}\n\n" + plain.take(20000)
        val prefix = if (forward) "Fwd: " else "Re: "
        val subject = if (mail.subject.startsWith(prefix, true)) mail.subject else prefix + mail.subject
        val own = mail.box == Mailbox.SENT
        model.go(Screen.Compose(if (forward) "" else mail.fromAddress, subject, quote, if (own) "" else mail.account))
    }

    // Beim Runterscrollen rücken Absender und Betreff klein nach oben
    var collapsed by remember(mail.key) { mutableStateOf(false) }
    val room = with(LocalDensity.current) { 280.dp.roundToPx() }
    fun scrolled(y: Int, rest: Int) {
        if (!collapsed && y > 60 && rest > room) collapsed = true
        else if (collapsed && y <= 0) collapsed = false
    }
    val textScroll = rememberScrollState()
    LaunchedEffect(textScroll.value) { scrolled(textScroll.value, textScroll.maxValue) }
    val rich = body?.html != null && !spam

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ model.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
            if (collapsed) {
                Avatar(mail.from, mail.fromAddress, model.settings.logos && !spam, 34, trusted)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(
                        mail.subject, Modifier.basicMarquee(iterations = Int.MAX_VALUE, velocity = 28.dp),
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    )
                    Text(mail.from, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else Text(mail.box.label, Modifier.weight(1f).padding(start = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        HorizontalDivider(color = Line)
        AnimatedVisibility(!collapsed, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column {
                Text(
                    mail.subject, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    maxLines = if (expanded) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp).animateContentSize().clickable { expanded = !expanded },
                )
                ActionRow {
                    if (body?.unsubscribe != null && !spam) ActionButton(Icons.Outlined.UnsubscribeIcon, "Abmelden") { confirmUnsubscribe = true }
                    val event = body != null && !spam && (
                        body.attachments.any { "calendar" in it.type || it.name.endsWith(".ics", true) } ||
                            Events.looksLikeEvent(mail.subject, plain)
                        )
                    if (event) ActionButton(Icons.Outlined.CalendarMonth, "Kalender") { Calendars.add(context, mail.subject, "Aus Mail von ${mail.from}") }
                    ActionButton(Icons.Outlined.FolderIcon, "In Ordner") { model.assigning = listOf(mail) }
                    if (mail.box == Mailbox.SPAM) ActionButton(Icons.Outlined.Inbox, "Kein Spam") {
                        model.saveSettings(model.settings.copy(blocked = model.settings.blocked - mail.fromAddress.lowercase()))
                        leave { model.move(listOf(mail), Mailbox.INBOX) }
                    } else {
                        ActionButton(Icons.Outlined.Warning, "Spam") { leave { model.move(listOf(mail), Mailbox.SPAM) } }
                        ActionButton(Icons.Outlined.Block, "Blockieren") { leave { model.block(mail) } }
                    }
                }
                Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(mail.from, mail.fromAddress, model.settings.logos && !spam, trusted = trusted)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(mail.from, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(mail.fromAddress, color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(DateFormat.format("dd.MM.yyyy HH:mm", mail.date).toString(), color = Grey, fontSize = 12.sp)
                    }
                    if (rich) {
                        if (!showImages) IconButton({ images = true }) { Icon(Icons.Outlined.Image, "Bilder laden", tint = Green) }
                        IconButton({
                            if (trusted) images = false
                            model.trust(mail.fromAddress, !trusted)
                            model.notice = if (trusted) "Absender nicht mehr vertraut" else "Absender vertraut: Bilder laden immer"
                        }) {
                            Icon(
                                if (trusted) Icons.Filled.VerifiedUser else Icons.Outlined.VerifiedUser,
                                if (trusted) "Vertrauen beenden" else "Absender vertrauen", tint = if (trusted) Green else White,
                            )
                        }
                        IconButton({ light = !light }) {
                            Icon(if (light) Icons.Outlined.DarkMode else Icons.Outlined.LightMode, if (light) "Dunkel anzeigen" else "Hell anzeigen")
                        }
                    }
                }
                VerdictBanner(verdict) { model.trust(mail.fromAddress, true) }
                if (spam && verdict.risk == Risk.NONE) Text(
                    "Spam: Links sind deaktiviert und Bilder werden nicht geladen.",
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
            }
        }

        if (body == null) {
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(Modifier.weight(1f)) {}
        } else if (body.html != null && !spam) {
            HtmlView(
                body.html, showImages, !light, { link = it },
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp, vertical = 4.dp)
                    .panel(20, if (light) androidx.compose.ui.graphics.Color.White else Panel),
                ::scrolled,
            )
        } else {
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).panel(20).verticalScroll(textScroll)) {
                if (spam) Text(plain, Modifier.padding(16.dp)) else SelectionContainer { Text(plain, Modifier.padding(16.dp)) }
            }
        }

        // Schwebende Leiste; Antworten liegt rechts beim Daumen
        Row(Modifier.fillMaxWidth().padding(12.dp).panel(28).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ leave { model.move(listOf(mail), Mailbox.ARCHIVE) } }) { Icon(Icons.Outlined.Archive, "Archivieren") }
            IconButton({ leave { model.move(listOf(mail), Mailbox.TRASH) } }) { Icon(Icons.Outlined.Delete, "Löschen") }
            IconButton({ leave { model.markRead(listOf(mail), false) } }) { Icon(Icons.Outlined.MarkEmailUnread, "Ungelesen") }
            if (mail.box != Mailbox.DRAFTS && !spam) IconButton({ reply(true) }) { Icon(Icons.AutoMirrored.Outlined.Forward, "Weiterleiten") }
            Spacer(Modifier.weight(1f))
            if (mail.box == Mailbox.DRAFTS || !spam) {
                val draft = mail.box == Mailbox.DRAFTS
                Row(
                    Modifier.height(48.dp).clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Green, androidx.compose.ui.graphics.Color(0xFF7FB09A))))
                        .clickable { if (draft) model.go(Screen.Compose(mail.fromAddress, mail.subject, plain, mail.account)) else reply(false) }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (draft) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(20.dp), tint = Black)
                    Text(if (draft) "Weiter schreiben" else "Antworten", Modifier.padding(start = 8.dp), color = Black, fontWeight = FontWeight.Bold)
                }
            }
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
