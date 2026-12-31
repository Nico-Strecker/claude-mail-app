package de.nico.mail.ai.ui

import de.nico.mail.App
import de.nico.mail.ai.domain.Chat
import de.nico.mail.core.domain.Addresses
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.ai.domain.Exchange
import de.nico.mail.ai.data.OnDeviceAi
import de.nico.mail.core.model.Mail
import de.nico.mail.AppModel
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.Avatar
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.panel

private val suggestions = listOf(
    "Was muss ich erledigen?",
    "Kommt ein Paket?",
    "Welche Rechnungen sind offen?",
    "Welche Termine stehen an?",
    "Wer schickt mir am meisten Mails?",
    "Was ist noch ungelesen?",
)

/** Der Chat mit der KI als eigenes Fenster: Verlauf oben, Eingabe unten. */
@Composable
fun ChatScreen(model: AppModel) {
    val ai = model.assistant
    var history by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val chat = ai.chat
    fun ask(text: String) {
        if (text.isNotBlank() && !ai.answering) ai.question(text.trim(), model.agentData())
    }
    // Die neueste Nachricht im Blick behalten, auch während die Antwort wächst
    LaunchedEffect(ai.current, chat.size, chat.lastOrNull()?.answer, chat.lastOrNull()?.step) {
        if (chat.isNotEmpty()) list.animateScrollToItem(chat.size)
    }
    Column(Modifier.fillMaxSize()) {
        Header("Frag deine Mails", { model.back() }) {
            Beta()
            if (ai.chats.isNotEmpty()) IconButton({ history = true }) { Icon(Icons.Outlined.History, "Frühere Chats", tint = White) }
            IconButton(ai::newChat) { Icon(Icons.Outlined.Edit, "Neuer Chat", tint = Green) }
        }
        if (chat.isEmpty()) Welcome(Modifier.weight(1f), ai.state == OnDeviceAi.State.READY, ::ask)
        else LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), list,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(chat) { i, exchange -> Debuggable(model, exchange) { Turn(model, exchange, if (i == chat.lastIndex) ({ text -> ask(text) }) else null) } }
            // Anker zum Ans-Ende-Rollen
            item { Spacer(Modifier.height(1.dp)) }
        }
        if (ai.state == OnDeviceAi.State.READY) Input(ai.answering, ::ask)
    }
    if (history) History(ai) { history = false }
}

/** Die KI-Antworten sind noch nicht ausgereift; das soll man sehen. */
@Composable
internal fun Beta() = Text(
    "BETA", Modifier.padding(end = 4.dp).border(1.dp, Green.copy(alpha = 0.6f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
    color = Green, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
)

@Composable
private fun Sparkle(size: Int) = Box(Modifier.size(size.dp).clip(CircleShape).background(GreenDark), contentAlignment = Alignment.Center) {
    Icon(Icons.Rounded.AutoAwesome, null, Modifier.size((size * 0.55f).dp), tint = Green)
}

/** Leerer Chat: Begrüßung und Vorschläge zum Antippen. */
@Composable
private fun Welcome(modifier: Modifier, ready: Boolean, ask: (String) -> Unit) = Column(
    modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Sparkle(56)
    Text("Was möchtest du wissen?", Modifier.padding(top = 16.dp), color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Text(
        if (ready) "Die KI läuft auf deinem Handy. Mailinhalte verlassen es nicht; Google erhält von ML Kit nur Nutzungs- und Leistungsdaten."
        else "Das Sprachmodell ist noch nicht bereit. Du lädst es im Überblick.",
        Modifier.padding(top = 6.dp, bottom = 22.dp), color = Grey, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
    )
    if (ready) suggestions.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { text ->
                Box(Modifier.weight(1f).height(72.dp).panel(18).clickable { ask(text) }.padding(14.dp), contentAlignment = Alignment.CenterStart) {
                    Text(text, color = White, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
    }
}

/** Eine Frage rechts als Blase, die Antwort links als freier Text. */
@Composable
private fun Turn(model: AppModel, exchange: Exchange, choose: ((String) -> Unit)?) = Column(Modifier.fillMaxWidth()) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Text(
            exchange.question,
            Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(20.dp, 6.dp, 20.dp, 20.dp)).background(GreenDark).padding(horizontal = 16.dp, vertical = 11.dp),
            color = White, fontSize = 15.sp, lineHeight = 21.sp,
        )
    }
    Row(Modifier.padding(top = 14.dp)) {
        Sparkle(28)
        Column(Modifier.weight(1f).padding(start = 10.dp).animateContentSize()) {
            if (exchange.answer.isEmpty()) {
                Thinking(exchange.step)
                LeaveHint()
            }
            else Answer(model, exchange, choose)
        }
    }
}

/** Die KI rechnet nur, solange die App offen ist; den Chat darf man verlassen. */
@Composable
private fun LeaveHint() {
    val context = LocalContext.current
    val notified = remember { androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled() }
    Text(
        "Du kannst den Chat verlassen und in der App weitermachen. " +
            if (notified) "Du bekommst eine Benachrichtigung, sobald die Antwort da ist." else "Die Antwort wartet dann hier.",
        Modifier.padding(top = 8.dp), color = Grey, fontSize = 12.sp, lineHeight = 17.sp,
    )
}

@Composable
private fun Thinking(step: String) {
    val pulse = rememberInfiniteTransition(label = "denkt")
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            val light by pulse.animateFloat(
                0.25f, 1f, infiniteRepeatable(tween(520, delayMillis = i * 140), RepeatMode.Reverse), label = "punkt",
            )
            Box(Modifier.size(7.dp).alpha(light).background(Green, CircleShape))
        }
    }
    if (step.isNotEmpty()) Text(step, Modifier.padding(top = 6.dp), color = Grey, fontSize = 12.sp)
}

