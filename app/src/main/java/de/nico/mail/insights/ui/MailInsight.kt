package de.nico.mail.insights.ui

import de.nico.mail.App
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import de.nico.mail.core.designsystem.linked
import de.nico.mail.core.designsystem.rememberLeave
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmartButton
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.core.network.MailClient
import de.nico.mail.core.model.Body
import de.nico.mail.core.domain.Events
import de.nico.mail.core.domain.EventTime
import de.nico.mail.core.domain.Places
import de.nico.mail.core.domain.formatSize
import de.nico.mail.core.domain.Categorize
import de.nico.mail.core.domain.Detect
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Field
import de.nico.mail.core.domain.Risk
import de.nico.mail.core.domain.Spam
import de.nico.mail.core.domain.LogoSources
import de.nico.mail.core.data.AccountImages
import de.nico.mail.core.data.Contacts
import de.nico.mail.core.data.Logos
import de.nico.mail.AppModel
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.Red
import de.nico.mail.Screen
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.Yellow
import de.nico.mail.core.designsystem.Avatar
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.LoadingBar
import de.nico.mail.core.designsystem.imageVersion
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.designsystem.verticalScrollable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import de.nico.mail.core.domain.Headers
import de.nico.mail.core.designsystem.ActionButton
import de.nico.mail.core.designsystem.GreenDark

