package de.nico.mail.ui

import de.nico.mail.data.AccountImages
import de.nico.mail.data.Contacts
import de.nico.mail.data.Logos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import de.nico.mail.domain.*

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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

/** Eine Station im Ablauf: Punkt mit Linie links, Ergebnis und Einzelprüfungen rechts. */
@Composable
private fun Station(heading: String, result: String, color: Color, last: Boolean = false, steps: List<Pair<String, Boolean>> = emptyList()) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(34.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(color.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            }
            if (!last) Box(Modifier.width(2.dp).weight(1f).background(Line))
        }
        Column(Modifier.weight(1f).padding(start = 8.dp, bottom = 12.dp).panel(18).padding(14.dp)) {
            Text(heading, color = Grey, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(result, color = color, fontWeight = FontWeight.Bold)
            steps.forEach { (text, hit) ->
                Row(Modifier.padding(top = 6.dp)) {
                    Text(if (hit) "●" else "○", color = if (hit) color else Grey, fontSize = 12.sp)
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
        blocked -> "Nirgends: Absender ist blockiert"
        hiddenBy != null -> "Nur im Ordner „${hiddenBy.name}“"
        category.isEmpty() -> "Posteingang · Relevant"
        else -> "Posteingang · Sonstige · $category"
    }

    Column(Modifier.fillMaxSize()) {
        Header("Warum hier?", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 14.dp)) {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 16.dp).clip(RoundedCornerShape(22.dp)).background(PillFill)
                    .border(1.dp, PillBorder, RoundedCornerShape(22.dp)).padding(16.dp),
            ) {
                Text(mail.subject, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${mail.from} · ${mail.fromAddress}", color = Grey, fontSize = 12.sp)
                Text("→ $place", Modifier.padding(top = 10.dp), color = Green, fontWeight = FontWeight.Bold)
            }
            val context = LocalContext.current
            val logo = remember(mail.key, imageVersion) {
                val domains = LogoSources.domains(mail.fromAddress)
                when {
                    AccountImages.load(context, AccountImages.sender(address)) != null -> "Von dir gewählt" to "Eigenes Bild für $address"
                    model.settings.contactPhotos && verdict.risk == Risk.NONE && Contacts.photo(context, address) != null ->
                        "Aus deinen Kontakten" to "Foto des Kontakts mit $address"
                    !model.settings.logos -> "Buchstabe" to "Absender-Logos sind ausgeschaltet"
                    domains.isEmpty() -> "Buchstabe" to "Privater Postfach-Anbieter: kein Anbieter-Logo"
                    else -> Logos.source(context, domains)?.let { "Von der Webseite" to it }
                        ?: ("Buchstabe" to "Kein Logo gefunden auf ${domains.joinToString()}")
                }
            }
            Station("BILD · ${logo.first.uppercase()}", logo.second, Green)
            Station("1 · BLOCKIERT?", if (blocked) "Ja" else "Nein", if (blocked) Red else Green)
            Station(
                "2 · KATEGORIE", title(category), categories.first { it.first == category }.second,
                steps = listOf(reason to true, "Massenmail-Kennzeichen in den Kopfzeilen" to mail.bulk),
            )
            Station(
                "3 · VIRTUELLE ORDNER", folders.joinToString { it.name }.ifEmpty { "Keiner passt" }, if (folders.isEmpty()) Grey else Green,
                steps = folders.flatMap { f ->
                    val manual = if (mail.key in f.manual) listOf("${f.name}: von Hand zugeordnet" to true) else emptyList()
                    manual + f.conditions.map { c ->
                        "${f.name}: ${c.field.label}${if (c.field == Field.ATTACHMENT) " vorhanden" else " enthält „${c.value}“"}" to c.matches(mail)
                    }
                },
            )
            Station("4 · REGELN", rules.joinToString { it.name }.ifEmpty { "Keine greift" }, if (rules.isEmpty()) Grey else Green)
            val color = when (verdict.risk) { Risk.NONE -> Green; Risk.SUSPECT -> Yellow; Risk.DANGER -> Red }
            val label = when (verdict.risk) { Risk.NONE -> "Unauffällig"; Risk.SUSPECT -> "Verdächtig"; Risk.DANGER -> "Gefährlich" }
            val signals = Spam.signals(mail)
            Station(
                "5 · SPAM-PRÜFUNG", if (model.settings.spamCheck) label else "Ausgeschaltet", color, last = true,
                steps = listOf(
                    "DMARC fehlgeschlagen (Absender gefälscht)" to mail.dmarcFail,
                    "Vertrauter Absender" to trusted,
                    "Domain steht auf der Phishing-Liste" to listed,
                    "Von dir als vermutlich Spam markiert" to (address in model.settings.suspects),
                ) + signals.map { "${it.title}  (+${it.points})" to it.hit } +
                    ("Punkte: ${signals.filter { it.hit }.sumOf { it.points }}, ab ${Spam.LIMIT} verdächtig" to false),
            )
        }
    }
}
