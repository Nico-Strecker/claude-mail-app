package de.nico.mail.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.ai.domain.Digest
import de.nico.mail.ai.domain.Prompts
import de.nico.mail.ai.infrastructure.OnDeviceAi
import de.nico.mail.email.domain.Info
import de.nico.mail.folder.domain.Rules
import de.nico.mail.security.domain.Risk
import de.nico.mail.shared.formatSize
import de.nico.mail.ui.AppModel
import de.nico.mail.ui.Black
import de.nico.mail.ui.Green
import de.nico.mail.ui.Grey
import de.nico.mail.ui.White
import de.nico.mail.ui.Yellow
import de.nico.mail.ui.components.Avatar
import de.nico.mail.ui.components.Header
import de.nico.mail.ui.components.LoadingBar
import de.nico.mail.ui.components.Segmented

/** Zweite Farbe neben dem Akzent, nur für alles rund um die KI. */
private val Violet = Color(0xFF9D8CFF)
private val Blue = Color(0xFF5BC8F5)

private val periods = listOf(1 to "24 Stunden", 7 to "7 Tage", 30 to "30 Tage")

private val glass = Color(0xFF111114)

private fun Modifier.glow(radius: Int = 22): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return clip(shape).background(glass).border(1.dp, Brush.linearGradient(listOf(Green.copy(alpha = 0.55f), Violet.copy(alpha = 0.25f), Blue.copy(alpha = 0.45f))), shape)
}

@Composable
fun AssistantScreen(model: AppModel) {
    val ai = model.assistant
    val days = ai.days
    val digest = remember(model.mails, days, model.settings.rules, model.verdictStamp) {
        Digest.of(
            model.mails, System.currentTimeMillis() - days * 86_400_000L,
            { Rules.relevant(model.settings.rules, it) }, { model.verdict(it).risk != Risk.NONE },
        )
    }
    val label = periods.first { it.first == days }.second
    // Sobald etwas da ist, einmal von selbst zusammenfassen
    LaunchedEffect(days, ai.state, digest.total > 0) {
        if (ai.state == OnDeviceAi.State.READY && digest.readable.isNotEmpty() && days !in ai.summaries && !ai.thinking) {
            ai.summarize(Prompts.summary(digest.readable, label))
        }
    }
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Aurora()
        Column(Modifier.fillMaxSize()) {
            Header("Überblick", { model.back() })
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 14.dp)) {
                Hero(digest.total, label, ai.thinking)
                Segmented(periods.map { it.second }, periods.indexOfFirst { it.first == days }, Modifier.padding(bottom = 12.dp)) { ai.period(periods[it].first) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile("Relevant", digest.relevant, Green, Modifier.weight(1f))
                    Tile("Ungelesen", digest.unread, Blue, Modifier.weight(1f))
                    Tile("Verdächtig", digest.suspicious, if (digest.suspicious > 0) Yellow else Grey, Modifier.weight(1f))
                }
                Summary(ai, days) { ai.summarize(Prompts.summary(digest.readable, label)) }
                if (digest.infos.isNotEmpty()) {
                    Title("AUF EINEN BLICK")
                    digest.infos.forEach { InfoCard(model, it) }
                }
                if (digest.top.isNotEmpty()) {
                    Title("WICHTIGSTE MAILS")
                    Column(Modifier.fillMaxWidth().glow()) {
                        digest.top.forEach { m ->
                            Row(Modifier.fillMaxWidth().clickable { model.open(m) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(m.from, m.fromAddress, model.settings.logos, 36)
                                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                    Text(m.from, fontSize = 13.sp, color = Grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(m.subject, fontSize = 14.sp, fontWeight = if (m.unread) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (m.unread) Box(Modifier.size(9.dp).clip(CircleShape).background(Green))
                            }
                        }
                    }
                }
                if (digest.total > 0) Spread(digest)
                if (ai.chat.isNotEmpty()) {
                    Title("DEINE FRAGEN")
                    ai.chat.forEach { exchange ->
                        Text(
                            exchange.question,
                            Modifier.padding(start = 40.dp, bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp))
                                .background(Green.copy(alpha = 0.18f)).padding(12.dp),
                            color = White, fontSize = 14.sp,
                        )
                        Column(Modifier.padding(end = 24.dp, bottom = 12.dp).fillMaxWidth().glow(18).animateContentSize().padding(12.dp)) {
                            if (exchange.answer.isEmpty()) Shimmer(2) else Text(exchange.answer, color = White, fontSize = 14.sp, lineHeight = 20.sp)
                        }
                    }
                }
                Text(
                    "Berechnet aus ${model.mails.size} geladenen Mails. Die KI läuft auf deinem Handy, Mailinhalte verlassen es nicht; " +
                        "Google erhält von ML Kit nur Nutzungs- und Leistungsdaten. Antworten können falsch sein.",
                    Modifier.padding(vertical = 16.dp, horizontal = 6.dp), color = Grey, fontSize = 11.sp, lineHeight = 15.sp,
                )
            }
            if (ai.state == OnDeviceAi.State.READY) Ask(ai) { question ->
                ai.question(question, Prompts.question(question, digest.readable.ifEmpty { model.mails }) { model.savedText(it) })
            }
        }
    }
    // Nach einer neuen Frage ans Ende, damit die Antwort zu sehen ist
    LaunchedEffect(ai.chat.size) { if (ai.chat.isNotEmpty()) scroll.animateScrollTo(scroll.maxValue) }
}