/** Eine Frage mit Antwort; Gründe und einzelne Prüfungen klappen beim Antippen auf. */
@Composable
private fun Answer(
    icon: ImageVector, question: String, answer: String, because: List<String>, color: Color = White,
    checks: List<Pair<String, Boolean>> = emptyList(), startOpen: Boolean = false,
) {
    var open by rememberSaveable(question) { mutableStateOf(startOpen) }
    val leave = rememberLeave()
    val more = because.isNotEmpty() || checks.isNotEmpty()
    Fold(icon, question, answer, color, open && more, if (more) ({ open = !open }) else null) {
        because.forEach { Text(linked(AnnotatedString(it), leave), Modifier.padding(top = 4.dp), color = White, fontSize = 13.sp, lineHeight = 18.sp) }
        checks.forEach { (text, hit) ->
            Row(Modifier.padding(top = 6.dp)) {
                Text(if (hit) "✓" else "–", color = if (hit) Green else Grey, fontSize = 13.sp)
                Text(linked(AnnotatedString(text), leave), Modifier.padding(start = 8.dp), color = if (hit) White else Grey, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Fold(
    icon: ImageVector, question: String, answer: String, color: Color, open: Boolean, toggle: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).panel(18).animateContentSize()) {
    Row(
        Modifier.fillMaxWidth().then(if (toggle == null) Modifier else Modifier.clickable(onClick = toggle)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(GreenDark), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp), tint = Green)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(question, color = Grey, fontSize = 12.sp)
            Text(answer, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        if (toggle != null) {
            val turned by animateFloatAsState(if (open) 180f else 0f, label = "auf")
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(20.dp).rotate(turned), tint = Grey)
        }
    }
    if (open) Column(Modifier.padding(start = 60.dp, end = 14.dp, bottom = 14.dp), content = content)
}

@Composable
private fun Section(title: String) =
    Text(title, Modifier.padding(start = 6.dp, top = 10.dp, bottom = 6.dp), color = Grey, fontSize = 12.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Chip(text: String, color: Color) =
    Text(text, Modifier.clip(CircleShape).background(color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp), color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)

/** Kopfzeilen: oben das Wichtige lesbar, darunter auf Wunsch alles; zum Weitergeben. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HeaderCard(model: AppModel, mail: Mail) {
    val context = LocalContext.current
    var open by rememberSaveable(mail.key) { mutableStateOf(false) }
    var all by rememberSaveable(mail.key) { mutableStateOf(false) }
    var raw by remember(mail.key) { mutableStateOf<String?>(null) }
    fun toggle() {
        open = !open
        if (open && raw == null) model.headers(mail) { raw = it }
    }
    // Nach dem Drehen oder Zurückkommen war die Karte offen, der Inhalt aber weg
    androidx.compose.runtime.LaunchedEffect(mail.key) { if (open && raw == null) model.headers(mail) { raw = it } }
    Fold(Icons.Outlined.Code, "Technik", "E-Mail-Kopfzeilen", White, open, ::toggle) {
        val text = raw
        if (text == null) {
            Text("Lädt vom Server …", color = Grey, fontSize = 13.sp)
            return@Fold
        }
        val fields = remember(text) { Headers.parse(text) }
        val checks = remember(text) { Headers.checks(fields) }
        if (checks.isNotEmpty()) Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            checks.forEach { (name, result) ->
                Chip("$name $result", when (result) { "pass" -> Green; "fail", "permerror" -> Red; else -> Yellow })
            }
        }
        SelectionContainer {
            Column {
                listOf("From" to "Von", "To" to "An", "Reply-To" to "Antwort an", "Return-Path" to "Rücksender", "Date" to "Datum", "Subject" to "Betreff").forEach { (name, label) ->
                    val value = fields.firstOrNull { it.first.equals(name, true) }?.second ?: return@forEach
                    Text(label, Modifier.padding(top = 6.dp), color = Grey, fontSize = 11.sp)
                    Text(runCatching { javax.mail.internet.MimeUtility.decodeText(value) }.getOrDefault(value), fontSize = 13.sp)
                }
            }
        }
        Text(
            if (all) "Alle Zeilen ausblenden" else "Alle ${fields.size} Zeilen zeigen",
            Modifier.padding(top = 8.dp).clip(CircleShape).clickable { all = !all }.padding(vertical = 6.dp),
            color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        )
        if (all) HeaderSource(fields)
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(Icons.AutoMirrored.Outlined.Forward, "Weiterleiten") {
                model.go(Screen.Compose("", "Kopfzeilen: ${mail.subject}", text.take(30_000), mail.account))
            }
            ActionButton(Icons.Outlined.Share, "Teilen") {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, "Kopfzeilen teilen"))
            }
            ActionButton(Icons.Outlined.ContentCopy, "Kopieren") {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Kopfzeilen", text))
                model.notice = "Kopfzeilen kopiert"
            }
        }
    }
}

/**
 * Alle Kopfzeilen wie in einem Editor: Namen farbig, Zeilen abwechselnd hinterlegt. Standardmäßig wird
 * umgebrochen; der Knopf oben rechts schaltet wie in den JetBrains-Werkzeugen auf seitliches Schieben.
 */
@Composable
private fun HeaderSource(fields: List<Pair<String, String>>) {
    var wrap by rememberSaveable { mutableStateOf(true) }
    val leave = rememberLeave()
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(shape).background(Color(0xFF0C0C0C)).border(1.dp, Line, shape)) {
        Row(Modifier.fillMaxWidth().background(Color(0xFF191919)).padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Quelltext · ${fields.size} Felder", Modifier.weight(1f), color = Grey, fontSize = 12.sp)
            IconButton({ wrap = !wrap }) {
                Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(if (wrap) GreenDark else Color.Transparent), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Outlined.WrapText, if (wrap) "Umbruch ausschalten" else "Zeilen umbrechen",
                        Modifier.size(18.dp), tint = if (wrap) Green else Grey,
                    )
                }
            }
        }
        val scroll = rememberScrollState()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val width = maxWidth
            SelectionContainer {
                Column((if (wrap) Modifier.width(width) else Modifier.horizontalScroll(scroll).width(IntrinsicSize.Max)).padding(vertical = 4.dp)) {
                    fields.forEachIndexed { i, (name, value) ->
                        val line = buildAnnotatedString {
                            withStyle(SpanStyle(color = Green, fontWeight = FontWeight.Bold)) { append("$name: ") }
                            append(Headers.limit(value))
                        }
                        Text(
                            linked(line, leave),
                            Modifier.fillMaxWidth().then(if (i % 2 == 0) Modifier else Modifier.background(Color(0xFF141414))).padding(horizontal = 12.dp, vertical = 3.dp),
                            color = White, fontSize = 11.sp, lineHeight = 16.sp, fontFamily = FontFamily.Monospace, softWrap = wrap,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InsightMailScreen(model: AppModel, mail: Mail) {
    val (category, reason) = Categorize.decide(mail.fromAddress, mail.bulk)
    val address = mail.fromAddress.lowercase()
    val blocked = model.blocked(mail)
    val trusted = address in model.settings.trusted
    val verdict = model.verdict(mail)
    val folders = model.folders.filter { it.matches(mail) }
    val hiddenBy = folders.firstOrNull { it.hide }
    val rules = model.settings.rules.filter { it.matches(mail) }
    val listed = Spam.candidates(mail.fromAddress).any(model::listed)

    val place = when {
        blocked -> "Nirgends"
        hiddenBy != null -> "Nur im Ordner „${hiddenBy.name}“"
        category.isEmpty() -> "Relevant"
        else -> "Sonstige · $category"
    }

    Column(Modifier.fillMaxSize()) {
        Header("Warum so?", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 14.dp)) {
            // Kurzfassung oben: wer, wo, wie sicher
            Column(Modifier.fillMaxWidth().panel(18).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(mail.from, mail.fromAddress, model.settings.logos && verdict.risk == Risk.NONE, 42, risk = verdict.risk, trusted = model.trustedSender(mail))
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(mail.subject, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${mail.from} · ${mail.fromAddress}", color = Grey, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(place, Green)
                    if (model.settings.spamCheck) when (verdict.risk) {
                        Risk.NONE -> Chip("Unauffällig", Green)
                        Risk.SUSPECT -> Chip("Verdächtig", Yellow)
                        Risk.DANGER -> Chip("Gefährlich", Red)
                    }
                }
            }

            Section("SICHERHEIT")
            val color = when (verdict.risk) { Risk.NONE -> Green; Risk.SUSPECT -> Yellow; Risk.DANGER -> Red }
            val label = when (verdict.risk) { Risk.NONE -> "Unauffällig"; Risk.SUSPECT -> "Verdächtig"; Risk.DANGER -> "Gefährlich" }
            val signals = model.signals(mail)
            Answer(
                Icons.Outlined.Shield, "Ist sie verdächtig?", if (model.settings.spamCheck) label else "Prüfung ist ausgeschaltet",
                verdict.reasons.ifEmpty { listOf(if (trusted) "Du vertraust dem Absender." else "Keine Auffälligkeiten.") }, color,
                checks = listOf(
                    "Absender laut Server gefälscht (DMARC)" to mail.dmarcFail,
                    "Domain steht auf der Phishing-Liste" to listed,
                    "Von dir als vermutlich Spam markiert" to (address in model.settings.suspects),
                    "Du vertraust dem Absender" to trusted,
                    "Du hast dieser Adresse schon geschrieben" to model.written(address),
                ) + signals.map { it.title to it.hit },
                startOpen = verdict.risk != Risk.NONE,
            )

            Section("EINORDNUNG")
            Answer(
                Icons.Outlined.Inbox, "Wo landet die Mail?", place,
                listOf(if (blocked) "Du hast den Absender blockiert." else "Weil: $reason"),
                checks = listOf("Als Massenmail gekennzeichnet" to mail.bulk, "Absender blockiert" to blocked),
            )

            Answer(
                Icons.Outlined.Folder, "Ordner und Regeln",
                (folders.map { it.name } + rules.map { "Regel „${it.name}“" }).joinToString().ifEmpty { "Nichts trifft zu" },
                emptyList(),
                checks = folders.flatMap { f ->
                    val manual = if (mail.key in f.manual) listOf("${f.name}: von Hand zugeordnet" to true) else emptyList()
                    manual + f.conditions.map { c ->
                        "${f.name}: ${c.field.label}${if (c.field == Field.ATTACHMENT) " vorhanden" else " enthält „${c.value}“"}" to c.matches(mail)
                    }
                },
            )

            Section("IN DER MAIL ERKANNT")
            val boxes = Detect.of(mail)
            val shownInbox = category.isEmpty() || category == "Updates"
            Answer(
                Icons.Outlined.Lightbulb, "Gibt es eine Hinweis-Box?",
                if (boxes.isEmpty()) "Nein" else boxes.joinToString { it.title.substringBefore(" ·") },
                boxes.map { "Weil ${it.reason}." } + when {
                    boxes.isEmpty() -> listOf("Nichts in Betreff oder Vorschau passt eindeutig.")
                    (!shownInbox && boxes.none { it.kind == "code" }) || verdict.risk != Risk.NONE -> listOf("Wird aber nicht gezeigt: nur für unauffällige Mails, außer Codes nur in Relevant oder Updates.")
                    else -> listOf("Gezeigt wird je Art nur die neueste, und nur eine Zeit lang.")
                },
            )

            val content = model.body(mail)
            val plain = content?.let { b -> b.text.ifBlank { MailClient.stripHtml(b.html.orEmpty()) } }
            Answer(
                Icons.Outlined.SmartButton, "Woher kommen die Knöpfe?",
                if (plain == null) "Erst nach dem Öffnen der Mail" else "Adressen und Kalender",
                if (plain == null) listOf("Der Text der Mail ist noch nicht geladen.") else buttonReasons(mail, content, plain),
            )

            Section("DARSTELLUNG UND SPEICHER")
            val context = LocalContext.current
            val logo = remember(mail.key, imageVersion) {
                val domains = LogoSources.domains(mail.fromAddress)
                when {
                    AccountImages.load(context, AccountImages.sender(address)) != null -> "Von dir gewählt" to "Eigenes Bild für $address"
                    model.settings.contactPhotos && verdict.risk == Risk.NONE && Contacts.photo(context, address) != null ->
                        "Aus deinen Kontakten" to "Foto des Kontakts mit $address"
                    !model.settings.logos -> "Anfangsbuchstabe" to "Absender-Logos sind ausgeschaltet"
                    domains.isEmpty() -> "Anfangsbuchstabe" to "Privater Postfach-Anbieter: kein Anbieter-Logo"
                    else -> Logos.source(context, domains)?.let { "Von der Webseite" to it }
                        ?: ("Anfangsbuchstabe" to if (Logos.failure(context, domains).isEmpty()) "Noch kein Logo von ${domains.joinToString()}: Die Suche läuft noch. Öffne diese Seite in einer Minute erneut."
                        else "Kein Logo gefunden auf ${domains.joinToString()}")
                }
            }
            Answer(
                Icons.Outlined.Image, "Woher kommt das Bild?", logo.first, listOf(logo.second),
                checks = if (logo.second.startsWith("Kein Logo")) Logos.failure(context, LogoSources.domains(mail.fromAddress)).map { it to false } else emptyList(),
            )
            val storage = LocalContext.current
            val domains = LogoSources.domains(mail.fromAddress)
            Answer(
                Icons.Outlined.Storage, "Wie viel Platz braucht sie?", "${formatSize(mail.size)} auf dem Server",
                listOfNotNull(
                    "Im Index auf dem Handy: ${formatSize(model.indexBytes(mail).toLong())}",
                    content?.let { "Text im Arbeitsspeicher: ${formatSize(it.text.length * 2L)}, HTML: ${formatSize((it.html?.length ?: 0) * 2L)}" },
                    content?.attachments?.takeIf { it.isNotEmpty() }?.let { a -> "Anhänge (erst beim Öffnen geladen): " + a.joinToString { "${it.name} ${formatSize(it.size.toLong())}" } },
                    Logos.bytes(storage, domains).takeIf { it > 0 }?.let { "Logo des Absenders: ${formatSize(it)}" },
                    AccountImages.bytes(storage, AccountImages.sender(address)).takeIf { it > 0 }?.let { "Dein Bild für den Absender: ${formatSize(it)}" },
                ),
            )

            Section("TECHNIK")
            HeaderCard(model, mail)
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Erklärt die Knöpfe unter dem Absender: welche Adressen und welcher Termin erkannt wurden, und woraus. */
private fun buttonReasons(mail: Mail, body: Body, plain: String): List<String> = buildList {
    val places = Places.find(plain)
    if (places.isEmpty()) add("Route: keine Adresse aus Straße, Hausnummer und Ort gefunden.")
    places.forEach { add("Route: „$it“ als Straße, Hausnummer und Ort im Text.") }
    val file = body.attachments.firstOrNull { "calendar" in it.type || it.name.endsWith(".ics", true) }
    val why = file?.let { "Termindatei „${it.name}“ im Anhang" } ?: Events.why(mail.subject, plain)
    if (why == null) add("Kalender: kein Termin-Wort zusammen mit Datum oder Uhrzeit.")
    else {
        add("Kalender: $why.")
        val day = Instant.ofEpochMilli(mail.date).atZone(ZoneId.systemDefault()).toLocalDate()
        val slot = EventTime.find("${mail.subject}\n$plain", day)
        add(
            if (slot == null) "Eingetragen wird ohne Datum, die Kalender-App schlägt dann heute vor."
            else "Eingetragen wird ${slot.date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}" +
                (slot.from?.let { " um $it" + (slot.to?.let { to -> " bis $to" } ?: "") + " Uhr" } ?: " ganztägig") + " (${slot.reason}).",
        )
    }
}
