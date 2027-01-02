package de.nico.mail.thread.ui

import de.nico.mail.core.designsystem.tint
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.calendar.domain.EventTime
import de.nico.mail.core.designsystem.senderName
import de.nico.mail.core.designsystem.Shield
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ExpandLess
import de.nico.mail.core.domain.Links
import java.time.ZoneId
import java.time.Instant
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.animation.expandHorizontally
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import de.nico.mail.core.domain.Unsubscribe
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material3.MaterialTheme
import de.nico.mail.core.model.Attachment
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import android.content.ClipData
import de.nico.mail.core.domain.Detect
import androidx.compose.material.icons.outlined.ContentCopy
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Unsubscribe as UnsubscribeIcon
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import de.nico.mail.App
import de.nico.mail.AppModel
import de.nico.mail.Screen
import de.nico.mail.core.data.AccountImages
import de.nico.mail.core.data.Calendars
import de.nico.mail.core.data.showRoute
import de.nico.mail.core.designsystem.ActionButton
import de.nico.mail.core.designsystem.Avatar
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.HeaderScroller
import de.nico.mail.core.designsystem.HtmlView
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.LoadHint
import de.nico.mail.core.designsystem.LoadingBar
import de.nico.mail.core.designsystem.Orange
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.core.designsystem.Red
import de.nico.mail.core.designsystem.SlowHint
import de.nico.mail.core.designsystem.VerdictBanner
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.Yellow
import de.nico.mail.core.designsystem.imageVersion
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.designsystem.verticalScrollable
import de.nico.mail.core.domain.Events
import de.nico.mail.core.domain.Html
import de.nico.mail.calendar.domain.Places
import de.nico.mail.core.domain.Risk
import de.nico.mail.core.domain.Spam
import de.nico.mail.core.model.Body
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.network.MailClient
import de.nico.mail.core.storage.openAttachment
import de.nico.mail.thread.ui.printPdf
import de.nico.mail.core.designsystem.FullTextDialog

/** [note] ist ein kurzer Hinweis zum Knopf; er bekommt dann einen orangen Punkt. */
private class Action(val icon: ImageVector, val label: String, val tint: Color = Color.Unspecified, val note: String? = null, val run: () -> Unit)

