package de.nico.mail.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import de.nico.mail.ui.components.panel
import de.nico.mail.ui.GreenDark
import de.nico.mail.ui.Line
import de.nico.mail.ui.tint

private val periods = listOf(1 to "24 Stunden", 7 to "7 Tage", 30 to "30 Tage")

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
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header("Überblick", { model.back() })
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 14.dp)) {
                Hero(digest.total, label)
                Segmented(periods.map { it.second }, periods.indexOfFirst { it.first == days }, Modifier.padding(bottom = 12.dp)) { ai.period(periods[it].first) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile("Relevant", digest.relevant, Green, Modifier.weight(1f))
                    Tile("Ungelesen", digest.unread, White, Modifier.weight(1f))
                    Tile("Verdächtig", digest.suspicious, if (digest.suspicious > 0) Yellow else Grey, Modifier.weight(1f))
                }
                Summary(ai, days) { ai.summarize(Prompts.summaries(digest.readable, label)) }
                if (digest.infos.isNotEmpty()) {
                    Title("AUF EINEN BLICK")
                    digest.infos.forEach { InfoCard(model, it) }
                }
                if (digest.top.isNotEmpty()) {
                    Title("WICHTIGSTE MAILS")
                    Column(Modifier.fillMaxWidth().panel(18)) {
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
                if (ai.chats.isNotEmpty()) {
                    Title("DEINE FRAGEN")
                    Chats(ai)
                    ai.chat.forEach { exchange ->
                        Text(
                            exchange.question,
                            Modifier.padding(start = 40.dp, bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp))
                                .background(GreenDark).padding(12.dp),
                            color = White, fontSize = 14.sp,
                        )
                        Column(Modifier.padding(end = 24.dp, bottom = 12.dp).fillMaxWidth().panel(18).animateContentSize().padding(12.dp)) {
                            if (exchange.answer.isEmpty()) {
                                Text(exchange.step, Modifier.padding(bottom = 8.dp), color = Grey, fontSize = 13.sp)
                                LoadingBar()
                            } else {
                                Text(exchange.answer, color = White, fontSize = 14.sp, lineHeight = 20.sp)
                                // Die gelesenen Mails zum Nachsehen
                                exchange.sources.take(3).forEach { m ->
                                    Text(
                                        "↗ ${m.from}: ${m.subject}",
                                        Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(GreenDark)
                                            .clickable { model.open(m) }.padding(horizontal = 10.dp, vertical = 7.dp),
                                        color = Green, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (exchange.used.isNotEmpty()) Text(exchange.used, Modifier.padding(top = 8.dp), color = Grey, fontSize = 11.sp)
                            }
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
                ai.question(question, model.agentData())
            }
        }
    }
    // Nach einer neuen Frage ans Ende, damit die Antwort zu sehen ist
    LaunchedEffect(ai.chat.size, ai.chat.lastOrNull()?.answer) { if (ai.chat.isNotEmpty()) scroll.animateScrollTo(scroll.maxValue) }
}

/** Die wichtigste Zahl groß, passend zu den übrigen Karten. */
@Composable
private fun Hero(total: Int, label: String) = Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).panel(18).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Badge(Icons.Rounded.AutoAwesome)
    val shown by animateIntAsState(total, tween(600), label = "zahl")
    Column(Modifier.padding(start = 12.dp)) {
        Text("$shown ${if (total == 1) "neue Mail" else "neue Mails"}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = White)
        Text("in den letzten $label", color = Grey, fontSize = 13.sp)
    }
}

@Composable
private fun Tile(label: String, value: Int, color: Color, modifier: Modifier) = Column(modifier.panel(18).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val shown by animateIntAsState(value, tween(700), label = label)
    Text("$shown", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = color)
    Text(label, color = Grey, fontSize = 12.sp)
}

@Composable
private fun Title(text: String) =
    Text(text, Modifier.padding(start = 6.dp, top = 18.dp, bottom = 6.dp), color = Grey, fontSize = 12.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Summary(ai: Assistant, days: Int, again: () -> Unit) {
    Title("KURZ GESAGT")
    Column(Modifier.fillMaxWidth().panel(18).animateContentSize().padding(14.dp)) {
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
            else -> {
                if (!text.isNullOrEmpty()) Text(text, color = White, fontSize = 15.sp, lineHeight = 22.sp)
                if (ai.summarizing) LoadingBar(Modifier.padding(top = 8.dp))
                else TextButton(again) { Text(if (text.isNullOrEmpty()) "Zusammenfassen" else "Neu zusammenfassen") }
            }
        }
        ai.problem?.let { Text(it, Modifier.padding(top = 6.dp), color = Yellow, fontSize = 12.sp) }
    }
}

@Composable
private fun InfoCard(model: AppModel, info: Info) {
    val context = LocalContext.current
    val icon = when (info.kind) {
        "code" -> Icons.Outlined.Key
        "paket" -> Icons.Outlined.LocalShipping
        "termin" -> Icons.Outlined.Event
        else -> Icons.Outlined.ReceiptLong
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).panel(18).clickable { model.open(info.mail) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Badge(icon)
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
private fun Badge(icon: ImageVector) =
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(GreenDark), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(19.dp), tint = Green)
    }

/** Ein Balken, der zeigt, woraus die Post besteht. */
@Composable
private fun Spread(digest: Digest) {
    Title("WOHER DIE POST KOMMT")
    val colors = listOf(Green, tint(0.7f), tint(0.45f), Grey, Line)
    Column(Modifier.fillMaxWidth().panel(18).padding(14.dp)) {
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

/** Die Gespräche als Reihe zum Umschalten; das offene lässt sich löschen. */
@Composable
private fun Chats(ai: Assistant) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    @Composable
    fun Pill(text: String, selected: Boolean, click: () -> Unit, end: (@Composable () -> Unit)? = null) = Row(
        Modifier.clip(CircleShape).background(if (selected) GreenDark else Color.Transparent).border(1.dp, if (selected) Green else Line, CircleShape)
            .clickable(onClick = click).padding(start = 14.dp, end = if (end == null) 14.dp else 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = if (selected) Green else White, fontSize = 13.sp, maxLines = 1)
        end?.invoke()
    }
    Pill("+ Neu", ai.chats.none { it.id == ai.current }, ai::newChat)
    ai.chats.asReversed().forEach { chat ->
        val open = chat.id == ai.current
        Pill(chat.title, open, { ai.open(chat.id) }, if (!open) null else ({
            Icon(Icons.Outlined.Close, "Chat löschen", Modifier.padding(start = 6.dp).size(18.dp).clip(CircleShape).clickable { ai.delete(chat.id) }, tint = Grey)
        }))
    }
}

@Composable
private fun Ask(ai: Assistant, send: (String) -> Unit) = Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Black)))) {
    var question by rememberSaveable { mutableStateOf("") }
    fun go(text: String) {
        if (text.isBlank() || ai.answering) return
        send(text.trim())
        question = ""
    }
    if (question.isEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            "Was muss ich erledigen?",
            "Kommt ein Paket?",
            "Welche Rechnungen sind offen?",
            "Welche Termine stehen an?",
            "Welcher Absender schickt mir am meisten Mails?",
            "Was ist noch ungelesen?",
            "Welche Mails haben Anhänge?",
        ).forEach {
            Text(it, Modifier.panel(50).clickable { go(it) }.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 13.sp, color = White)
        }
    }
    Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            question, { question = it }, Modifier.weight(1f), placeholder = { Text("Frag deine Mails …") },
            shape = RoundedCornerShape(24.dp), maxLines = 3,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { go(question) }),
        )
        Box(Modifier.width(52.dp), contentAlignment = Alignment.Center) {
            IconButton({ go(question) }, enabled = question.isNotBlank() && !ai.answering) {
                Icon(Icons.AutoMirrored.Outlined.Send, "Fragen", tint = if (question.isNotBlank() && !ai.answering) Green else Grey)
            }
        }
    }
}
