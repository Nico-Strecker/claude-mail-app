package de.nico.mail.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.AppModel
import de.nico.mail.core.designsystem.Avatar
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.Input
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.model.Mail

/** Liste der vertrauten Absender: durchsuchen, hinzufügen, ändern, entfernen. */
@Composable
fun TrustedScreen(model: AppModel) {
    var query by rememberSaveable { mutableStateOf("") }
    /** null = kein Dialog, "" = neuer Eintrag, sonst die bearbeitete Adresse */
    var editing by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    val trusted = model.settings.trusted
    val shown = remember(trusted, query) { trusted.filter { it.contains(query.trim(), true) }.sorted() }
    val names = remember(model.mails) { model.mails.associate { it.fromAddress.lowercase() to it.from } }

    Column(Modifier.fillMaxSize()) {
        Header("Vertraute Absender", { model.back() }) {
            IconButton({ input = ""; editing = "" }) { Icon(Icons.Outlined.Add, "Hinzufügen") }
        }
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
            label = { Text("Suchen") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
        )
        Text(
            "Bilder dieser Absender werden automatisch geladen.",
            Modifier.padding(horizontal = 18.dp, vertical = 8.dp), color = Grey, fontSize = 12.sp,
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it }) { address ->
                Row(
                    Modifier.animateItem().fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).panel(16)
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(names[address] ?: address, address, model.settings.logos, 38, trusted = true)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        names[address]?.let { Text(it, maxLines = 1) }
                        Text(address, color = Grey, fontSize = 13.sp, maxLines = 1)
                    }
                    TextButton({ input = address; editing = address }) { Text("Ändern") }
                    IconButton({ model.trust(address, false) }) { Icon(Icons.Outlined.Close, "Entfernen") }
                }
            }
            if (shown.isEmpty()) item {
                Text(if (trusted.isEmpty()) "Noch keine vertrauten Absender." else "Nichts gefunden.", Modifier.padding(24.dp), color = Grey)
            }
        }
    }
    editing?.let { old ->
        val value = input.trim().lowercase()
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (old.isEmpty()) "Absender hinzufügen" else "Absender ändern") },
            text = { Input("E-Mail-Adresse", input, type = KeyboardType.Email) { input = it } },
            confirmButton = {
                TextButton(
                    {
                        val rest = model.settings.trusted - old
                        model.saveSettings(model.settings.copy(trusted = rest + value))
                        editing = null
                    },
                    enabled = value.matches(Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")),
                ) { Text("Speichern") }
            },
            dismissButton = { TextButton({ editing = null }) { Text("Abbrechen") } },
        )
    }
}
