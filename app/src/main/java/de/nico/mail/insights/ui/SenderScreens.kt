package de.nico.mail.insights.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Unsubscribe as UnsubscribeIcon
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.core.designsystem.ActionButton
import de.nico.mail.core.designsystem.ActionRow
import de.nico.mail.core.designsystem.Avatar
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.LoadingBar
import de.nico.mail.maillist.ui.MailList
import de.nico.mail.maillist.ui.MailListHost
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.domain.formatSize
import de.nico.mail.core.model.Mail
import de.nico.mail.maillist.ui.SelectionBar

/** Wer schickt am meisten, ohne dass du es liest? */
@Composable
fun CleanupScreen(state: CleanupUiState, actions: SenderActions, back: () -> Unit, open: (String) -> Unit) {
    var delete by remember { mutableStateOf<String?>(null) }
    var unsubscribe by remember { mutableStateOf<Mail?>(null) }
    Column(Modifier.fillMaxSize()) {
        Header("Aufräum-Zentrale", back)
        Text("Wer dir am meisten schickt, ohne dass du es liest", Modifier.padding(horizontal = 16.dp), color = Grey, fontSize = 13.sp)
        if (state.busy) LoadingBar()
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.senders, key = { it.address }) { sender ->
                val newest = sender.newest
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).panel().padding(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { open(newest.fromAddress) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(newest.from, newest.fromAddress, state.logos)
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(newest.from, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("${sender.count} Mails · ${sender.read} gelesen", color = Grey, fontSize = 13.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LaunchedEffect(newest.key) { actions.check(newest) }
                        ActionButton(Icons.Outlined.Delete, "Alle löschen") { delete = newest.fromAddress }
                        if (sender.canUnsubscribe) {
                            ActionButton(Icons.Outlined.UnsubscribeIcon, "Abmelden") { unsubscribe = newest }
                        }
                    }
                }
            }
            if (state.senders.isEmpty()) item { Text("Nichts aufzuräumen.", Modifier.padding(24.dp), color = Grey) }
        }
    }
    delete?.let { address -> TrashSenderDialog(actions, address) { delete = null } }
    unsubscribe?.let { mail -> UnsubscribeDialog(actions, mail) { unsubscribe = null } }
}

@Composable
private fun TrashSenderDialog(actions: SenderActions, address: String, close: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text("Alle löschen?") },
    text = { Text("Alle Mails von $address aus dem Posteingang in den Papierkorb verschieben.") },
    confirmButton = { TextButton({ actions.trash(address); close() }) { Text("Löschen") } },
    dismissButton = { TextButton(close) { Text("Abbrechen") } },
)

@Composable
private fun UnsubscribeDialog(actions: SenderActions, mail: Mail, close: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Abmelden?") },
        text = { Text("Von ${mail.fromAddress} abmelden.") },
        confirmButton = {
            TextButton({
                actions.unsubscribe(mail) { url ->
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
fun SenderScreen(state: SenderUiState, address: String, actions: SenderActions, list: MailListHost, back: () -> Unit, loadOlder: () -> Unit) {
    var delete by remember { mutableStateOf(false) }
    var unsubscribe by remember { mutableStateOf<Mail?>(null) }
    val newest = state.newest
    Column(Modifier.fillMaxSize()) {
        if (state.selecting) SelectionBar(list, state.mails, state.hasOlder, loadOlder)
        else {
            Header(state.title, back)
            Text(
                "$address · ${state.mails.size} Mails · ${formatSize(state.bytes)}",
                Modifier.padding(horizontal = 16.dp), color = Grey, fontSize = 12.sp, maxLines = 1,
            )
            if (newest != null) ActionRow {
                LaunchedEffect(newest.key) { actions.check(newest) }
                ActionButton(Icons.Outlined.Delete, "Alle löschen") { delete = true }
                if (state.canUnsubscribe) {
                    ActionButton(Icons.Outlined.UnsubscribeIcon, "Abmelden") { unsubscribe = newest }
                }
                ActionButton(Icons.Outlined.Checklist, "Auswählen") { list.selected = setOf(newest.key) }
            }
        }
        if (state.busy) LoadingBar()
        MailList(list, state.mails, onEnd = loadOlder)
    }
    if (delete) TrashSenderDialog(actions, address) { delete = false }
    unsubscribe?.let { mail -> UnsubscribeDialog(actions, mail) { unsubscribe = null } }
}
