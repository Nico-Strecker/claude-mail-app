package de.nico.mail.maillist.ui

import androidx.compose.material.icons.outlined.MoveToInbox
import de.nico.mail.core.model.SelectionAction
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.MarkEmailRead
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.nico.mail.core.designsystem.ActionButton
import de.nico.mail.core.designsystem.ActionRow
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.LoadingBar
import de.nico.mail.core.designsystem.Red
import de.nico.mail.core.domain.Risk
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox

/** Bis zu so vielen Mails wird ohne Rückfrage gelöscht. */
private const val ASK_ABOVE = 50

/**
 * [more] sagt, ob [list] noch wachsen kann; dann lädt "Alle" über [load] erst alles nach, damit
 * wirklich alle ausgewählt sind und nicht nur das schon Geladene.
 */
@Composable
fun SelectionBar(model: MailListHost, list: List<Mail>, more: Boolean = false, load: () -> Unit = {}) {
    val chosen = list.filter { it.key in model.selected }
    var all by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val collecting = all && more
    LaunchedEffect(all, list, more, model.loadingOlder) {
        if (all) {
            model.selected = list.map { it.key }.toSet()
            if (more) load()
        }
    }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ all = false; model.selected = emptySet() }) { Icon(Icons.Outlined.Close, "Auswahl aufheben") }
            Column(Modifier.weight(1f)) {
                Text("${model.selected.size} ausgewählt", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                if (collecting) Text("Weitere werden geladen …", color = Grey, fontSize = 12.sp)
            }
            TextButton({ all = true }) { Text("Alle") }
        }
        if (collecting) LoadingBar()
        // Solange noch geladen wird, wäre "alle" nur ein Teil
        else ActionRow {
            SelectionAction.ordered(model.settings.selectionOrder).forEach { action ->
                when (action) {
                    SelectionAction.MORE -> if (chosen.size == 1 && !model.filteredBy(chosen[0].fromAddress)) {
                        ActionButton(Icons.Outlined.PersonSearch, action.label) { model.moreFrom(chosen[0].fromAddress) }
                    }
                    SelectionAction.READ -> ActionButton(Icons.Outlined.MarkEmailRead, action.label) { model.markRead(chosen, true); model.selected = emptySet() }
                    SelectionAction.FOLDER -> ActionButton(Icons.Outlined.FolderIcon, action.label) { model.assigning = chosen }
                    SelectionAction.ARCHIVE -> ActionButton(Icons.Outlined.Archive, action.label) { model.move(chosen, Mailbox.ARCHIVE) }
                    SelectionAction.DELETE -> if (chosen.all { it.box == Mailbox.SPAM }) {
                        ActionButton(Icons.Outlined.MoveToInbox, "Kein Spam", tint = Green) {
                            val senders = chosen.map { it.fromAddress.lowercase() }.toSet()
                            model.saveSettings(model.settings.copy(blocked = model.settings.blocked - senders, suspects = model.settings.suspects - senders))
                            model.move(chosen, Mailbox.INBOX)
                        }
                        ActionButton(Icons.Outlined.Delete, action.label, tint = Red) { model.move(chosen, Mailbox.TRASH) }
                    } else ActionButton(Icons.Outlined.Delete, action.label, tint = Red) {
                        val oneSender = chosen.distinctBy { it.fromAddress.lowercase() }.size == 1
                        val allSpam = chosen.all { it.box == Mailbox.SPAM || model.risk(it) != Risk.NONE }
                        if (chosen.size > ASK_ABOVE && !oneSender && !allSpam) confirm = true
                        else model.move(chosen, Mailbox.TRASH)
                    }
                }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("${chosen.size} Mails löschen?") },
        text = { Text("Sie kommen von verschiedenen Absendern und wandern in den Papierkorb.") },
        confirmButton = { TextButton({ confirm = false; model.move(chosen, Mailbox.TRASH) }) { Text("Löschen", color = Red) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Abbrechen") } },
    )
}
