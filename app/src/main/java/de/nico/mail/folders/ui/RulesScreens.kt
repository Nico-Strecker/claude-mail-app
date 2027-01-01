package de.nico.mail.folders.ui

import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.saveable.rememberSaveable
import de.nico.mail.core.designsystem.Line
import androidx.compose.material.icons.outlined.Star
import de.nico.mail.core.designsystem.White
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Archive
import de.nico.mail.core.model.RuleAction
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Subject
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.AppModel
import de.nico.mail.Screen
import de.nico.mail.core.designsystem.GradientPill
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.Input
import de.nico.mail.core.designsystem.MailSwitch
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.core.designsystem.PillBorder
import de.nico.mail.core.designsystem.PillFill
import de.nico.mail.core.designsystem.Red
import de.nico.mail.core.designsystem.Segmented
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.designsystem.verticalScrollable
import de.nico.mail.inbox.domain.Ticker
import de.nico.mail.core.model.Condition
import de.nico.mail.core.model.Field
import de.nico.mail.core.model.Folder
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Rule
import de.nico.mail.core.model.TickerMode

private fun icon(field: Field) = when (field) {
    Field.FROM -> Icons.Outlined.Person
    Field.SUBJECT -> Icons.Outlined.Subject
    Field.ATTACHMENT -> Icons.Outlined.AttachFile
    Field.AGE -> Icons.Outlined.Schedule
}

private fun icon(action: RuleAction) = when (action) {
    RuleAction.READ -> Icons.Outlined.DoneAll
    RuleAction.ARCHIVE -> Icons.Outlined.Archive
    RuleAction.TRASH -> Icons.Outlined.Delete
    RuleAction.SPAM -> Icons.Outlined.Report
    RuleAction.RELEVANT -> Icons.Outlined.Star
    RuleAction.SILENT -> Icons.Outlined.NotificationsOff
}

private fun describe(c: Condition) = when (c.field) {
    Field.ATTACHMENT -> "Hat einen Anhang"
    Field.AGE -> "Älter als ${c.value} Tage"
    else -> "${c.field.label} enthält „${c.value}“"
}

@Composable
private fun Card(content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(vertical = 6.dp).panel(20).padding(14.dp).animateContentSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

/** Vorschlag aus der ersten Bedingung: aus „info@muster.de“ wird „Muster“. */
private fun suggestion(c: Condition?, taken: List<String>): String {
    val base = when (c?.field) {
        Field.FROM -> c.value.substringAfter('@').let { if ('.' in it) it.split('.').dropLast(1).last() else it }
        Field.SUBJECT -> c.value
        Field.ATTACHMENT -> "Mit Anhang"
        Field.AGE -> "Älter als ${c.value} Tage"
        null -> ""
    }.take(30).replaceFirstChar { it.uppercase() }
    if (base.isEmpty()) return ""
    return generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base $it" }.first { name -> taken.none { it.equals(name, true) } }
}

/**
 * Anlegen in drei Schritten: welche Mails, was passiert, wie heißt es. Beim Bearbeiten sind alle Schritte
 * frei anwählbar und Speichern geht jederzeit.
 */
@Composable
private fun Steps(
    title: String, editing: Boolean, close: () -> Unit, ready: Boolean, valid: Boolean, save: () -> Unit,
    content: @Composable (Int) -> Unit,
) {
    var step by rememberSaveable { mutableStateOf(0) }
    val names = listOf("Welche Mails", "Was passiert", "Name")
    fun back() = if (step > 0) step-- else close()
    BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize()) {
        Header(title, ::back)
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            names.forEachIndexed { i, label ->
                val line by animateColorAsState(if (i <= step) Green else Line, label = "schritt")
                Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(enabled = editing || i < step || ready) { step = i }.padding(vertical = 6.dp)) {
                    Box(Modifier.fillMaxWidth().height(4.dp).background(line, CircleShape))
                    Text(label, Modifier.padding(top = 6.dp), color = if (i == step) White else Grey, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
        AnimatedContent(
            step, Modifier.weight(1f),
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
            },
            label = "seite",
        ) { at ->
            Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 14.dp).padding(bottom = 24.dp)) { content(at) }
        }
        Row(Modifier.padding(14.dp).imePadding(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Beim Bearbeiten muss man nicht bis ans Ende
            if (editing && step < 2) TextButton(save, Modifier.height(52.dp), enabled = valid) { Text("Speichern") }
            Button(
                { if (step < 2) step++ else save() }, Modifier.weight(1f).height(52.dp),
                enabled = if (step < 2) ready else valid, shape = CircleShape,
            ) { Text(if (step < 2) "Weiter" else "Speichern", fontWeight = FontWeight.Bold) }
        }
    }
}

