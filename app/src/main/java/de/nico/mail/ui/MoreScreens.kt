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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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

@Composable
fun SearchScreen(model: AppModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var attachments by rememberSaveable { mutableStateOf(false) }
    var thisYear by rememberSaveable { mutableStateOf(false) }
    var unread by rememberSaveable { mutableStateOf(false) }
    val yearStart = remember {
        java.util.Calendar.getInstance().apply { set(get(java.util.Calendar.YEAR), 0, 1, 0, 0, 0) }.timeInMillis
    }
    val hits = model.results.filter {
        (!attachments || it.hasAttachment) && (!thisYear || it.date >= yearStart) && (!unread || it.unread)
    }
    Column(Modifier.fillMaxSize()) {
        Header("Suche", { model.back() })
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
            label = { Text("Suchbegriff") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) model.search(query.trim()) }),
        )
        ActionRow {
            FilterChip(attachments, { attachments = !attachments }, { Text("Mit Anhang") })
            FilterChip(thisYear, { thisYear = !thisYear }, { Text("Dieses Jahr") })
            FilterChip(unread, { unread = !unread }, { Text("Ungelesen") })
        }
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text("${hits.size} Treffer", Modifier.padding(horizontal = 16.dp), color = Grey, fontSize = 13.sp)
        MailList(model, hits, swipeable = false)
    }
}

/** Wer schickt am meisten, ohne dass du es liest? */
@Composable
fun CleanupScreen(model: AppModel) {
    val context = LocalContext.current
    var delete by remember { mutableStateOf<String?>(null) }
    var unsubscribe by remember { mutableStateOf<Mail?>(null) }
    val senders = model.visibleMails.filter { !it.relevant }.groupBy { it.fromAddress.lowercase() }.values
        .sortedWith(compareByDescending<List<Mail>> { list -> list.count { it.unread } }.thenByDescending { it.size })
        .take(30)
    Column(Modifier.fillMaxSize()) {
        Header("Aufräum-Zentrale", { model.back() })
        Text("Wer dir am meisten schickt, ohne dass du es liest", Modifier.padding(horizontal = 16.dp), color = Grey, fontSize = 13.sp)
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(senders, key = { it.first().fromAddress.lowercase() }) { list ->
                val newest = list.maxBy { it.date }
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).panel().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
    delete?.let { address ->
        AlertDialog(
            onDismissRequest = { delete = null },
            title = { Text("Alle löschen?") },
            text = { Text("Alle Mails von $address aus dem Posteingang in den Papierkorb verschieben.") },
            confirmButton = { TextButton({ model.trashSender(address); delete = null }) { Text("Löschen") } },
            dismissButton = { TextButton({ delete = null }) { Text("Abbrechen") } },
        )
    }
    unsubscribe?.let { mail ->
        AlertDialog(
            onDismissRequest = { unsubscribe = null },
            title = { Text("Abmelden?") },
            text = { Text("Von ${mail.fromAddress} abmelden.") },
            confirmButton = {
                TextButton({
                    model.unsubscribeSender(mail) { url ->
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }
                    unsubscribe = null
                }) { Text("Abmelden") }
            },
            dismissButton = { TextButton({ unsubscribe = null }) { Text("Abbrechen") } },
        )
    }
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
                        Column {
                            Text(e.title, fontWeight = FontWeight.Bold)
                            Text(e.calendar, color = Grey, fontSize = 12.sp)
                        }
                    }
                }
            }
            if (events.isEmpty()) item { Text("Keine Termine in den nächsten 60 Tagen.", Modifier.padding(24.dp), color = Grey) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
            ActionButton(Icons.Outlined.Add, "Termin") {
                runCatching { Calendars.add(context, "") }.onFailure { model.error = "Keine Kalender-App gefunden" }
            }
        }
        BottomBar(model, true)
    }
}

/** Regel-Editor für virtuelle Ordner. */
@Composable
fun FolderEditScreen(model: AppModel, original: String?) {
    val existing = model.folders.firstOrNull { it.name == original }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var conditions by remember { mutableStateOf(existing?.conditions ?: emptyList()) }
    var hide by remember { mutableStateOf(existing?.hide ?: false) }
    var ticker by remember { mutableStateOf(existing?.ticker ?: TickerMode.BOTH) }
    var field by remember { mutableStateOf(Field.FROM) }
    var value by remember { mutableStateOf("") }

    fun pending() = if (field == Field.ATTACHMENT || value.isBlank()) null else Condition(field, value.trim())
    val duplicate = model.folders.any { it.name.equals(name.trim(), true) && it.name != original }

    Column(Modifier.fillMaxSize()) {
        Header(if (existing == null) "Neuer Ordner" else "Ordner bearbeiten", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 16.dp)) {
            Input("Name (z. B. Rechnungen)", name) { name = it }
            if (duplicate) Text("Diesen Namen gibt es schon.", color = Grey)
            Section("WENN EINE DAVON ZUTRIFFT")
            conditions.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).panel(12).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (c.field == Field.ATTACHMENT) "Hat einen Anhang" else "${c.field.label} enthält „${c.value}“", Modifier.weight(1f))
                    IconButton({ conditions = conditions - c }) { Icon(Icons.Outlined.Close, "Entfernen") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field.entries.forEach { FilterChip(field == it, { field = it }, { Text(it.label) }) }
            }
            if (field != Field.ATTACHMENT) Input("enthält", value) { value = it }
            TextButton(
                {
                    val add = if (field == Field.ATTACHMENT) Condition(field, "") else pending()
                    if (add != null) conditions = (conditions + add).distinct()
                    value = ""
                },
            ) { Text("+ Bedingung") }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Aus Haupt-Posteingang ausblenden")
                    Text("Mails erscheinen nur in diesem Ordner", color = Grey, fontSize = 12.sp)
                }
                Switch(hide, { hide = it })
            }
            Section("IM TICKER ZEIGEN")
            TickerMode.entries.forEach { FilterChip(ticker == it, { ticker = it }, { Text(it.label) }) }

            Button(
                {
                    val all = (conditions + listOfNotNull(pending())).distinct()
                    val folder = Folder(name.trim(), all, hide, ticker, existing?.manual ?: emptySet())
                    model.saveFolders(model.folders.filterNot { it.name == original } + folder)
                    model.back()
                },
                Modifier.fillMaxWidth().padding(top = 16.dp), enabled = name.isNotBlank() && !duplicate,
            ) { Text("Regel speichern") }
            if (existing != null) TextButton({
                model.saveFolders(model.folders - existing)
                model.home()
            }) { Text("Ordner löschen (Mails bleiben erhalten)") }
        }
    }
}

