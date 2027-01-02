package de.nico.mail.ui.sender

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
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
import de.nico.mail.email.domain.Mail
import de.nico.mail.shared.formatSize
import de.nico.mail.ui.AppModel
import de.nico.mail.ui.Grey
import de.nico.mail.ui.Screen
import de.nico.mail.ui.components.ActionButton
import de.nico.mail.ui.components.ActionRow
import de.nico.mail.ui.components.Avatar
import de.nico.mail.ui.components.Header
import de.nico.mail.ui.components.LoadingBar
import de.nico.mail.ui.components.MailList
import de.nico.mail.ui.components.panel
import de.nico.mail.ui.inbox.SelectionActions
import de.nico.mail.ui.inbox.SelectionHeader
import de.nico.mail.ui.inbox.rememberSelection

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
                        LaunchedEffect(newest.key) { model.checkUnsubscribe(newest) }
                        ActionButton(Icons.Outlined.Delete, "Alle löschen") { delete = newest.fromAddress }
                        if (model.unsubscribable[newest.fromAddress.lowercase()] == true) {
                            ActionButton(Icons.Outlined.UnsubscribeIcon, "Abmelden") { unsubscribe = newest }
                        }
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
    val selection = rememberSelection(model, list, model.hasOlder, model::loadOlder)
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
            SelectionHeader(model, selection) { Header(newest?.from ?: address, { model.back() }) }
            Text(
                "$address · ${list.size} Mails · ${formatSize(list.sumOf { it.size })}",
                Modifier.padding(horizontal = 16.dp), color = Grey, fontSize = 12.sp, maxLines = 1,
            )
            if (newest != null) ActionRow {
                LaunchedEffect(newest.key) { model.checkUnsubscribe(newest) }
                ActionButton(Icons.Outlined.Delete, "Alle löschen") { delete = true }
                if (model.unsubscribable[newest.fromAddress.lowercase()] == true) {
                    ActionButton(Icons.Outlined.UnsubscribeIcon, "Abmelden") { unsubscribe = newest }
                }
                ActionButton(Icons.Outlined.Checklist, "Auswählen") { model.selected = setOf(newest.key) }
            }
        if (model.busy) LoadingBar()
        MailList(model, list, onEnd = model::loadOlder)
    }
        SelectionActions(model, selection, Modifier.align(Alignment.BottomCenter))
    }
    if (delete) TrashSenderDialog(model, address) { delete = false }
    unsubscribe?.let { mail -> UnsubscribeDialog(model, mail) { unsubscribe = null } }
}
