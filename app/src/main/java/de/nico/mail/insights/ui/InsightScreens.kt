package de.nico.mail.insights.ui

import de.nico.mail.core.storage.Storage
import de.nico.mail.core.domain.formatSize
import androidx.compose.material.icons.outlined.SmartButton
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.Code
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.text.selection.SelectionContainer
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.Instant
import de.nico.mail.core.network.MailClient
import de.nico.mail.core.model.Body
import de.nico.mail.core.domain.Events
import de.nico.mail.core.domain.EventTime
import de.nico.mail.core.domain.Places
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.Icons
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.AppModel
import de.nico.mail.Screen
import de.nico.mail.core.data.AccountImages
import de.nico.mail.core.data.Contacts
import de.nico.mail.core.data.Logos
import de.nico.mail.core.designsystem.Avatar
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.LoadingBar
import de.nico.mail.core.designsystem.Red
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.Yellow
import de.nico.mail.core.designsystem.imageVersion
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.designsystem.verticalScrollable
import de.nico.mail.core.domain.Categorize
import de.nico.mail.core.domain.Detect
import de.nico.mail.core.domain.LogoSources
import de.nico.mail.core.domain.Risk
import de.nico.mail.core.domain.Spam
import de.nico.mail.core.model.Field
import de.nico.mail.core.model.Mail

private val categories = listOf(
    "" to Color(0xFF94B872), "Social" to Color(0xFF7FA8B8), "Werbung" to Color(0xFFB8A072),
    "Updates" to Color(0xFFA892C0), "Newsletter" to Color(0xFFC08E86),
)

private fun title(category: String) = category.ifEmpty { "Relevant" }

private fun AppModel.scope() = mails.filter { account == null || it.account == account }

private fun AppModel.blocked(m: Mail) = m.fromAddress.lowercase() in settings.blocked

/** Die Mails hinter einer Zahl im Überblick. */
private fun AppModel.group(key: String): List<Mail> {
    val (kind, value) = key.substringBefore(':') to key.substringAfter(':')
    return when (kind) {
        "cat" -> visibleMails.filter { title(it.category) == value }
        "folder" -> folders.firstOrNull { it.name == value }?.let { f -> visibleMails.filter(f::matches) } ?: emptyList()
        "risk" -> visibleMails.filter { verdict(it).risk.name == value }
        "from" -> scope().filter { it.fromAddress.equals(value, true) }
        else -> scope().filter { blocked(it) }
    }
}

private class Overview(
    val total: Int, val categories: List<Int>, val folders: List<Int>, val hidden: Int, val risks: Map<Risk, Int>, val blocked: Int,
)

private fun AppModel.overview(): Overview {
    val list = visibleMails
    val perCategory = list.groupingBy { it.category }.eachCount()
    val risk = list.groupingBy { verdict(it).risk }.eachCount()
    return Overview(
        list.size, categories.map { perCategory[it.first] ?: 0 }, folders.map { f -> list.count(f::matches) },
        list.count { m -> folders.any { it.hide && it.matches(m) } }, risk, scope().count { blocked(it) },
    )
}

/** Ein Balken, der beim Öffnen wächst. */
@Composable
private fun Bar(label: String, count: Int, max: Int, color: Color, grow: () -> Float, open: () -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = open).padding(vertical = 7.dp, horizontal = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Text(label, Modifier.weight(1f).padding(start = 10.dp))
            Text("$count  ›", color = color, fontWeight = FontWeight.Bold)
        }
        // Nur neu zeichnen, nicht neu aufbauen: hält die Animation flüssig
        Canvas(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(CircleShape)) {
            drawRect(Line)
            if (count > 0) drawRect(color, size = Size(size.width * (count.toFloat() / max.coerceAtLeast(1) * grow()).coerceIn(0.02f, 1f), size.height))
        }
    }

@Composable
private fun Block(heading: String, content: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).panel(22).padding(14.dp)) {
        Text(heading, color = Grey, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        content()
    }

@Composable
private fun SizeRow(label: String, bytes: Long) = Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
    Text(label, Modifier.weight(1f), fontSize = 14.sp)
    Text(formatSize(bytes), color = Grey, fontSize = 14.sp)
}

