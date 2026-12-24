package de.nico.mail

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun Section(title: String) =
    Text(title, Modifier.padding(top = 16.dp), color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)

@Composable
private fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, pick: (T) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { FilterChip(it == selected, { pick(it) }, { Text(label(it)) }) }
    }

@Composable
fun SettingsScreen(model: AppModel) {
    val s = model.settings
    var name by rememberSaveable { mutableStateOf("") }
    var match by rememberSaveable { mutableStateOf("") }
    var hide by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Header("Einstellungen") { model.screen = Screen.Inbox }

        Section("KONTEN")
        model.accounts.forEach {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(it.email, Modifier.weight(1f))
                TextButton({ model.removeAccount(it) }) { Text("Entfernen") }
            }
        }
        TextButton({ model.screen = Screen.Setup }) { Text("+ Konto hinzufügen") }

        Section("VIRTUELLE ORDNER")
        model.folders.forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.name)
                    Text(f.match + if (f.hide) " · ausgeblendet" else "", color = Grey, fontSize = 12.sp)
                }
                TextButton({ model.saveFolders(model.folders - f) }) { Text("Löschen") }
            }
        }
        Field("Name (z. B. Rechnungen)", name) { name = it }
        Field("Absender/Betreff enthält (Komma trennt)", match) { match = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Aus Haupt-Posteingang ausblenden", Modifier.weight(1f))
            Switch(hide, { hide = it })
        }
        Button(
            {
                model.saveFolders(model.folders.filterNot { it.name == name.trim() } + Folder(name.trim(), match, hide))
                name = ""
                match = ""
                hide = false
            },
            Modifier.fillMaxWidth(), enabled = name.isNotBlank() && match.isNotBlank(),
        ) { Text("Ordner speichern") }

        Section("TICKER: ZEITRAUM FÜR „NEU“")
        Choices(listOf(1, 3, 7, 14, 30), s.days, { "$it T" }) { model.saveSettings(s.copy(days = it)) }

        Section("NACH RECHTS WISCHEN")
        Choices(SwipeAction.entries, s.swipeRight, { it.label }) { model.saveSettings(s.copy(swipeRight = it)) }
        Section("NACH LINKS WISCHEN")
        Choices(SwipeAction.entries, s.swipeLeft, { it.label }) { model.saveSettings(s.copy(swipeLeft = it)) }

        Section("PRIVATSPHÄRE")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Schütteln verbirgt den Mailtext", Modifier.weight(1f))
            Switch(s.shake, { model.saveSettings(s.copy(shake = it)) })
        }

        Section("SIGNATUR")
        OutlinedTextField(s.footer, { model.saveSettings(s.copy(footer = it)) }, Modifier.fillMaxWidth())
    }
}
