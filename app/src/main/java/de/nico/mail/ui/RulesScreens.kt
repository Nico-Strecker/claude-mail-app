package de.nico.mail.ui

import de.nico.mail.domain.*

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
import androidx.compose.material3.Switch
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

private fun icon(field: Field) = when (field) {
    Field.FROM -> Icons.Outlined.Person
    Field.SUBJECT -> Icons.Outlined.Subject
    Field.ATTACHMENT -> Icons.Outlined.AttachFile
}

private fun describe(c: Condition) = if (c.field == Field.ATTACHMENT) "Hat einen Anhang" else "${c.field.label} enthält „${c.value}“"

@Composable
private fun Card(content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(vertical = 6.dp).panel(20).padding(14.dp).animateContentSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

/** Großes Namensfeld mit Symbol. */
@Composable
private fun NameCard(symbol: ImageVector, label: String, name: String, change: (String) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(20.dp)).background(PillFill)
        .border(1.dp, PillBorder, RoundedCornerShape(20.dp)).padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(GreenDark), contentAlignment = Alignment.Center) { Icon(symbol, null, tint = Green) }
    Input(label, name, Modifier.padding(start = 12.dp), onChange = change)
}

/** Bedingungen einer Gruppe samt Eingabe für die nächste. */
@Composable
private fun Conditions(conditions: List<Condition>, joiner: String, change: (List<Condition>) -> Unit) {
    var field by remember { mutableStateOf(Field.FROM) }
    var value by remember { mutableStateOf("") }
    conditions.forEachIndexed { i, c ->
        if (i > 0) Text(joiner, color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp))
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(GreenDark).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon(c.field), null, Modifier.size(18.dp), tint = Green)
            Text(describe(c), Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton({ change(conditions - c) }) { Icon(Icons.Outlined.Close, "Entfernen", Modifier.size(18.dp)) }
        }
    }
    Segmented(Field.entries.map { it.label }, field.ordinal) { field = Field.entries[it] }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (field == Field.ATTACHMENT) Text("Mail hat einen Anhang", Modifier.weight(1f), color = Grey)
        else Input("enthält …", value, Modifier.weight(1f)) { value = it }
        GradientPill(Modifier.padding(start = 10.dp).size(48.dp), {
            if (field == Field.ATTACHMENT) change((conditions + Condition(field, "")).distinct())
            else if (value.isNotBlank()) {
                change((conditions + Condition(field, value.trim())).distinct())
                value = ""
            }
        }) { Icon(Icons.Outlined.Add, "Bedingung hinzufügen", tint = Green) }
    }
}

@Composable
private fun Switched(title: String, hint: String, on: Boolean, set: (Boolean) -> Unit) = Card {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title)
            Text(hint, color = Grey, fontSize = 12.sp)
        }
        Switch(on, set)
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
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var conditions by remember { mutableStateOf(existing?.conditions ?: emptyList()) }
    var all by remember { mutableStateOf(existing?.all ?: false) }
    var hide by remember { mutableStateOf(existing?.hide ?: false) }
    var ticker by remember { mutableStateOf(existing?.ticker ?: TickerMode.BOTH) }
    val duplicate = model.folders.any { it.name.equals(name.trim(), true) && it.name != original }
    val draft = Folder(name.trim(), conditions, hide, ticker, existing?.manual ?: emptySet(), all)

    Column(Modifier.fillMaxSize()) {
        Header(if (existing == null) "Neuer Ordner" else "Ordner bearbeiten", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 14.dp)) {
            NameCard(Icons.Outlined.FolderIcon, "Name (z. B. Rechnungen)", name) { name = it }
            if (duplicate) Text("Diesen Namen gibt es schon.", color = Red)
            Card {
                Text("Welche Mails gehören hinein?", fontWeight = FontWeight.Bold)
                Segmented(listOf("Eine reicht (ODER)", "Alle nötig (UND)"), if (all) 1 else 0) { all = it == 1 }
                Conditions(conditions, if (all) "UND" else "ODER") { conditions = it }
                // Live-Vorschau, was die Regel jetzt treffen würde
                if (conditions.isNotEmpty()) Text("Passt gerade auf ${model.visibleMails.count(draft::matches)} Mails", color = Grey, fontSize = 13.sp)
            }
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
            SaveButton("Ordner speichern", name.isNotBlank() && !duplicate) {
                model.saveFolders(model.folders.filterNot { it.name == original } + draft)
                model.back()
            }
            if (existing != null) TextButton({
                model.saveFolders(model.folders - existing)
                model.home()
            }) { Text("Ordner löschen (Mails bleiben erhalten)", color = Red) }
        }
    }
}

@Composable
fun RulesScreen(model: AppModel) {
    Column(Modifier.fillMaxSize()) {
        Header("Regeln", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 14.dp)) {
            Text("Neue Mails, die passen, werden sofort als gelesen markiert.", color = Grey, fontSize = 13.sp)
            model.settings.rules.forEach { rule ->
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp).panel(20).clickable { model.go(Screen.RuleEdit(rule.name)) }.padding(14.dp),
                ) {
                    Text(rule.name, fontWeight = FontWeight.Bold)
                    Text(
                        rule.groups.joinToString("  ODER  ") { g -> g.joinToString(" UND ", transform = ::describe) },
                        color = Grey, fontSize = 13.sp,
                    )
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
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var groups by remember { mutableStateOf(existing?.groups ?: listOf(emptyList())) }
    var old by remember { mutableStateOf(existing != null && existing.since == 0L) }
    val duplicate = rules.any { it.name.equals(name.trim(), true) && it.name != original }
    val filled = groups.filter { it.isNotEmpty() }

    Column(Modifier.fillMaxSize()) {
        Header(if (existing == null) "Neue Regel" else "Regel bearbeiten", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 14.dp)) {
            NameCard(Icons.Outlined.DoneAll, "Name (z. B. Werbung still)", name) { name = it }
            if (duplicate) Text("Diesen Namen gibt es schon.", color = Red)
            groups.forEachIndexed { i, group ->
                if (i > 0) Text("ODER", color = Green, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp))
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Alle diese treffen zu (UND)", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        if (groups.size > 1) IconButton({ groups = groups.filterIndexed { j, _ -> j != i } }) { Icon(Icons.Outlined.Close, "Gruppe entfernen") }
                    }
                    // Schlüssel: nach dem Entfernen einer Gruppe darf die Eingabe nicht mitwandern
                    androidx.compose.runtime.key(groups.size, i) {
                        Conditions(group, "UND") { changed -> groups = groups.mapIndexed { j, g -> if (j == i) changed else g } }
                    }
                }
            }
            if (groups.last().isNotEmpty()) TextButton({ groups = groups + listOf(emptyList()) }) { Text("+ ODER-Gruppe") }
            Switched("Auch vorhandene ungelesene", "Sonst nur Mails, die ab jetzt ankommen", old) { old = it }
            SaveButton("Regel speichern", name.isNotBlank() && !duplicate && filled.isNotEmpty()) {
                val since = if (old) 0L else existing?.since?.takeIf { it > 0 } ?: System.currentTimeMillis()
                model.saveRules(rules.filterNot { it.name == original } + Rule(name.trim(), filled, since))
                model.back()
            }
            if (existing != null) TextButton({
                model.saveRules(rules - existing)
                model.back()
            }) { Text("Regel löschen", color = Red) }
        }
    }
}