@Composable
private fun Answer(model: AppModel, exchange: Exchange, choose: ((String) -> Unit)?) {
    val context = LocalContext.current
    SelectionContainer { Text(exchange.answer, Modifier.padding(top = 3.dp), color = White, fontSize = 15.sp, lineHeight = 23.sp) }
    exchange.sources.take(3).forEach { Source(model, it) }
    // Antworten zum Antippen nur bei der neuesten Nachricht
    if (choose != null) exchange.choices.forEach { choice -> Action(choice, false) { choose(choice) } }
    if (choose != null && exchange.used == Assistant.ASK_TO) OtherRecipient(model, exchange.choices, choose)
    exchange.draft?.takeIf { exchange.choices.isEmpty() }?.let { draft ->
        when {
            draft.sent -> Text("Gesendet", Modifier.padding(top = 10.dp), color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            draft.edited != null -> Action("Weiter bearbeiten", true) { model.openPrepared(draft, false) }
            draft.quote.isEmpty() -> Action("Ansehen und bearbeiten", true) { model.openPrepared(draft, false) }
            else -> {
                Action("Als Antwort öffnen", true) { model.openPrepared(draft, true) }
                Action("Als neue Mail öffnen", false) { model.openPrepared(draft, false) }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Antwort", exchange.answer))
            model.notice = "Antwort kopiert"
        }, Modifier.size(36.dp)) { Icon(Icons.Outlined.ContentCopy, "Antwort kopieren", Modifier.size(17.dp), tint = Grey) }
        Text(exchange.used, Modifier.weight(1f).padding(start = 4.dp), color = Grey, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Action(label: String, strong: Boolean, click: () -> Unit) = Text(
    label,
    Modifier.padding(top = 8.dp).clip(CircleShape).background(if (strong) Green else Black).border(1.dp, Green.copy(alpha = 0.6f), CircleShape)
        .clickable(onClick = click).padding(horizontal = 18.dp, vertical = 10.dp),
    color = if (strong) Black else Green, fontSize = 14.sp, fontWeight = FontWeight.Bold,
)

/** Eigene Eingabe für den Empfänger: Vorschläge beim Tippen oder eine ganz neue Adresse. */
@Composable
private fun OtherRecipient(model: AppModel, offered: List<String>, pick: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val contacts = remember { model.contacts() }
    val typed = text.trim()
    val hits = remember(typed) { if (typed.length < 2) emptyList() else Addresses.find(contacts, typed, 4).filterNot { it.address in offered } }
    val valid = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}").matches(typed)
    OutlinedTextField(
        text, { text = it }, Modifier.fillMaxWidth().padding(top = 10.dp), singleLine = true, shape = RoundedCornerShape(24.dp),
        placeholder = { Text("Andere Adresse oder Name", color = Grey, fontSize = 14.sp) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (valid) pick(typed) }),
    )
    hits.forEach { contact ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { pick(contact.address) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
            if (contact.name.isNotEmpty()) Text(contact.name, color = White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(contact.address, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (valid) Action("„$typed“ übernehmen", true) { pick(typed) }
}

/** Eine gelesene Mail zum Nachsehen. */
@Composable
private fun Source(model: AppModel, m: Mail) = Row(
    Modifier.fillMaxWidth().padding(top = 8.dp).panel(16).clickable { model.open(m) }.padding(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Avatar(m.from, m.fromAddress, model.settings.logos, 30, risk = model.verdict(m).risk, trusted = model.trustedSender(m))
    Column(Modifier.weight(1f).padding(start = 10.dp)) {
        Text(m.from, color = Grey, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(m.subject, color = White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Input(busy: Boolean, send: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val ready = text.isNotBlank() && !busy
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).clip(RoundedCornerShape(28.dp))
            .border(1.dp, if (text.isEmpty()) Line else Green.copy(alpha = 0.6f), RoundedCornerShape(28.dp)).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
            if (text.isEmpty()) Text("Frag etwas …", color = Grey, fontSize = 15.sp)
            BasicTextField(
                text, { text = it }, Modifier.fillMaxWidth(), maxLines = 5,
                textStyle = TextStyle(color = White, fontSize = 15.sp, lineHeight = 21.sp), cursorBrush = SolidColor(Green),
            )
        }
        Box(
            Modifier.padding(start = 8.dp).size(42.dp).clip(CircleShape).background(if (ready) Green else GreenDark)
                .clickable(enabled = ready, onClickLabel = "Fragen") {
                    send(text)
                    text = ""
                },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.ArrowUpward, "Fragen", tint = if (ready) Black else Grey) }
    }
}

/** Frühere Chats zum Öffnen oder Löschen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun History(ai: Assistant, close: () -> Unit) = ModalBottomSheet(close) {
    Text("Frühere Chats", Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(ai.chats.asReversed()) { _, chat ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (chat.id == ai.current) GreenDark else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { ai.open(chat.id); close() }.padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(chat.title, Modifier.weight(1f), color = if (chat.id == ai.current) Green else White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton({ ai.delete(chat.id) }) { Icon(Icons.Outlined.Close, "Chat löschen", Modifier.size(18.dp), tint = Grey) }
            }
        }
    }
}