/** Langsam ziehende Lichtflecken hinter allem. */
@Composable
private fun Aurora() {
    val t by rememberInfiniteTransition(label = "licht").animateFloat(
        0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "zug",
    )
    val accent = Green
    Canvas(Modifier.fillMaxSize()) {
        fun spot(color: Color, x: Float, y: Float, r: Float) {
            val center = Offset(size.width * x, size.height * y)
            drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center, size.width * r), size.width * r, center)
        }
        spot(accent.copy(alpha = 0.20f), 0.1f + 0.35f * t, 0.04f, 0.8f)
        spot(Violet.copy(alpha = 0.16f), 0.95f - 0.3f * t, 0.14f + 0.06f * t, 0.7f)
        spot(Blue.copy(alpha = 0.10f), 0.5f, 0.55f - 0.1f * t, 0.9f)
    }
}

/** Leuchtende Kugel mit kreisendem Ring; beim Nachdenken dreht sie schneller. */
@Composable
private fun Hero(total: Int, label: String, thinking: Boolean) = Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val move = rememberInfiniteTransition(label = "kugel")
    val turn by move.animateFloat(0f, 360f, infiniteRepeatable(tween(if (thinking) 1600 else 7000, easing = LinearEasing)), label = "drehen")
    val pulse by move.animateFloat(0.9f, 1.05f, infiniteRepeatable(tween(if (thinking) 700 else 2200), RepeatMode.Reverse), label = "puls")
    val accent = Green
    Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.55f), Violet.copy(alpha = 0.25f), Color.Transparent)), size.minDimension / 2 * pulse)
            rotate(turn) {
                drawCircle(
                    Brush.sweepGradient(listOf(accent, Violet, Blue, Color.Transparent, accent)),
                    size.minDimension * 0.34f, style = Stroke(4.dp.toPx()),
                )
            }
        }
        Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(34.dp), tint = White)
    }
    val shown by animateIntAsState(total, tween(700), label = "zahl")
    Text("$shown ${if (total == 1) "neue Mail" else "neue Mails"}", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = White)
    Text("in den letzten $label", color = Grey, fontSize = 13.sp)
}

@Composable
private fun Tile(label: String, value: Int, color: Color, modifier: Modifier) = Column(modifier.glow(18).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val shown by animateIntAsState(value, tween(700), label = label)
    Text("$shown", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = color)
    Text(label, color = Grey, fontSize = 12.sp)
}

@Composable
private fun Title(text: String) =
    Text(text, Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp), color = Grey, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)

/** Pulsierende Balken, solange noch nichts da ist. */
@Composable
private fun Shimmer(lines: Int) {
    val x by rememberInfiniteTransition(label = "warten").animateFloat(-1f, 2f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "glanz")
    repeat(lines) { i ->
        Canvas(Modifier.padding(vertical = 4.dp).fillMaxWidth(if (i == lines - 1) 0.6f else 1f).height(12.dp).clip(CircleShape)) {
            drawRect(Color(0xFF222228))
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Violet.copy(alpha = 0.45f), Color.Transparent), size.width * (x - 0.4f), size.width * (x + 0.4f)))
        }
    }
}

