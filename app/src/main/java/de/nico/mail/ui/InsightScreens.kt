package de.nico.mail.ui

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
        else -> scope().filter { blocked(it) }
    }
}

/** Ein Balken, der beim Öffnen wächst. */
@Composable
private fun Bar(label: String, count: Int, max: Int, color: Color, grow: Float, open: () -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = open).padding(vertical = 7.dp, horizontal = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Text(label, Modifier.weight(1f).padding(start = 10.dp))
            Text("$count  ›", color = color, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Line)) {
            if (count > 0) Box(Modifier.fillMaxWidth((count.toFloat() / max.coerceAtLeast(1) * grow).coerceIn(0.02f, 1f)).fillMaxHeight().background(color))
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
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val mails = model.visibleMails
    val byCategory = categories.map { (name, color) -> Triple(title(name), mails.count { it.category == name }, color) }
    val hidden = mails.count { m -> model.folders.any { it.hide && it.matches(m) } }

    Column(Modifier.fillMaxSize()) {
        Header("Sortier-Einblick", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 14.dp)) {
            // Ring: Anteil je Kategorie
            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(200.dp)) {
                    val stroke = 22.dp.toPx()
                    val box = Size(size.width - stroke, size.height - stroke)
                    val corner = Offset(stroke / 2, stroke / 2)
                    drawArc(Line, 0f, 360f, false, corner, box, style = Stroke(stroke))
                    var start = -90f
                    byCategory.filter { it.second > 0 }.forEach { (_, count, color) ->
                        val sweep = 360f * count / mails.size.coerceAtLeast(1)
                        drawArc(
                            color, start, (sweep - 2f).coerceAtLeast(1f) * grow.value, false, corner, box,
                            style = Stroke(stroke, cap = StrokeCap.Butt),
                        )
                        start += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${(mails.size * grow.value).toInt()}", fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Mails geladen", color = Grey, fontSize = 12.sp)
                }
            }
            val max = byCategory.maxOf { it.second }
            Block("KATEGORIEN") {
                byCategory.forEach { (name, count, color) -> Bar(name, count, max, color, grow.value) { model.go(Screen.InsightList("cat:$name")) } }
            }
            Block("VIRTUELLE ORDNER") {
                if (model.folders.isEmpty()) Text("Noch keine Ordner.", color = Grey)
                val counts = model.folders.map { f -> f to mails.count(f::matches) }
                counts.forEach { (f, count) ->
                    Bar(f.name + if (f.hide) "  · blendet aus" else "", count, counts.maxOf { it.second }, Green, grow.value) {
                        model.go(Screen.InsightList("folder:${f.name}"))
                    }
                }
                if (hidden > 0) Text("$hidden Mails sind aus dem Posteingang ausgeblendet.", color = Grey, fontSize = 12.sp)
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
                                Text("${mails.count { model.verdict(it).risk == risk }}", color = color, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text(label, color = Grey, fontSize = 11.sp)
                            }
                        }
                }
                val blocked = model.group("blocked").size
                if (blocked > 0) Bar("Von blockierten Absendern", blocked, blocked, Red, grow.value) { model.go(Screen.InsightList("blocked:")) }
            }
        }
    }
}

@Composable
fun InsightListScreen(model: AppModel, group: String) {
    val list = model.group(group)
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
                ) + signals.map { "${it.title}  (+${it.points})" to it.hit } +
                    ("Punkte: ${signals.filter { it.hit }.sumOf { it.points }}, ab ${Spam.LIMIT} verdächtig" to false),
            )
        }
    }
}