/** Was die App auf dem Handy belegt, was nur im Arbeitsspeicher liegt und was auf dem Server. */
@Composable
private fun StorageBlock(model: AppModel) {
    val context = LocalContext.current
    val usage by produceState<List<Pair<String, Long>>?>(null) { value = withContext(Dispatchers.IO) { Storage.usage(context) } }
    Block("SPEICHER AUF DEM HANDY") {
        val list = usage
        if (list == null) Text("Wird gemessen …", color = Grey)
        else {
            list.forEach { (name, bytes) -> SizeRow(name, bytes) }
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Line)
            SizeRow("Zusammen", list.sumOf { it.second })
        }
        val (count, bytes) = model.loadedTexts()
        SizeRow("Zusätzlich im Arbeitsspeicher: $count Mailtexte", bytes)
    }
    Block("AUF DEM MAILSERVER (nicht auf dem Handy)") {
        SizeRow("${model.visibleMails.size} geladene Mails", model.visibleMails.sumOf { it.size })
    }
}

@Composable
fun InsightScreen(model: AppModel) {
    // Die Rechnung läuft im Hintergrund; animiert wird nur beim ersten Öffnen
    var played by rememberSaveable { mutableStateOf(false) }
    val overview by produceState<Overview?>(null, model.visibleMails, model.folders, model.settings) {
        value = withContext(Dispatchers.Default) { model.overview() }
    }
    val grow = remember { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(overview != null) {
        if (overview != null) {
            grow.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
            played = true
        }
    }
    val progress = { grow.value }
    val data = overview

    Column(Modifier.fillMaxSize()) {
        Header("Sortier-Einblick", { model.back() })
        if (data == null) LoadingBar()
        else Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 14.dp)) {
            // Ring: Anteil je Kategorie
            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(200.dp)) {
                    val stroke = 22.dp.toPx()
                    val box = Size(size.width - stroke, size.height - stroke)
                    val corner = Offset(stroke / 2, stroke / 2)
                    drawArc(Line, 0f, 360f, false, corner, box, style = Stroke(stroke))
                    var start = -90f
                    categories.forEachIndexed { i, (_, color) ->
                        val sweep = 360f * data.categories[i] / data.total.coerceAtLeast(1)
                        if (sweep > 0) drawArc(
                            color, start, (sweep - 2f).coerceAtLeast(1f) * progress(), false, corner, box,
                            style = Stroke(stroke, cap = StrokeCap.Butt),
                        )
                        start += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${data.total}", fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Mails geladen", color = Grey, fontSize = 12.sp)
                }
            }
            val max = data.categories.max()
            Block("KATEGORIEN") {
                categories.forEachIndexed { i, (name, color) ->
                    Bar(title(name), data.categories[i], max, color, progress) { model.go(Screen.InsightList("cat:${title(name)}")) }
                }
            }
            Block("VIRTUELLE ORDNER") {
                if (model.folders.isEmpty()) Text("Noch keine Ordner.", color = Grey)
                model.folders.zip(data.folders).forEach { (f, count) ->
                    Bar(f.name + if (f.hide) "  · blendet aus" else "", count, data.folders.max(), Green, progress) {
                        model.go(Screen.InsightList("folder:${f.name}"))
                    }
                }
                if (data.hidden > 0) Text("${data.hidden} Mails sind aus dem Posteingang ausgeblendet.", color = Grey, fontSize = 12.sp)
            }
            Block("SPAM-SCHUTZ") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple(Risk.NONE, "Unauffällig", Green), Triple(Risk.SUSPECT, "Verdächtig", Yellow), Triple(Risk.DANGER, "Gefährlich", Red))
                        .forEach { (risk, label, color) ->
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.14f))
                                    .clickable { model.go(Screen.InsightList("risk:${risk.name}")) }.padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("${data.risks[risk] ?: 0}", color = color, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text(label, color = Grey, fontSize = 11.sp)
                            }
                        }
                }
                if (data.blocked > 0) Bar("Von blockierten Absendern", data.blocked, data.blocked, Red, progress) { model.go(Screen.InsightList("blocked:")) }
            }
            StorageBlock(model)
        }
    }
}

