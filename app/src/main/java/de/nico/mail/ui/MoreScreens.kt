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
    val context = LocalContext.current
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
        MailSwitch(on, set)
    }

@Composable
fun SettingsScreen(model: AppModel) {
    val s = model.settings
    val sync = rememberSync(model)
    var remove by remember { mutableStateOf<Account?>(null) }
    var picture by remember { mutableStateOf<String?>(null) }
    var target by rememberSaveable { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.setAccountImage(target, uri)
    }
    fun save(settings: Settings) = model.saveSettings(settings)

    Column(Modifier.fillMaxSize()) {
        Header("Einstellungen", { model.back() })
        Column(Modifier.fillMaxSize().verticalScrollable().padding(horizontal = 16.dp)) {
            Section("KONTEN")
            model.accounts.forEach {
                Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Area(Modifier.clip(CircleShape).clickable { picture = it.email }) { AccountImage(model, it.email, 40) }
                    Text(it.email, Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton({ remove = it }) { Text("Entfernen") }
                }
            }
            Text("Tippe auf das Bild, um es zu ändern.", color = Grey, fontSize = 12.sp)
            TextButton({ model.go(Screen.Setup) }) { Text("+ Konto hinzufügen") }

            Section("VIRTUELLE ORDNER")
            model.folders.forEach { f ->
                Text(f.name, Modifier.fillMaxWidth().clickable { model.go(Screen.FolderEdit(f.name)) }.padding(vertical = 10.dp))
            }
            TextButton({ model.go(Screen.FolderEdit(null)) }) { Text("+ Neuer Ordner") }

            Section("REGELN")
            Row(
                Modifier.fillMaxWidth().panel(14).clickable { model.go(Screen.Rules) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Automatisch als gelesen markieren", Modifier.weight(1f))
                Text("${s.rules.size}  ›", color = Green)
            }

            Section("TICKER: ZEITRAUM FÜR „NEU“")
            Choices(listOf(1, 3, 7, 14, 30), s.days, { if (it == 1) "1 Tag" else "$it Tage" }) { save(s.copy(days = it)) }
            Toggle("Aktuellen Ticker oben", "Sonst ist die Liste rein alphabetisch", s.currentFirst) { save(s.copy(currentFirst = it)) }

            Section("NACH RECHTS WISCHEN")
            Choices(SwipeAction.entries, s.swipeRight, { it.label }) { save(s.copy(swipeRight = it)) }
            Section("NACH LINKS WISCHEN")
            Choices(SwipeAction.entries, s.swipeLeft, { it.label }) { save(s.copy(swipeLeft = it)) }

            Section("DARSTELLUNG")
            Toggle("Mails dunkel anzeigen", "Lässt sich je Mail umschalten", s.darkMails) { save(s.copy(darkMails = it)) }
            val contacts = rememberContactPhotos(model)
            Toggle("Kontaktfotos", "Bild aus deinen Kontakten, wenn die Adresse dort steht. Bleibt auf dem Handy.", s.contactPhotos, contacts)
            Toggle("Ungelesen-Punkt", "Zusätzlich zur Farbe ein Punkt vor dem Datum", s.unreadDot) { save(s.copy(unreadDot = it)) }

            Section("UI › E-MAIL")
            Toggle("Laufender Betreff", "Im eingeklappten Kopf langsam durchlaufen lassen", s.marquee) { save(s.copy(marquee = it)) }
            Text("Knöpfe neben dem Absender (ausgeschaltet: nur im ⋮-Menü)", color = Grey, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            listOf("images" to "Bilder laden", "trust" to "Vertrauen", "dark" to "Hell / Dunkel").forEach { (key, label) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f))
                    MailSwitch(key !in s.inMenu) { on -> save(s.copy(inMenu = if (on) s.inMenu - key else s.inMenu + key)) }
                }
            }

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

            Section("ABSENDER")
            Row(
                Modifier.fillMaxWidth().panel(14).clickable { model.go(Screen.Trusted) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Vertraute Absender", Modifier.weight(1f))
                Text("${s.trusted.size}  ›", color = Green)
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
    picture?.let { email ->
        AlertDialog(
            onDismissRequest = { picture = null },
            title = { Text("Kontobild") },
            text = { Text("Eigenes Bild wählen oder das Logo des Anbieters zeigen.") },
            confirmButton = { TextButton({ target = email; picture = null; pick.launch("image/*") }) { Text("Bild wählen") } },
            dismissButton = { TextButton({ model.setAccountImage(email, null); picture = null }) { Text("Anbieter-Logo") } },
        )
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
