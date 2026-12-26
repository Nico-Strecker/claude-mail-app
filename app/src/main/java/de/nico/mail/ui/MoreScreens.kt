package de.nico.mail.ui

import de.nico.mail.data.*
import de.nico.mail.domain.*

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box as Area
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Unsubscribe as UnsubscribeIcon
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Wer schickt am meisten, ohne dass du es liest? */
@Composable
fun CleanupScreen(model: AppModel) {
    var delete by remember { mutableStateOf<String?>(null) }
    var unsubscribe by remember { mutableStateOf<Mail?>(null) }
    val senders = model.visibleMails.filter { !it.relevant }.groupBy { it.fromAddress.lowercase() }.values
        .sortedWith(compareByDescending<List<Mail>> { list -> list.count { it.unread } }.thenByDescending { it.size })
        .take(30)
    Column(Modifier.fillMaxSize()) {
        Header("Aufräum-Zentrale", { model.back() })
        Text("Wer dir am meisten schickt, ohne dass du es liest", Modifier.padding(horizontal = 16.dp), color = Grey, fontSize = 13.sp)
        if (model.busy) LoadingBar()
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(senders, key = { it.first().fromAddress.lowercase() }) { list ->
                val newest = list.maxBy { it.date }
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).panel().padding(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { model.go(Screen.Sender(newest.fromAddress)) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(newest.from, newest.fromAddress, model.settings.logos)
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(newest.from, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("${list.size} Mails · ${list.count { !it.unread }} gelesen", color = Grey, fontSize = 13.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton(Icons.Outlined.UnsubscribeIcon, "Abmelden") { unsubscribe = newest }
                        ActionButton(Icons.Outlined.Delete, "Alle löschen") { delete = newest.fromAddress }
                    }
                }
            }
            if (senders.isEmpty()) item { Text("Nichts aufzuräumen.", Modifier.padding(24.dp), color = Grey) }
        }
    }
    delete?.let { address -> TrashSenderDialog(model, address) { delete = null } }
    unsubscribe?.let { mail -> UnsubscribeDialog(model, mail) { unsubscribe = null } }
}

@Composable
private fun TrashSenderDialog(model: AppModel, address: String, close: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text("Alle löschen?") },
    text = { Text("Alle Mails von $address aus dem Posteingang in den Papierkorb verschieben.") },
    confirmButton = { TextButton({ model.trashSender(address); close() }) { Text("Löschen") } },
    dismissButton = { TextButton(close) { Text("Abbrechen") } },
)

@Composable
private fun UnsubscribeDialog(model: AppModel, mail: Mail, close: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Abmelden?") },
        text = { Text("Von ${mail.fromAddress} abmelden.") },
        confirmButton = {
            TextButton({
                model.unsubscribeSender(mail) { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
                close()
            }) { Text("Abmelden") }
        },
        dismissButton = { TextButton(close) { Text("Abbrechen") } },
    )
}

/** Alles von einem Absender: abmelden, aufräumen, auswählen. Langes Drücken wählt aus. */
@Composable
fun SenderScreen(model: AppModel, address: String) {
    var delete by remember { mutableStateOf(false) }
    var unsubscribe by remember { mutableStateOf<Mail?>(null) }
    val all = model.visibleMails
    val list = remember(all, address) { all.filter { it.fromAddress.equals(address, true) } }
    val newest = list.maxByOrNull { it.date }
    Column(Modifier.fillMaxSize()) {
        if (model.selected.isNotEmpty()) SelectionBar(model, list)
        else {
            Header(newest?.from ?: address, { model.back() })
            Text(
                "$address · ${list.size} Mails · ${formatSize(list.sumOf { it.size })}",
                Modifier.padding(horizontal = 16.dp), color = Grey, fontSize = 12.sp, maxLines = 1,
            )
            if (newest != null) ActionRow {
                ActionButton(Icons.Outlined.UnsubscribeIcon, "Abmelden") { unsubscribe = newest }
                ActionButton(Icons.Outlined.Delete, "Alle löschen") { delete = true }
                ActionButton(Icons.Outlined.Checklist, "Auswählen") { model.selected = setOf(newest.key) }
            }
        }
        if (model.busy) LoadingBar()
        MailList(model, list, onEnd = model::loadOlder)
    }
    if (delete) TrashSenderDialog(model, address) { delete = false }
    unsubscribe?.let { mail -> UnsubscribeDialog(model, mail) { unsubscribe = null } }
}