@Composable
private fun Summary(ai: Assistant, days: Int, again: () -> Unit) {
    Title("KURZ GESAGT")
    Column(Modifier.fillMaxWidth().glow().animateContentSize().padding(14.dp)) {
        val text = ai.summaries[days]
        when {
            ai.state == OnDeviceAi.State.DOWNLOADABLE -> {
                Text("Für Zusammenfassungen lädt Android einmalig das Sprachmodell. Am besten im WLAN.", color = White, fontSize = 14.sp)
                TextButton({ ai.download() }) { Text("Modell laden") }
            }
            ai.state == OnDeviceAi.State.LOADING -> {
                Text("Modell wird geladen … ${if (ai.loaded > 0) formatSize(ai.loaded) else ""}", color = White, fontSize = 14.sp)
                LoadingBar()
                TextButton({ ai.check() }) { Text("Stand prüfen") }
            }
            !text.isNullOrEmpty() -> {
                Text(text, color = White, fontSize = 15.sp, lineHeight = 22.sp)
                if (!ai.thinking) TextButton(again) { Text("Neu zusammenfassen") }
            }
            ai.thinking -> Shimmer(4)
            else -> {
                Text("In diesem Zeitraum gibt es nichts zusammenzufassen.", color = Grey, fontSize = 14.sp)
                TextButton(again) { Text("Trotzdem versuchen") }
            }
        }
        ai.problem?.let { Text(it, Modifier.padding(top = 6.dp), color = Yellow, fontSize = 12.sp) }
    }
}

@Composable
private fun InfoCard(model: AppModel, info: Info) {
    val context = LocalContext.current
    val (icon, color) = when (info.kind) {
        "code" -> Icons.Outlined.Key to Green
        "paket" -> Icons.Outlined.LocalShipping to Blue
        "termin" -> Icons.Outlined.Event to Violet
        else -> Icons.Outlined.ReceiptLong to Yellow
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).glow(18).clickable { model.open(info.mail) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Badge(icon, color)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(info.title, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(info.value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = White)
            Text(info.mail.subject, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (info.kind == "code") IconButton({
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Code", info.value))
            model.notice = "Code kopiert"
        }) { Icon(Icons.Outlined.ContentCopy, "Code kopieren", tint = Green) }
    }
}

@Composable
private fun Badge(icon: ImageVector, color: Color) =
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(21.dp), tint = color)
    }

/** Ein Balken, der zeigt, woraus die Post besteht. */
@Composable
private fun Spread(digest: Digest) {
    Title("WOHER DIE POST KOMMT")
    val colors = listOf(Green, Blue, Violet, Yellow, Grey)
    Column(Modifier.fillMaxWidth().glow().padding(14.dp)) {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            digest.categories.forEachIndexed { i, (_, n) -> Box(Modifier.weight(n.toFloat()).height(14.dp).background(colors[i % colors.size])) }
        }
        digest.categories.forEachIndexed { i, (name, n) ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(colors[i % colors.size]))
                Text(name, Modifier.weight(1f).padding(start = 8.dp), fontSize = 13.sp, color = White)
                Text("$n", fontSize = 13.sp, color = Grey)
            }
        }
    }
}

@Composable
private fun Ask(ai: Assistant, send: (String) -> Unit) = Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Black)))) {
    var question by rememberSaveable { mutableStateOf("") }
    fun go(text: String) {
        if (text.isBlank() || ai.thinking) return
        send(text.trim())
        question = ""
    }
    if (question.isEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Was muss ich erledigen?", "Kommt ein Paket?", "Welche Rechnungen sind offen?", "Welche Termine stehen an?").forEach {
            Text(it, Modifier.glow(50).clickable { go(it) }.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 13.sp, color = White)
        }
    }
    Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            question, { question = it }, Modifier.weight(1f), placeholder = { Text("Frag deine Mails …") },
            shape = RoundedCornerShape(24.dp), maxLines = 3,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { go(question) }),
        )
        Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) {
            IconButton({ go(question) }, enabled = question.isNotBlank() && !ai.thinking) {
                Icon(Icons.AutoMirrored.Outlined.Send, "Fragen", tint = if (question.isNotBlank() && !ai.thinking) Green else Grey)
            }
        }
    }
}