@Composable
fun InsightListScreen(model: AppModel, group: String) {
    val list = remember(group, model.mails, model.folders, model.settings) { model.group(group) }
    Column(Modifier.fillMaxSize()) {
        Header(group.substringAfter(':').ifEmpty { "Blockiert" }.let {
            when (it) { "NONE" -> "Unauffällig"; "SUSPECT" -> "Verdächtig"; "DANGER" -> "Gefährlich"; else -> it }
        } + " · ${list.size}", { model.back() })
        LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.key }) { m ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).panel(18)
                        .clickable { model.go(Screen.InsightMail(m)) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(m.from, m.fromAddress, model.settings.logos, 38)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(m.subject, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Categorize.decide(m.fromAddress, m.bulk).second, color = Grey, fontSize = 12.sp, maxLines = 2)
                    }
                    Text("›", color = Green, fontSize = 22.sp)
                }
            }
        }
    }
}

/** Eine Frage mit Antwort und Grund; die einzelnen Prüfungen erst auf Antippen. */
@Composable
private fun Answer(
    icon: ImageVector, question: String, answer: String, because: List<String>, color: Color = White,
    checks: List<Pair<String, Boolean>> = emptyList(),
) {
    var open by rememberSaveable(question) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).panel(18)
            .then(if (checks.isEmpty()) Modifier else Modifier.clickable { open = !open }).animateContentSize().padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = Green)
            Text(question, Modifier.weight(1f).padding(start = 8.dp), color = Grey, fontSize = 13.sp)
            if (checks.isNotEmpty()) Text(if (open) "Weniger" else "Details", color = Green, fontSize = 12.sp)
        }
        Text(answer, Modifier.padding(top = 6.dp), color = color, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        because.forEach { Text(it, Modifier.padding(top = 2.dp), color = White, fontSize = 13.sp) }
        if (open) checks.forEach { (text, hit) ->
            Row(Modifier.padding(top = 6.dp)) {
                Text(if (hit) "✓" else "–", color = if (hit) Green else Grey, fontSize = 13.sp)
                Text(text, Modifier.padding(start = 8.dp), color = if (hit) White else Grey, fontSize = 13.sp)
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
            Column(Modifier.padding(start = 2.dp, bottom = 14.dp)) {
                Text(mail.subject, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${mail.from} · ${mail.fromAddress}", color = Grey, fontSize = 12.sp)
            }
            Answer(
                Icons.Outlined.Inbox, "Wo landet die Mail?", place,
                listOf(if (blocked) "Du hast den Absender blockiert." else "Weil: $reason"),
                checks = listOf("Als Massenmail gekennzeichnet" to mail.bulk, "Absender blockiert" to blocked),
            )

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
                ) + signals.map { it.title to it.hit },
            )

            val content = model.body(mail)
            val plain = content?.let { b -> b.text.ifBlank { MailClient.stripHtml(b.html.orEmpty()) } }
            Answer(
                Icons.Outlined.SmartButton, "Woher kommen die Knöpfe?",
                if (plain == null) "Erst nach dem Öffnen der Mail" else "Adressen und Kalender",
                if (plain == null) listOf("Der Text der Mail ist noch nicht geladen.") else buttonReasons(mail, content, plain),
            )

            var headers by remember(mail.key) { mutableStateOf<String?>(null) }
            var showHeaders by remember(mail.key) { mutableStateOf(false) }
            Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().panel(16).animateContentSize()) {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        showHeaders = !showHeaders
                        if (showHeaders && headers == null) model.headers(mail) { headers = it }
                    }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Code, null, tint = Green)
                    Text("E-Mail-Kopfzeilen", Modifier.weight(1f).padding(start = 10.dp), fontWeight = FontWeight.Bold)
                    Icon(if (showHeaders) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = Grey)
                }
                if (showHeaders) SelectionContainer {
                    Text(
                        headers ?: "Lädt vom Server …", Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        color = Grey, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace,
                    )
                }
            }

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

            Answer(
                Icons.Outlined.FolderIcon, "Ordner und Regeln",
                (folders.map { it.name } + rules.map { "Regel „${it.name}“" }).joinToString().ifEmpty { "Nichts trifft zu" },
                emptyList(),
                checks = folders.flatMap { f ->
                    val manual = if (mail.key in f.manual) listOf("${f.name}: von Hand zugeordnet" to true) else emptyList()
                    manual + f.conditions.map { c ->
                        "${f.name}: ${c.field.label}${if (c.field == Field.ATTACHMENT) " vorhanden" else " enthält „${c.value}“"}" to c.matches(mail)
                    }
                },
            )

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
            Spacer(Modifier.height(20.dp))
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