/** Zeigt, was gerade passen würde: die Zahl und die neuesten Beispiele. */
@Composable
private fun Preview(hits: List<Mail>) = Card {
    Text(
        when (hits.size) { 0 -> "Passt gerade auf keine Mail"; 1 -> "Passt gerade auf 1 Mail"; else -> "Passt gerade auf ${hits.size} Mails" },
        fontWeight = FontWeight.Bold, color = if (hits.isEmpty()) Grey else Green,
    )
    hits.take(4).forEach { m ->
        Column {
            Text(m.from, fontSize = 13.sp, color = White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(m.subject, fontSize = 12.sp, color = Grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Letzter Schritt: alles in einem Satz, darunter der Name (schon vorgeschlagen). */
@Composable
private fun NameStep(summary: String, name: String, duplicate: Boolean, change: (String) -> Unit) {
    Card { Text(summary, color = White, fontSize = 15.sp, lineHeight = 22.sp) }
    Input("Name", name, Modifier.padding(top = 8.dp), onChange = change)
    if (duplicate) Text("Diesen Namen gibt es schon.", Modifier.padding(top = 4.dp), color = Red)
}

/** Bedingungen einer Gruppe samt Eingabe für die nächste. */
@Composable
private fun Conditions(conditions: List<Condition>, joiner: String, senders: List<String>, change: (List<Condition>) -> Unit) {
    var field by remember { mutableStateOf(Field.FROM) }
    var value by remember { mutableStateOf("") }
    // Angetippte Bedingung; Änderungen gelten sofort, damit beim Speichern nichts verloren geht
    var editing by remember { mutableStateOf<Int?>(null) }
    fun update(v: String) {
        value = v
        val i = editing ?: return
        if (v.isNotBlank() && i in conditions.indices) change(conditions.mapIndexed { j, c -> if (j == i) Condition(field, v.trim()) else c })
    }
    fun finish() {
        editing = null
        value = ""
    }
    fun add(v: String) {
        val i = editing
        if (i != null && i in conditions.indices) change(conditions.mapIndexed { j, c -> if (j == i) Condition(field, v) else c }.distinct())
        else change((conditions + Condition(field, v)).distinct())
        finish()
    }
    conditions.forEachIndexed { i, c ->
        if (i > 0) Text(joiner, color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp))
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(GreenDark)
                .border(1.5.dp, if (editing == i) Green else GreenDark, CircleShape)
                .clickable { editing = i; field = c.field; value = c.value }.padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon(c.field), null, Modifier.size(18.dp), tint = Green)
            Text(describe(c), Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton({ finish(); change(conditions - c) }) { Icon(Icons.Outlined.Close, "Entfernen", Modifier.size(18.dp)) }
        }
    }
    Segmented(Field.entries.map { it.label }, field.ordinal) { field = Field.entries[it]; finish() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (field == Field.ATTACHMENT) Text("Mail hat einen Anhang", Modifier.weight(1f), color = Grey)
        else if (field == Field.AGE) Input("Tage", value, Modifier.weight(1f), KeyboardType.Number) { update(it.filter(Char::isDigit).take(5)) }
        else Input("enthält …", value, Modifier.weight(1f)) { update(it) }
        GradientPill(Modifier.padding(start = 10.dp).size(48.dp), {
            if (field == Field.ATTACHMENT) add("") else if (value.isNotBlank()) add(value.trim())
        }) { Icon(if (editing == null) Icons.Outlined.Add else Icons.Outlined.Check, if (editing == null) "Bedingung hinzufügen" else "Änderung fertig", tint = Green) }
    }
    // Vorschläge aus den eigenen Mails: "muster" findet benachrichtigungen@muster.example
    if (field == Field.FROM && value.length >= 2) {
        senders.asSequence().filter { it.contains(value.trim(), true) }.take(5).forEach { address ->
            Text(
                address, Modifier.fillMaxWidth().clip(CircleShape).clickable { add(address) }.padding(horizontal = 14.dp, vertical = 8.dp),
                color = Green, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Absenderadressen, häufigste zuerst. */
@Composable
private fun rememberSenders(model: AppModel): List<String> = remember(model.visibleMails) {
    model.visibleMails.groupingBy { it.fromAddress.lowercase() }.eachCount().entries
        .sortedByDescending { it.value }.map { it.key }.filter { it.isNotEmpty() }
}

@Composable
private fun Switched(title: String, hint: String, on: Boolean, set: (Boolean) -> Unit) = Card {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title)
            Text(hint, color = Grey, fontSize = 12.sp)
        }
        MailSwitch(on, set)
    }
}

@Composable
private fun SaveButton(label: String, enabled: Boolean, save: () -> Unit) =
    Button(save, Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp), enabled = enabled, shape = CircleShape) {
        Text(label, fontWeight = FontWeight.Bold)
    }

/** Editor für virtuelle Ordner. */
@Composable
fun FolderEditScreen(model: AppModel, original: String?) {
    val existing = model.folders.firstOrNull { it.name == original }
    var typed by rememberSaveable { mutableStateOf(existing?.name) }
    var conditions by remember { mutableStateOf(existing?.conditions ?: emptyList()) }
    var all by remember { mutableStateOf(existing?.all ?: false) }
    var hide by remember { mutableStateOf(existing?.hide ?: false) }
    var ticker by remember { mutableStateOf(existing?.ticker ?: TickerMode.BOTH) }
    // Ohne eigene Eingabe gilt der Vorschlag
    val name = typed ?: suggestion(conditions.firstOrNull(), model.folders.map { it.name })
    val duplicate = model.folders.any { it.name.equals(name.trim(), true) && it.name != original }
    val draft = Folder(name.trim(), conditions, hide, ticker, existing?.manual ?: emptySet(), all)
    val senders = rememberSenders(model)
    // Ein leerer Ordner zum Einsortieren von Hand ist erlaubt
    val valid = name.isNotBlank() && !duplicate

    Steps(
        if (existing == null) "Neuer Ordner" else "Ordner bearbeiten", existing != null, { model.back() }, ready = true, valid = valid,
        save = {
            model.saveFolders(model.folders.filterNot { it.name == original } + draft)
            model.back()
        },
    ) { step ->
        when (step) {
            0 -> {
                Card {
                    Text("Welche Mails gehören hinein?", fontWeight = FontWeight.Bold)
                    Segmented(listOf("Eine reicht (ODER)", "Alle nötig (UND)"), if (all) 1 else 0) { all = it == 1 }
                    Conditions(conditions, if (all) "UND" else "ODER", senders) { conditions = it }
                    if (conditions.isEmpty()) Text("Ohne Bedingung sortierst du Mails von Hand ein.", color = Grey, fontSize = 13.sp)
                }
                if (conditions.isNotEmpty()) Preview(remember(conditions, all, model.visibleMails) { model.visibleMails.filter(draft::matches) })
            }
            1 -> {
                Switched("Aus Haupt-Posteingang ausblenden", "Mails erscheinen nur in diesem Ordner", hide) { hide = it }
                Card {
                    Text("Im Ticker zeigen", fontWeight = FontWeight.Bold)
                    TickerMode.entries.forEach { mode ->
                        Text(
                            mode.label,
                            Modifier.fillMaxWidth().clip(CircleShape).background(if (ticker == mode) GreenDark else Panel)
                                .clickable { ticker = mode }.padding(horizontal = 16.dp, vertical = 10.dp),
                            color = if (ticker == mode) Green else Grey,
                        )
                    }
                }
            }
            else -> {
                val which = conditions.joinToString(if (all) " und " else " oder ", transform = ::describe).ifEmpty { "Von Hand einsortierte Mails" }
                NameStep(which + if (hide) "\n→ nur in diesem Ordner" else "\n→ auch im Posteingang", name, duplicate) { typed = it }
                if (existing != null) TextButton({
                    model.saveFolders(model.folders - existing)
                    model.home()
                }) { Text("Ordner löschen (Mails bleiben erhalten)", color = Red) }
            }
        }
    }
}

@Composable
fun RulesScreen(model: AppModel) {
    Column(Modifier.fillMaxSize()) {
        Header("Regeln", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 14.dp)) {
            Text("Was mit Mails passiert, die passen, legst du je Regel fest.", color = Grey, fontSize = 13.sp)
            model.settings.rules.forEach { rule ->
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp).panel(20).clickable { model.go(Screen.RuleEdit(rule.name)) }.padding(14.dp),
                ) {
                    Text(rule.name, fontWeight = FontWeight.Bold)
                    Text(
                        rule.groups.joinToString("  ODER  ") { g -> g.joinToString(" UND ", transform = ::describe) },
                        color = Grey, fontSize = 13.sp,
                    )
                    Text("→ ${rule.action.label}", color = Green, fontSize = 13.sp)
                }
            }
            SaveButton("+ Neue Regel", true) { model.go(Screen.RuleEdit(null)) }
        }
    }
}