@Composable
private fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, pick: (T) -> Unit) = ActionRowPlain {
    options.forEach { FilterChip(it == selected, { pick(it) }, { Text(label(it)) }) }
}

@Composable
private fun ActionRowPlain(content: @Composable () -> Unit) = Row(
    Modifier.horizontalScrollable(), horizontalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

@Composable
private fun Toggle(title: String, hint: String, on: Boolean, set: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title)
            Text(hint, color = Grey, fontSize = 12.sp)
        }
        Switch(on, set)
    }

@Composable
fun SettingsScreen(model: AppModel) {
    val s = model.settings
    val sync = rememberSync(model)
    var remove by remember { mutableStateOf<Account?>(null) }
    fun save(settings: Settings) = model.saveSettings(settings)

    Column(Modifier.fillMaxSize()) {
        Header("Einstellungen", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 16.dp)) {
            Section("KONTEN")
            model.accounts.forEach {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(it.email, Modifier.weight(1f))
                    TextButton({ remove = it }) { Text("Entfernen") }
                }
            }
            TextButton({ model.go(Screen.Setup) }) { Text("+ Konto hinzufügen") }

            Section("VIRTUELLE ORDNER")
            model.folders.forEach { f ->
                Text(f.name, Modifier.fillMaxWidth().clickable { model.go(Screen.FolderEdit(f.name)) }.padding(vertical = 10.dp))
            }
            TextButton({ model.go(Screen.FolderEdit(null)) }) { Text("+ Neuer Ordner") }

            Section("TICKER: ZEITRAUM FÜR „NEU“")
            Choices(listOf(1, 3, 7, 14, 30), s.days, { if (it == 1) "1 Tag" else "$it Tage" }) { save(s.copy(days = it)) }
            Toggle("Aktuellen Ticker oben", "Sonst ist die Liste rein alphabetisch", s.currentFirst) { save(s.copy(currentFirst = it)) }

            Section("NACH RECHTS WISCHEN")
            Choices(SwipeAction.entries, s.swipeRight, { it.label }) { save(s.copy(swipeRight = it)) }
            Section("NACH LINKS WISCHEN")
            Choices(SwipeAction.entries, s.swipeLeft, { it.label }) { save(s.copy(swipeLeft = it)) }

            Section("DARSTELLUNG")
            Toggle("Mails dunkel anzeigen", "Lässt sich je Mail umschalten", s.darkMails) { save(s.copy(darkMails = it)) }

            Section("PRIVATSPHÄRE")
            Toggle("Spam-Prüfung", "Lädt täglich eine Phishing-Liste (ca. 5 MB) und prüft auf dem Gerät", s.spamCheck) { save(s.copy(spamCheck = it)) }
            Toggle("Absender-Logos", "Werden von der Webseite des Absenders geladen; diese sieht deine IP-Adresse.", s.logos) { save(s.copy(logos = it)) }

            Section("BENACHRICHTIGUNGEN")
            Toggle("Neue relevante Mails", "Prüft etwa alle 15 Minuten", s.notifications) { save(s.copy(notifications = it)) }

            Section("SCHREIBEN")
            OutlinedTextField(s.footer, { save(s.copy(footer = it)) }, Modifier.fillMaxWidth(), label = { Text("Signatur") })

            Section("GOOGLE-SYNC")
            Text("Ordner, Regeln und Einstellungen im versteckten App-Ordner deines Google Drive. Passwörter werden nie übertragen.", color = Grey, fontSize = 12.sp)
            Toggle("Mit Google synchronisieren", "Braucht einmalig ein Google-Cloud-Projekt", model.syncEnabled) {
                if (it) sync(false) else model.setSync(false)
            }

            if (s.trusted.isNotEmpty()) {
                Section("VERTRAUTE ABSENDER")
                Text("Ihre Bilder werden automatisch geladen.", color = Grey, fontSize = 12.sp)
                s.trusted.sorted().forEach { address ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(address, Modifier.weight(1f))
                        TextButton({ model.trust(address, false) }) { Text("Entfernen") }
                    }
                }
            }

            if (s.blocked.isNotEmpty()) {
                Section("BLOCKIERTE ABSENDER")
                s.blocked.sorted().forEach { address ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(address, Modifier.weight(1f))
                        TextButton({ save(s.copy(blocked = s.blocked - address)) }) { Text("Freigeben") }
                    }
                }
            }
        }
    }
    remove?.let { account ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text("Konto entfernen?") },
            text = { Text("${account.email} wird aus der App entfernt. Auf dem Server bleibt alles erhalten.") },
            confirmButton = { TextButton({ model.removeAccount(account); remove = null }) { Text("Entfernen") } },
            dismissButton = { TextButton({ remove = null }) { Text("Abbrechen") } },
        )
    }
}
