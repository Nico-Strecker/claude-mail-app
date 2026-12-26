package de.nico.mail.inbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Mail as MailIcon
import androidx.compose.material.icons.outlined.Settings as SettingsIcon
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import de.nico.mail.core.designsystem.AccountImage
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.core.designsystem.Section
import de.nico.mail.core.designsystem.verticalScrollable
import de.nico.mail.core.model.Mailbox

@Composable
private fun DrawerItem(label: String, icon: ImageVector, count: Int = 0, selected: Boolean = false, onClick: () -> Unit) =
    NavigationDrawerItem(
        label = { Text(label) }, selected = selected, onClick = onClick, icon = { Icon(icon, null) },
        badge = { if (count > 0) Text("$count", color = Green) }, modifier = Modifier.padding(horizontal = 8.dp).height(48.dp),
    )

@Composable
private fun AccountDot(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) =
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(if (selected) GreenDark else Black).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }

private fun icon(box: Mailbox) = when (box) {
    Mailbox.INBOX -> Icons.Outlined.AllInbox
    Mailbox.DRAFTS -> Icons.Outlined.Drafts
    Mailbox.SENT -> Icons.Outlined.MailIcon
    Mailbox.ARCHIVE -> Icons.Outlined.Archive
    Mailbox.TRASH -> Icons.Outlined.Delete
    Mailbox.SPAM -> Icons.Outlined.Close
}

/** Konten links, Ordner rechts. */
@Composable
fun Drawer(model: AppModel, close: () -> Unit) {
    fun go(screen: Screen) {
        close()
        model.go(screen)
    }
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.width(64.dp).fillMaxHeight().background(Panel).verticalScrollable().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AccountDot(model.account == null, { model.account = null }) { Icon(Icons.Outlined.Home, "Alle Konten", tint = Green) }
            model.accounts.forEach { a ->
                AccountDot(model.account == a.email, { model.account = a.email }) {
                    AccountImage(model, a.email, 36)
                }
            }
            IconButton({ go(Screen.Setup) }) { Icon(Icons.Outlined.Add, "Konto hinzufügen") }
        }
        Column(Modifier.weight(1f).verticalScrollable().padding(vertical = 12.dp)) {
            Text(
                model.account ?: "Alle Konten", Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val inbox = model.visibleMails
            Mailbox.entries.forEach { box ->
                DrawerItem(box.label, icon(box), if (box == Mailbox.INBOX) inbox.count { it.unread } else 0, box == Mailbox.INBOX) {
                    close()
                    model.openBox(box)
                }
            }
            Section("    VIRTUELLE ORDNER")
            model.folders.forEach { f ->
                DrawerItem(f.name, Icons.Outlined.FolderIcon, inbox.count { it.unread && f.matches(it) }) { go(Screen.FolderView(f.name)) }
            }
            DrawerItem("Neuer Ordner", Icons.Outlined.Add) { go(Screen.FolderEdit(null)) }
            Section("    MEHR")
            DrawerItem("Regeln", Icons.Outlined.Rule) { go(Screen.Rules) }
            DrawerItem("Aufräumen", Icons.Outlined.CleaningServices) { go(Screen.Cleanup) }
            DrawerItem("Kalender", Icons.Outlined.CalendarMonth) { go(Screen.Calendar) }
            DrawerItem("Einstellungen", Icons.Outlined.SettingsIcon) { go(Screen.SettingsView) }
        }
    }
}