/** Beschrifteter kleiner Knopf rechts neben dem Absender. */
@Composable
private fun SideButton(action: Action) = Row(
    Modifier.width(132.dp).height(if (action.note == null) 32.dp else 42.dp).clip(CircleShape).background(Panel).border(1.dp, Line, CircleShape)
        .clickable(onClick = action.run).padding(horizontal = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box {
        Icon(action.icon, null, Modifier.size(15.dp), tint = if (action.tint == Color.Unspecified) White else action.tint)
        if (action.note != null) Box(Modifier.align(Alignment.TopEnd).offset(3.dp, (-2).dp).size(6.dp).clip(CircleShape).background(Orange))
    }
    Column(Modifier.padding(start = 6.dp)) {
        Text(action.label, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1)
        action.note?.let { Text(it, color = Grey, fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1) }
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
    var askFull by remember(mail.key) { mutableStateOf(false) }
    var showFull by remember(mail.key) { mutableStateOf(false) }
    if (showFull) FullTextDialog({ model.fullText(mail, !light) }) { showFull = false; model.dropFullText() }
    if (askFull) AlertDialog(
        onDismissRequest = { askFull = false },
        title = { Text("Trotzdem alles laden?") },
        text = {
            Text(
                "Diese Mail ist ungewöhnlich groß (${"%.0f".format(mail.size / 1_048_576.0)} MB). Das kann passieren:\n\n" +
                    "• Das Laden verbraucht Datenvolumen und Akku.\n" +
                    "• Das Laden kann lange dauern.\n" +
                    "• Der Text wird in Seiten geteilt.\n\n" +
                    "So große Mails sind oft Spam. Du siehst nur reinen Text, ohne Links und Bilder. " +
                    "Beim Schließen wird die Zwischendatei gelöscht.",
            )
        },
        confirmButton = { TextButton({ askFull = false; showFull = true }) { Text("Trotzdem laden", color = Red) } },
        dismissButton = { TextButton({ askFull = false }) { Text("Abbrechen") } },
    )
    var confirmUnsubscribe by remember { mutableStateOf(false) }
    var sender by remember { mutableStateOf(false) }
    var details by remember(mail.key) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val body = model.body(mail)
    val verdict = model.verdict(mail)
    val address = mail.fromAddress.lowercase()
    val spam = mail.box == Mailbox.SPAM || address in model.settings.blocked || verdict.risk == Risk.DANGER
    val trusted = address in model.settings.trusted
    // Vertraute Absender: Bilder sofort, aber nie bei Spam
    val showImages = images || (trusted && !spam && verdict.risk == Risk.NONE)
    // Gibt es beide Fassungen, darf man wählen; Spam zeigt immer nur Text
    var asText by remember(mail.key) { mutableStateOf(false) }
    val both = !spam && body?.html != null && body.text.isNotBlank() && !MailClient.onlyHtml(body.text)
    val rich = body?.html != null && !spam && !asText

    val plain = remember(body) { body?.let { b -> b.text.ifBlank { MailClient.stripHtml(b.html ?: "") } } ?: "" }
    val page = remember(body, spam, asText) {
        when {
            body == null -> null
            body.html != null && !spam && !asText -> body.html
            // Reiner Text (und alles aus Spam) ohne Links und Bilder
            else -> "<div style='white-space:pre-wrap;font-family:sans-serif;color:#222;background:#fff'>" + Html.of(plain, emptyMap(), links = !spam).replace("<br>", "\n") + "</div>"
        }
    }
    // Einmalcode der Mail zum Kopieren, nur wenn nichts an ihr verdächtig ist
    val code = remember(mail.key, plain, spam, verdict.risk) {
        if (spam || verdict.risk != Risk.NONE) null
        else Detect.code(mail.subject, (if (MailClient.onlyHtml(plain)) MailClient.stripHtml(body?.html.orEmpty()) else plain.ifBlank { mail.preview }).take(2000))
    }
    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    // "Kein Spam" verschiebt erst beim Verlassen: so bleibt man in der Mail
    var rescue by remember(mail.key) { mutableStateOf(false) }
    DisposableEffect(mail.key) { onDispose { if (rescue) model.move(listOf(mail), Mailbox.INBOX) } }
    val inSpam = mail.box == Mailbox.SPAM && !rescue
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

    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.setAccountImage(AccountImages.sender(address), uri)
    }

    // Im Gesendet-Ordner steht in der Liste der Empfänger, abgeschickt hat das eigene Konto
    val own = mail.box == Mailbox.SENT || mail.box == Mailbox.DRAFTS
    val to = body?.to.orEmpty().ifBlank { if (own) mail.fromAddress else mail.account }

    // Viele Versender tragen als Namen nur ihre Adresse ein; dann reicht sie einmal
    val nameIsAddress = mail.from.trim().trim('"', '\'').let { it.isEmpty() || it.equals(mail.fromAddress.trim(), true) }

    // Darstellung-Knöpfe: je nach Einstellung neben dem Absender oder im Menü
    val view = buildList {
        if (rich && !showImages) add("images" to Action(Icons.Outlined.Image, "Bilder laden", Green) { images = true })
        add("trust" to Action(Icons.Outlined.VerifiedUser, if (trusted) "Vertraut" else "Vertrauen", if (trusted) Green else Color.Unspecified) {
            if (trusted) images = false
            model.trust(mail.fromAddress, !trusted)
            model.notice = if (trusted) "Absender nicht mehr vertraut" else "Absender vertraut: Bilder laden immer"
        })
        // Wir dunkeln trotzdem ab, sagen es aber, falls etwas schlecht lesbar ist
        val wish = if (rich && !light && de.nico.mail.core.designsystem.Layout.lightOnly(body?.html.orEmpty())) "Absender: nur hell" else null
        add("dark" to Action(if (light) Icons.Outlined.DarkMode else Icons.Outlined.LightMode, if (light) "Dunkel" else "Hell", note = wish) { light = !light })
    }
    val (inMenu, beside) = view.partition { it.first in model.settings.inMenu }

    // Kopf wandert mit dem Finger nach oben; die Mail darunter behält ihre Größe
    var hidden by remember(mail.key) { mutableFloatStateOf(0f) }
    var headerHeight by remember { mutableIntStateOf(0) }
    val collapsed by remember { derivedStateOf { headerHeight > 0 && hidden > headerHeight * 0.6f } }
    val scope = rememberCoroutineScope()
    val scroller = remember(mail.key) {
        HeaderScroller(
            consume = { dy ->
                val next = (hidden + dy).coerceIn(0f, headerHeight.toFloat())
                (next - hidden).also { hidden = next }
            },
            settle = { open ->
                scope.launch {
                    androidx.compose.animation.core.animate(hidden, if (open) 0f else headerHeight.toFloat()) { value, _ -> hidden = value }
                }
            },
            offset = { if (hidden <= 0f) 0 else if (hidden >= headerHeight) 1 else -1 },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ model.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
            if (collapsed) {
                Avatar(mail.from, mail.fromAddress, model.settings.logos && !spam, 34, contact = !spam && verdict.risk == Risk.NONE)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(
                        mail.subject,
                        if (model.settings.marquee) Modifier.basicMarquee(iterations = Int.MAX_VALUE, velocity = 28.dp) else Modifier,
                        fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Shield(verdict.risk, Modifier.padding(end = 3.dp).size(13.dp), trusted = model.trustedSender(mail))
                        Text(senderName(mail.from, mail.fromAddress), color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else Text(mail.box.label, Modifier.weight(1f).padding(start = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Box {
                var exporting by remember { mutableStateOf(false) }
                IconButton({ exporting = false; menu = true }) { Icon(Icons.Outlined.MoreVert, "Mehr") }
                DropdownMenu(menu, { menu = false }) {
                    @Composable
                    fun item(a: Action) = DropdownMenuItem(
                        { Text(a.label) }, { menu = false; a.run() },
                        leadingIcon = { Icon(a.icon, null, tint = if (a.tint == Color.Unspecified) White else a.tint) },
                    )
                    if (exporting) {
                        item(Action(Icons.Outlined.Email, "Mail-Datei (.eml)") { model.exportOriginal(mail) })
                        item(Action(Icons.Outlined.PictureAsPdf, "Als PDF") {
                            model.exportHtml(mail, "pdf") { name, html ->
                                runCatching { printPdf(context, name, html) }.onFailure { model.fail("Drucken ist auf diesem Gerät nicht möglich") }
                            }
                        })
                        item(Action(Icons.Outlined.Code, "Als HTML") { model.exportHtml(mail, "html", model::saveHtml) })
                        return@DropdownMenu
                    }
                    // Gruppen: Ansicht, Ablegen und Logo, Spam, ganz unten Debug
                    if (inMenu.isNotEmpty()) {
                        inMenu.forEach { (_, a) -> item(if (a.note == null) a else Action(a.icon, "${a.label} · ${a.note}", a.tint, run = a.run)) }
                        HorizontalDivider(color = Line)
                    }
                    if (both) item(Action(Icons.Outlined.Description, if (asText) "HTML-Ansicht" else "Textansicht") { asText = !asText })
                    if (!model.filteredBy(address)) item(Action(Icons.Outlined.PersonSearch, "Mehr vom Absender") { model.moreFrom(address) })
                    item(Action(Icons.Outlined.FolderIcon, "In Ordner") { model.assigning = listOf(mail) })
                    DropdownMenuItem(
                        { Text("Exportieren  ›") }, { exporting = true },
                        leadingIcon = { Icon(Icons.Outlined.FileDownload, null, tint = White) },
                    )
                    item(Action(Icons.Outlined.AddPhotoAlternate, "Eigenes Logo wählen") { pickLogo.launch("image/*") })
                    if (imageVersion >= 0 && AccountImages.load(context, AccountImages.sender(address)) != null) {
                        item(Action(Icons.Outlined.Delete, "Eigenes Logo entfernen") { model.setAccountImage(AccountImages.sender(address), null) })
                    }
                    HorizontalDivider(color = Line)
                    if (inSpam) item(Action(Icons.Outlined.Inbox, "Kein Spam", Green) {
                        model.saveSettings(model.settings.copy(blocked = model.settings.blocked - address, suspects = model.settings.suspects - address))
                        rescue = true
                        model.notice = "Kommt in den Posteingang"
                    }) else {
                        val marked = address in model.settings.suspects
                        item(Action(Icons.Outlined.GppMaybe, if (marked) "Markierung entfernen" else "Vermutlich Spam", Yellow) { model.suspect(address, !marked); if (marked) model.forgetSpam(listOf(mail)) else model.noteSpam(listOf(mail), "Vermutlich Spam") })
                        item(Action(Icons.Outlined.GppBad, "Spam", Red) { rescue = false; leave { model.move(listOf(mail), Mailbox.SPAM) } })
                        item(Action(Icons.Outlined.Block, "Blockieren", Red) { rescue = false; leave { model.block(mail) } })
                    }
                    HorizontalDivider(color = Line)
                    item(Action(Icons.Outlined.BugReport, "Debug") { model.go(Screen.InsightMail(mail)) })
                }
            }
        }
        HorizontalDivider(color = Line)

        val header: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().background(Black)) {
                Text(
                    mail.subject, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    maxLines = if (expanded) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().animateContentSize().clickable { expanded = !expanded }.padding(start = 16.dp, end = 16.dp, top = 10.dp),
                )
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { sender = true }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(
                            mail.from, mail.fromAddress, model.settings.logos && !spam, contact = !spam && verdict.risk == Risk.NONE,
                        )
                        Column(Modifier.padding(start = 10.dp, end = 6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Shield(verdict.risk, Modifier.padding(end = 4.dp).size(16.dp), trusted = model.trustedSender(mail))
                                if (!nameIsAddress) Text(senderName(mail.from, mail.fromAddress), fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Text(mail.fromAddress, color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(DateFormat.format("dd.MM.yyyy HH:mm", mail.date).toString(), color = Grey, fontSize = 12.sp)
                            Row(
                                Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Empfänger zeigen") { details = !details },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("an $to", Modifier.weight(1f, fill = false), color = Green, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(if (details) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.size(18.dp), tint = Green)
                            }
                        }
                    }
                    // "Bilder laden" als unterster Knopf, am nächsten an der Mail
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { beside.sortedBy { it.first == "images" }.forEach { SideButton(it.second) } }
                }
                if (details) SelectionContainer {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth().panel(14).padding(12.dp)) {
                        listOf(
                            "Von" to if (own) mail.account else mail.fromAddress,
                            "An" to to,
                            "Cc" to body?.cc.orEmpty(),
                            "Postfach" to mail.account,
                        ).filter { it.second.isNotBlank() }.forEach { (name, value) ->
                            Row(Modifier.padding(vertical = 2.dp)) {
                                Text(name, Modifier.width(72.dp), color = Grey, fontSize = 13.sp)
                                Text(value, Modifier.weight(1f), fontSize = 13.sp)
                            }
                        }
                    }
                }
                VerdictBanner(
                    verdict,
                    trust = {
                        model.suspect(address, false)
                        model.forgetSpam(listOf(mail))
                        model.trust(mail.fromAddress, true)
                        // Aus dem Spam-Ordner zurück in den Posteingang
                        if (mail.box == Mailbox.SPAM) rescue = true
                    },
                    // Nur verschieben: Blockieren ist eine eigene, ausdrückliche Aktion im Menü
                    // Im Spam-Ordner gibt es nichts zu verschieben: dort wird aus der Vermutung ein festes Urteil
                    spam = when {
                        verdict.confirmed || (inSpam && verdict.risk == Risk.DANGER) -> null
                        inSpam -> ({ model.noteSpam(listOf(mail), "Spam") })
                        else -> ({ rescue = false; leave { model.move(listOf(mail), Mailbox.SPAM) } })
                    },
                )
                if (address in model.settings.blocked) Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().panel(12).padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Du hast diesen Absender blockiert.", Modifier.weight(1f), fontSize = 13.sp)
                    TextButton({ model.unblock(address) }) { Text("Freigeben") }
                } else if (spam && verdict.risk == Risk.NONE) Text(
                    "Spam: Links sind deaktiviert und Bilder werden nicht geladen.",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().panel(12).padding(12.dp), color = White, fontSize = 13.sp,
                )
                if (body?.cut == true) Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().panel(12).padding(start = 12.dp, end = 4.dp, top = 10.dp),
                ) {
                    Text("Große Mail: Der Text ist gekürzt.", fontSize = 13.sp)
                    TextButton({ askFull = true }, Modifier.align(Alignment.End)) { Text("Trotzdem laden", color = Red) }
                }
                if (body != null && !spam) AttachmentBar(model, mail, body, plain, code) { confirmUnsubscribe = true }
            }
        }

        Layout(
            content = {
                Box { header() }
                Box(Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 4.dp)) {
                    if (page == null) {
                        if (model.busy) Column {
                            LoadingBar()
                            SlowHint()
                        } else LoadHint("Die Mail konnte nicht geladen werden.") { model.fetch(mail) }
                    } else HtmlView(
                        page, rich && showImages, !light,
                        {
                            // Vertraut, echt und unauffällig: ohne Rückfrage öffnen
                            val direct = trusted && !spam && verdict.risk == Risk.NONE && !mail.dmarcFail && !mail.unverified &&
                                !mail.brokenSignature && Links.plain(it.toString())
                            if (direct) openUrl(it.toString()) else link = it
                        },
                        Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .background(if (light) Color.White else Panel),
                        scroller,
                    )
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
        ) { (top, content), c ->
            val head = top.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            headerHeight = head.height
            val rest = content.measure(Constraints.fixed(c.maxWidth, c.maxHeight))
            layout(c.maxWidth, c.maxHeight) {
                val y = -hidden.toInt().coerceIn(0, head.height)
                rest.place(0, head.height + y)
                head.place(0, y)
            }
        }

        // Schwebende Leiste; Antworten liegt rechts beim Daumen
        Row(Modifier.fillMaxWidth().padding(12.dp).panel(28).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ rescue = false; leave { model.move(listOf(mail), Mailbox.ARCHIVE) } }) { Icon(Icons.Outlined.Archive, "Archivieren") }
            IconButton({ rescue = false; leave { model.move(listOf(mail), Mailbox.TRASH) } }) { Icon(Icons.Outlined.Delete, "Löschen") }
            IconButton({ leave { model.markRead(listOf(mail), false) } }) { Icon(Icons.Outlined.MarkEmailUnread, "Ungelesen") }
            if (mail.box != Mailbox.DRAFTS && !spam) IconButton({ reply(true) }) { Icon(Icons.AutoMirrored.Outlined.Forward, "Weiterleiten") }
            Spacer(Modifier.weight(1f))
            if (mail.box == Mailbox.DRAFTS || !spam) {
                val draft = mail.box == Mailbox.DRAFTS
                Row(
                    Modifier.height(48.dp).clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Green, lerp(Green, Color(0xFF6FB0B0), 0.45f))))
                        .clickable { if (draft) model.go(
                            // Anhänge lassen sich nicht übernehmen: dann bleibt der alte Entwurf erhalten
                            Screen.Compose(
                                body?.to.orEmpty(), mail.subject, plain, mail.account, cc = body?.cc.orEmpty(),
                                replaces = if (body != null && body.attachments.isEmpty()) mail.uid else 0,
                            ),
                        ) else reply(false) }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (draft) Icons.Rounded.Edit else Icons.AutoMirrored.Rounded.Reply, null, Modifier.size(20.dp), tint = Black)
                    Text(if (draft) "Weiter schreiben" else "Antworten", Modifier.padding(start = 8.dp), color = Black, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (sender) AlertDialog(
        onDismissRequest = { sender = false },
        title = { Text("Absender") },
        text = { SelectionContainer { Text(if (nameIsAddress) mail.fromAddress else "${mail.from}\n${mail.fromAddress}") } },
        confirmButton = {
            TextButton({
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Adresse", mail.fromAddress))
                model.notice = "Adresse kopiert"
                sender = false
            }) { Text("Adresse kopieren") }
        },
        dismissButton = { TextButton({ sender = false }) { Text("Schließen") } },
    )
    // Sonst erst die echte Adresse zeigen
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

/** Route zur ersten Adresse; bei mehreren sitzt der Auswahlpfeil mit im selben Knopf. */
@Composable
private fun RouteButtons(addresses: List<String>, route: (String) -> Unit) {
    val label = "Route · ${addresses.first().substringBefore(',').take(28)}"
    if (addresses.size == 1) {
        ActionButton(Icons.Outlined.Directions, label) { route(addresses.first()) }
        return
    }
    var open by remember { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    Box {
        Row(
            Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, outline, RoundedCornerShape(12.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.fillMaxHeight().clickable { route(addresses.first()) }.padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Directions, null, Modifier.size(18.dp), tint = color)
                Text(label, Modifier.padding(start = 6.dp), color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            Box(Modifier.width(1.dp).height(24.dp).background(outline))
            Box(Modifier.fillMaxHeight().width(48.dp).clickable { open = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.ArrowDropDown, "Weitere Adressen", tint = color)
            }
        }
        DropdownMenu(open, { open = false }) {
            addresses.forEach { address ->
                DropdownMenuItem(
                    text = { Text(address) },
                    onClick = { open = false; route(address) },
                    leadingIcon = { Icon(Icons.Outlined.Directions, null, tint = Green) },
                )
            }
        }
    }
}

/**
 * Anhänge zuerst, danach weitere Aktionen in derselben Zeile. Solange rechts etwas außer Sicht ist,
 * läuft die Zeile weich aus; eine Büroklammer erinnert an die Anhänge.
 */
@OptIn(androidx.compose.animation.ExperimentalAnimationApi::class)
@Composable
private fun AttachmentBar(model: AppModel, mail: Mail, body: Body, plain: String, code: String?, unsubscribe: () -> Unit) {
    val context = LocalContext.current
    val event = remember(body) {
        body.attachments.any { "calendar" in it.type || it.name.endsWith(".ics", true) } || Events.looksLikeEvent(mail.subject, plain)
    }
    val files = body.attachments
    val addresses = remember(plain) { Places.find(plain) }
    // Ohne Kopfzeile: Abmelde-Link aus dem Text, aber nie bei verdächtigen Mails
    val link = remember(body) { if (body.unsubscribe == null && model.verdict(mail).risk == Risk.NONE) Unsubscribe.link(body.html) else null }
    var leaving by remember { mutableStateOf(false) }
    val canLeave = !model.unsubscribedFrom(mail) && (body.unsubscribe != null || link != null)
    if (leaving && link != null) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Abmelde-Seite öffnen?") },
        text = { Text("Der Link aus der Mail führt zu ${Uri.parse(link).host}. Er wird im Browser geöffnet.") },
        confirmButton = {
            TextButton({ leaving = false; runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) } }) { Text("Öffnen") }
        },
        dismissButton = { TextButton({ leaving = false }) { Text("Abbrechen") } },
    )
    val slot = remember(plain) {
        EventTime.find("${mail.subject}\n$plain", Instant.ofEpochMilli(mail.date).atZone(ZoneId.systemDefault()).toLocalDate())
    }
    if (files.isEmpty() && !canLeave && !event && addresses.isEmpty() && code == null) return
    val scroll = rememberScrollState()
    val more by remember { derivedStateOf { scroll.value < scroll.maxValue } }
    var open by remember(mail.key) { mutableStateOf(false) }
    fun label(a: Attachment) = "${Links.shortName(a.name)} · ${Formatter.formatShortFileSize(context, a.size.toLong())}"
    fun show(a: Attachment) = model.attachment(mail, a) { bytes ->
        runCatching { openAttachment(context, a, bytes) }.onFailure { model.fail("Keine App zum Öffnen gefunden") }
    }
    // Leicht über das Ziel hinaus und zurück, eine Pille nach der anderen
    val pop = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    val color = MaterialTheme.colorScheme.primary
    val frame = Green.copy(alpha = 0.8f)
    val shape = RoundedCornerShape(12.dp)
    val framed = Modifier.height(44.dp).clip(shape).background(Panel).border(1.5.dp, frame, shape)
    @Composable
    fun Line() = Box(Modifier.width(1.5.dp).fillMaxHeight().background(frame))
    @Composable
    fun File(a: Attachment, modifier: Modifier = Modifier) = Box(modifier.fillMaxHeight()) {
      val progress = model.downloads["${mail.key}/${a.index}"]
      Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.fillMaxHeight().clickable { show(a) }.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AttachFile, null, Modifier.size(18.dp), tint = color)
            Text(label(a), Modifier.padding(start = 6.dp), color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
        Box(Modifier.fillMaxHeight().width(40.dp).clickable { model.saveAll(mail, listOf(a)) }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Download, "${a.name} speichern", Modifier.size(20.dp), tint = Green)
        }
      }
      // Ladebalken am unteren Rand des Anhangs
      if (progress != null) Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomStart) {
          val shown by animateFloatAsState(progress.coerceAtLeast(0.06f), label = "laden")
          Box(Modifier.fillMaxWidth().height(4.dp).background(Green.copy(alpha = 0.25f)))
          Box(Modifier.fillMaxWidth(shown).height(4.dp).background(Green))
      }
    }
    val many = files.size > 1
    // Schmaler als der Bildschirm, damit man sieht, dass dahinter noch etwas kommt
    val others = addresses.isNotEmpty() || canLeave || event || code != null
    val widest = (LocalConfiguration.current.screenWidthDp - 32 - if (others) 48 else 0).dp
    val unfolded = many && open
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).animateContentSize()) {
        Box(Modifier.fillMaxWidth()) {
            Row(
                // Auch am Bildschirmrand endet alles mit runder Ecke statt mit harter Kante
                Modifier.padding(horizontal = 16.dp).clip(shape).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp),
                // Alle Knöpfe auf einer Höhe, auch die selbst gebauten
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Ausgeklappt: Rahmen mit runden Ecken, der Inhalt rollt darin; an seinem Ende geht es mit den Knöpfen dahinter weiter
                AnimatedVisibility(
                    unfolded,
                    enter = fadeIn(tween(200)) + expandHorizontally(tween(260), Alignment.Start),
                    exit = fadeOut(tween(120)) + shrinkHorizontally(tween(200), Alignment.Start),
                ) {
                    val inner = rememberScrollState()
                    Row(Modifier.widthIn(max = widest).then(framed), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.fillMaxHeight().width(44.dp).background(GreenDark).clickable { open = false }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.ChevronLeft, "Einklappen", tint = Green)
                        }
                        Line()
                        Box(Modifier.weight(1f, fill = false).fillMaxHeight()) {
                            Row(Modifier.fillMaxHeight().horizontalScroll(inner), verticalAlignment = Alignment.CenterVertically) {
                                files.forEachIndexed { i, a ->
                                    val wait = 60 + i * 70
                                    if (i > 0) Line()
                                    File(
                                        a,
                                        Modifier.animateEnterExit(
                                            enter = slideInHorizontally(tween(380, wait, pop)) { -it / 2 } + fadeIn(tween(150, wait)),
                                            exit = fadeOut(tween(120)),
                                        ),
                                    )
                                }
                                Line()
                                Row(
                                    Modifier.fillMaxHeight().background(GreenDark).clickable { model.saveAll(mail, files) }.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.Download, null, Modifier.size(18.dp), tint = Green)
                                    Text("Alle speichern", Modifier.padding(start = 6.dp), color = Green, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                }
                            }
                            if (inner.canScrollForward) Box(
                                Modifier.align(Alignment.CenterEnd).width(32.dp).fillMaxHeight()
                                    .background(Brush.horizontalGradient(listOf(Color.Transparent, Panel))),
                            )
                        }
                    }
                }
                if (many && !open) ActionButton(Icons.Outlined.FolderCopy, "${files.size} Anhänge") { open = true }
                if (files.size == 1) Row(framed, verticalAlignment = Alignment.CenterVertically) { File(files[0]) }
                if (code != null) ActionButton(Icons.Outlined.ContentCopy, "Code $code") {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Code", code))
                    model.notice = "Code kopiert"
                }
                if (addresses.isNotEmpty()) RouteButtons(addresses) { address ->
                    runCatching { showRoute(context, address) }.onFailure { model.fail("Keine Karten-App gefunden") }
                }
                if (canLeave) ActionButton(Icons.Outlined.UnsubscribeIcon, "Abmelden") { if (link != null) leaving = true else unsubscribe() }
                if (event) ActionButton(Icons.Outlined.CalendarMonth, "Kalender") {
                    val span = slot?.millis(ZoneId.systemDefault())
                    Calendars.add(context, mail.subject, "Aus Mail von ${mail.from}", span?.first, span?.second, slot?.allDay == true)
                }
            }
            if (more) Box(
                Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd,
            ) { Box(Modifier.width(48.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color.Transparent, Black)))) }
        }
    }
}