@Composable
fun CalendarScreen(model: AppModel) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Calendars.allowed(context)) }
    var events by remember { mutableStateOf(listOf<Event>()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val owner = LocalLifecycleOwner.current
    // Nach Rückkehr aus der Kalender-App neu laden
    LaunchedEffect(allowed, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            events = withContext(Dispatchers.IO) { runCatching { Calendars.upcoming(context) }.getOrDefault(emptyList()) }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Header("Kalender", { model.home() })
        if (!allowed) {
            Column(Modifier.weight(1f).padding(16.dp)) {
                Text("Damit deine Termine (Samsung, Google, Exchange …) hier erscheinen, braucht die App Lesezugriff auf den Kalender.")
                Button({ permission.launch(Manifest.permission.READ_CALENDAR) }) { Text("Kalender erlauben") }
            }
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            val days = events.groupBy { DateFormat.format("EEEE, d. MMMM", it.begin).toString() }
            days.forEach { (day, list) ->
                item { Column(Modifier.padding(horizontal = 16.dp)) { Section(day.uppercase()) } }
                items(list) { e ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).panel()
                            .clickable { runCatching { Calendars.open(context, e.id) } }.padding(12.dp),
                    ) {
                        Text(if (e.allDay) "ganztags" else DateFormat.format("HH:mm", e.begin).toString(), Modifier.width(72.dp), color = Green)
                        Column(Modifier.weight(1f)) {
                            Text(e.title, fontWeight = FontWeight.Bold)
                            Text(listOf(e.location, e.calendar).filter { it.isNotBlank() }.joinToString(" · "), color = Grey, fontSize = 12.sp)
                        }
                        // Terminorte, die keine Links sind (Videokonferenzen), bekommen eine Route
                        if (e.location.isNotBlank() && "://" !in e.location) androidx.compose.material3.TextButton({
                            runCatching { showRoute(context, e.location) }.onFailure { model.fail("Keine Karten-App gefunden") }
                        }) { Text("Route") }
                    }
                }
            }
            if (events.isEmpty()) item { Text("Keine Termine in den nächsten 60 Tagen.", Modifier.padding(24.dp), color = Grey) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
            ActionButton(Icons.Outlined.Add, "Termin") {
                runCatching { Calendars.add(context, "") }.onFailure { model.fail("Keine Kalender-App gefunden") }
            }
        }
        BottomBar(model, true)
    }
}

/** Was schiefgelaufen ist, ohne die Arbeit zu unterbrechen. */
@Composable
fun MessagesScreen(model: AppModel) {
    androidx.compose.runtime.LaunchedEffect(model.problems) { model.unseen = false }
    Column(Modifier.fillMaxSize()) {
        Header("Meldungen", { model.back() }) {
            if (model.problems.isNotEmpty()) androidx.compose.material3.TextButton({ model.clearProblems(); model.back() }) { Text("Alle entfernen") }
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
            items(model.problems.size) { i ->
                val problem = model.problems[i]
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).panel(14).padding(14.dp)) {
                    Text(android.text.format.DateFormat.format("dd.MM. HH:mm", problem.time).toString(), color = Grey, fontSize = 12.sp)
                    androidx.compose.foundation.text.selection.SelectionContainer { Text(problem.text) }
                }
            }
            if (model.problems.isEmpty()) item { Text("Alles in Ordnung.", Modifier.padding(24.dp), color = Grey) }
        }
    }
}
