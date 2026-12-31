package de.nico.mail.compose.ui

import de.nico.mail.core.model.Mail
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.ai.domain.Draft
import de.nico.mail.core.domain.Addresses
import de.nico.mail.AppModel
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.ai.ui.Beta
import kotlinx.coroutines.launch

/** Mail vorschreiben: Art wählen, Rückfragen beantworten, Empfänger wählen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftSheet(model: AppModel, start: String, to: String, close: () -> Unit, use: (to: String, subject: String, body: String) -> Unit) {
    val scope = rememberCoroutineScope()
    val stored = remember { model.answers }
    var wish by remember { mutableStateOf(start) }
    var kind by remember { mutableStateOf(Draft.kind(start)) }
    var answers by remember { mutableStateOf(stored + Draft.known(start)) }
    var extra by remember { mutableStateOf(listOf<Draft.Question>()) }
    var keep by remember { mutableStateOf(true) }
    var chosen by remember { mutableStateOf(to) }
    var busy by remember { mutableStateOf("") }
    var own by remember { mutableStateOf(model.templates) }
    var picked by remember { mutableStateOf<Draft.Own?>(null) }
    var naming by remember { mutableStateOf<String?>(null) }
    var forgotten by remember { mutableStateOf(false) }
    val contacts = remember { model.contacts() }
    var search by remember { mutableStateOf(Draft.recipient(start).ifEmpty { Addresses.named(contacts, start) }) }
    val hits = remember(search) { if (search.isBlank()) contacts.filterNot { it.automatic }.take(4) else Addresses.find(contacts, search, 5) }
    val questions = extra + kind.questions

    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Panel) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(20.dp), tint = Green)
                Text("Mail vorschreiben", Modifier.padding(start = 8.dp, end = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Beta()
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Eigene Vorlagen zuerst
                own.forEach { t ->
                    Chip(t.name, t == picked) {
                        picked = t
                        kind = Draft.kinds.last()
                        wish = t.wish
                        extra = t.asked()
                        answers = answers.filterKeys { !it.startsWith("frage") } + Draft.known(t.wish)
                    }
                }
                Draft.kinds.forEach { k ->
                    Chip(k.name, picked == null && k == kind) { picked = null; kind = k; extra = emptyList() }
                }
            }
            picked?.let { t ->
                TextButton({ own = own - t; model.templates = own; picked = null; extra = emptyList() }) { Text("Vorlage „${t.name}“ löschen", color = Grey) }
            }
            Field("Was willst du schreiben?", wish, "z. B. Tisch für 4 Personen am Freitag") { wish = it }
            // Freie Mails: das Modell fragt nach, was ihm noch fehlt
            if (kind.name == "Freie Mail" && wish.isNotBlank()) TextButton({
                busy = "Überlege Rückfragen …"
                scope.launch {
                    extra = model.assistant.ask(Draft.questionsPrompt(wish))?.let(Draft::questions).orEmpty()
                    busy = if (extra.isEmpty()) "Keine weiteren Rückfragen." else ""
                }
            }) { Text("Was fehlt noch?") }
            questions.forEach { q -> Field(q.label, answers[q.key].orEmpty(), q.hint) { answers = answers + (q.key to it) } }
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable { keep = !keep }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(if (keep) GreenDark else Panel).border(1.dp, if (keep) Green else Line, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) { if (keep) Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = Green) }
                Text("Name und Telefon merken (nur auf diesem Handy)", Modifier.padding(start = 10.dp), color = Grey, fontSize = 13.sp)
            }

            if (stored.isNotEmpty() && !forgotten) TextButton({
                model.answers = emptyMap()
                forgotten = true
                keep = false
                answers = answers - setOf("name", "telefon")
            }) { Text("Gemerkte Angaben löschen", color = Grey) }
            val name = naming
            if (name == null) {
                if (wish.isNotBlank()) TextButton({ naming = picked?.name.orEmpty() }) { Text("Als eigene Vorlage speichern") }
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Field("Name der Vorlage", name, "z. B. Stammtisch") { naming = it } }
                TextButton({
                    val new = Draft.Own(name.trim(), wish, extra.map { it.label })
                    own = Draft.keep(own, new)
                    model.templates = own
                    picked = new
                    kind = Draft.kinds.last()
                    naming = null
                }, enabled = name.isNotBlank()) { Text("Speichern") }
            }

            Text("An wen?", Modifier.padding(top = 4.dp), fontWeight = FontWeight.Bold)
            if (chosen.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(chosen.trim().trimEnd(','), Modifier.weight(1f), color = Green, maxLines = 2, overflow = TextOverflow.Ellipsis)
                TextButton({ chosen = "" }) { Text("Ändern") }
            } else {
                Field("Name oder Adresse suchen", search, "") { search = it }
                hits.forEach { c ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { chosen = c.address }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        if (c.name.isNotEmpty()) Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.address + if (c.automatic) " · automatischer Absender" else "", color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if ('@' in search) TextButton({ chosen = search.trim() }) { Text("„${search.trim()}“ nehmen") }
                else if (hits.isEmpty()) Text("Keine Adresse gefunden. Du kannst sie auch später eintragen.", color = Grey, fontSize = 13.sp)
            }

            if (busy.isNotEmpty()) Text(busy, color = Grey, fontSize = 13.sp)
            Button(
                {
                    val all = answers.mapValues { it.value.trim() }
                    if (keep) model.answers = stored + kind.questions.filter { it.keep }.associate { it.key to all[it.key].orEmpty() }
                    val facts = questions.mapNotNull { q -> all[q.key]?.takeIf { it.isNotEmpty() }?.let { q.label to it } }
                    val chosenKind = kind
                    val asked = questions
                    busy = "Schreibe …"
                    scope.launch {
                        val written = model.assistant.ask(Draft.writePrompt(chosenKind, wish, facts))?.let { Draft.read(it, facts.map { f -> f.second }) }
                            ?: Draft.plain(chosenKind, wish, all, asked)
                        use(chosen, written.subject, written.body)
                    }
                },
                Modifier.fillMaxWidth(), enabled = !busy.endsWith("…"), shape = CircleShape,
            ) {
                if (busy == "Schreibe …") CircularProgressIndicator(Modifier.padding(end = 8.dp).size(16.dp), strokeWidth = 2.dp)
                Text("Mail vorschreiben")
            }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, click: () -> Unit) = Text(
    label,
    Modifier.clip(CircleShape).background(if (on) GreenDark else Panel).border(1.dp, if (on) Green else Line, CircleShape)
        .clickable(onClick = click).padding(horizontal = 14.dp, vertical = 8.dp),
    color = if (on) Green else Grey, fontSize = 13.sp,
)

@Composable
private fun Field(label: String, value: String, hint: String, change: (String) -> Unit) = Column {
    OutlinedTextField(
        value, change, Modifier.fillMaxWidth(), label = { Text(label) }, placeholder = { Text(hint) }, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}