@Composable
fun RuleEditScreen(model: AppModel, original: String?) {
    val rules = model.settings.rules
    val existing = rules.firstOrNull { it.name == original }
    var typed by rememberSaveable { mutableStateOf(existing?.name) }
    var groups by remember { mutableStateOf(existing?.groups ?: listOf(emptyList())) }
    var old by remember { mutableStateOf(existing != null && existing.since == 0L) }
    var action by remember { mutableStateOf(existing?.action ?: RuleAction.READ) }
    val filled = groups.filter { it.isNotEmpty() }
    val name = typed ?: suggestion(filled.firstOrNull()?.firstOrNull(), rules.map { it.name })
    val duplicate = rules.any { it.name.equals(name.trim(), true) && it.name != original }
    val senders = rememberSenders(model)

    Steps(
        if (existing == null) "Neue Regel" else "Regel bearbeiten", existing != null, { model.back() },
        ready = filled.isNotEmpty(), valid = name.isNotBlank() && !duplicate && filled.isNotEmpty(),
        save = {
            val since = if (old) 0L else existing?.since?.takeIf { it > 0 } ?: System.currentTimeMillis()
            model.saveRules(rules.filterNot { it.name == original } + Rule(name.trim(), filled, since, action))
            model.back()
        },
    ) { step ->
        when (step) {
            0 -> {
                groups.forEachIndexed { i, group ->
                    Text(if (i == 0) "WENN" else "ODER WENN", color = Green, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, top = 6.dp))
                    Card {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Alle diese treffen zu (UND)", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            if (groups.size > 1) IconButton({ groups = groups.filterIndexed { j, _ -> j != i } }) { Icon(Icons.Outlined.Close, "Gruppe entfernen") }
                        }
                        // Schlüssel: nach dem Entfernen einer Gruppe darf die Eingabe nicht mitwandern
                        androidx.compose.runtime.key(groups.size, i) {
                            Conditions(group, "UND", senders) { changed -> groups = groups.mapIndexed { j, g -> if (j == i) changed else g } }
                        }
                    }
                }
                if (groups.last().isNotEmpty()) TextButton({ groups = groups + listOf(emptyList()) }) { Text("+ ODER-Gruppe") }
                if (filled.isNotEmpty()) Preview(remember(filled, model.visibleMails) { model.visibleMails.filter(Rule("", filled)::matches) })
            }
            1 -> {
                Card {
                    RuleAction.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().clip(CircleShape).background(if (option == action) GreenDark else Color.Transparent)
                                .clickable { action = option }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(icon(option), null, tint = if (option == action) Green else Grey)
                            Text(option.label, Modifier.padding(start = 12.dp), fontWeight = FontWeight.Bold, color = if (option == action) Green else White)
                        }
                    }
                }
                if (action.marks) Switched("Auch vorhandene ungelesene", "Sonst nur Mails, die ab jetzt ankommen", old) { old = it }
                if (old && action.move != null) Text(
                    "Achtung: verschiebt beim Speichern auch alle vorhandenen ungelesenen Mails, die passen.",
                    color = Red, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
            else -> {
                val which = filled.joinToString("\noder wenn ") { g -> g.joinToString(" und ", transform = ::describe) }
                NameStep("Wenn $which\n→ ${action.label}", name, duplicate) { typed = it }
                if (existing != null) TextButton({
                    model.saveRules(rules - existing)
                    model.back()
                }) { Text("Regel löschen", color = Red) }
            }
        }
    }
}
