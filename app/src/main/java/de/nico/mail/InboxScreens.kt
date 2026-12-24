package de.nico.mail

import android.content.ClipData
import android.content.ClipboardManager
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box as Area
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mail as MailIcon
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings as SettingsIcon
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Schmale Ticker-Leiste; die aufgeklappte Liste liegt über dem Inhalt. */
@Composable
private fun TickerStrip(model: AppModel, mails: List<Mail>, open: Boolean, toggle: () -> Unit, current: (Tick?) -> Unit) {
    val since = System.currentTimeMillis() - model.settings.days * DateUtils.DAY_IN_MILLIS
    val counts = Ticker.counts(model.folders, mails, since)
    val ticks = Ticker.ticks(counts)
    var index by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(open, ticks.size) {
        while (!open && ticks.size > 1) {
            delay(3800)
            index++
        }
    }
    val tick = if (ticks.isEmpty()) null else ticks[index % ticks.size]
    LaunchedEffect(tick) { current(tick) }
    Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(44.dp).panel(12), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clickable {
                if (!open && tick != null) model.go(Screen.FolderView(tick.folder)) else toggle()
            },
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                open -> Text("${counts.sumOf { it.new }} neu · ${counts.sumOf { it.unread }} ungelesen", color = Grey)
                tick != null -> {
                    Text(tick.folder + "  ", fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(tick.text, color = Green, maxLines = 1)
                }
                else -> Text("Nichts Neues", color = Grey)
            }
        }
        Area(Modifier.width(48.dp).fillMaxHeight().clickable(onClick = toggle), contentAlignment = Alignment.Center) {
            Text(if (open) "⌄" else "›", color = Green, fontSize = 22.sp)
        }
    }
}

@Composable
private fun TickerList(model: AppModel, mails: List<Mail>, current: String?) {
    val since = System.currentTimeMillis() - model.settings.days * DateUtils.DAY_IN_MILLIS
    val counts = Ticker.counts(model.folders, mails, since).let { list ->
        if (model.settings.currentFirst) list.sortedByDescending { it.name == current } else list
    }
    // Höchstens fünf Zeilen, der Rest wird gescrollt
    LazyColumn(Modifier.padding(horizontal = 16.dp).fillMaxWidth().shadow(16.dp, RoundedCornerShape(12.dp)).panel(12).heightIn(max = 280.dp)) {
        items(counts) { c ->
            Row(
                Modifier.fillMaxWidth().height(56.dp).background(if (c.name == current) GreenDark else Panel)
                    .clickable { model.go(Screen.FolderView(c.name)) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(c.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Column(horizontalAlignment = Alignment.End) {
                    Text("${c.new} neu", color = Green, fontSize = 13.sp)
                    Text("${c.unread} ungelesen", color = Grey, fontSize = 13.sp)
                }
            }
        }
        if (counts.isEmpty()) item {
            TextButton({ model.go(Screen.FolderEdit(null)) }) { Text("Virtuellen Ordner anlegen") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MailRow(model: AppModel, mail: Mail, swipeable: Boolean = true) {
    val settings by rememberUpdatedState(model.settings)
    val latest by rememberUpdatedState(mail)
    val selecting = model.selected.isNotEmpty()
    val selected = mail.key in model.selected
    fun toggle() {
        model.selected = if (mail.key in model.selected) model.selected - mail.key else model.selected + mail.key
    }
    val row: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().background(Black).padding(horizontal = 10.dp, vertical = 3.dp)
                .panel(14, if (selected) GreenDark else Panel)
                .combinedClickable(
                    onClick = { if (model.selected.isNotEmpty()) toggle() else model.open(mail) },
                    onLongClick = { toggle() },
                ).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Area(Modifier.size(40.dp).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) { Text("✓", color = Black) }
            } else Avatar(mail.from, mail.fromAddress, model.settings.logos)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                val weight = if (mail.unread) FontWeight.Bold else FontWeight.Normal
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(mail.from, Modifier.weight(1f), fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (mail.hasAttachment) Icon(Icons.Outlined.AttachFile, "Mit Anhang", Modifier.size(14.dp), tint = Grey)
                    Text(
                        DateUtils.getRelativeTimeSpanString(mail.date).toString(), Modifier.padding(start = 6.dp),
                        color = if (mail.unread) Green else Grey, fontSize = 12.sp, maxLines = 1,
                    )
                }
                Text(mail.subject, color = if (mail.unread) White else Grey, fontSize = 14.sp, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (mail.preview.isNotEmpty()) Text(mail.preview, color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (!swipeable || selecting) return row()
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        when (value) {
            SwipeToDismissBoxValue.StartToEnd -> model.swipe(latest, settings.swipeRight)
            SwipeToDismissBoxValue.EndToStart -> model.swipe(latest, settings.swipeLeft)
            SwipeToDismissBoxValue.Settled -> {}
        }
        // Die Zeile federt zurück; verschobene Mails verschwinden aus der Liste
        false
    })
    SwipeToDismissBox(state, backgroundContent = {
        val right = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
        Area(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 3.dp).panel(14, GreenDark).padding(horizontal = 20.dp),
            contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd,
        ) { Text(if (right) settings.swipeRight.label else settings.swipeLeft.label) }
    }) { row() }
}

@Composable
private fun SelectionBar(model: AppModel, list: List<Mail>) {
    val chosen = list.filter { it.key in model.selected }
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ model.selected = emptySet() }) { Icon(Icons.Outlined.Close, "Auswahl aufheben") }
            Text("${model.selected.size} ausgewählt", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            TextButton({ model.selected = list.map { it.key }.toSet() }) { Text("Alle") }
        }
        ActionRow {
            ActionButton(Icons.Outlined.MarkEmailRead, "Gelesen") { model.markRead(chosen, true); model.selected = emptySet() }
            ActionButton(Icons.Outlined.FolderIcon, "Ordner") { model.assigning = chosen }
            ActionButton(Icons.Outlined.Archive, "Archiv") { model.move(chosen, Box.ARCHIVE) }
            ActionButton(Icons.Outlined.Delete, "Löschen") { model.move(chosen, Box.TRASH) }
        }
    }
}

@Composable
fun MailList(model: AppModel, mails: List<Mail>, swipeable: Boolean = true, header: @Composable () -> Unit = {}) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { header() }
        items(mails, key = { it.key }) { MailRow(model, it, swipeable) }
        if (mails.isEmpty() && !model.busy) item { Text("Keine Mails", Modifier.padding(24.dp), color = Grey) }
    }
}

/** Dezente Hinweise (Code, Paket, Termin, Rechnung); scrollen mit der Liste weg. */
@Composable
private fun InfoBar(model: AppModel, mails: List<Mail>) {
    val context = LocalContext.current
    val infos = Detect.infos(mails.filter { it.relevant || it.category == "Updates" }, System.currentTimeMillis())
    if (infos.isEmpty()) return
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        infos.forEach { info ->
            Column(
                Modifier.width(190.dp).panel(12).clickable {
                    if (info.kind == "code") {
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Code", info.value))
                        model.notice = "Code kopiert"
                    } else model.open(info.mail)
                }.padding(10.dp),
            ) {
                Text(info.title, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (info.kind == "code") "${info.value}  ⧉" else info.value, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DrawerItem(label: String, icon: ImageVector, count: Int = 0, selected: Boolean = false, onClick: () -> Unit) =
    NavigationDrawerItem(
        label = { Text(label) }, selected = selected, onClick = onClick, icon = { Icon(icon, null) },
        badge = { if (count > 0) Text("$count", color = Green) }, modifier = Modifier.padding(horizontal = 8.dp).height(48.dp),
    )

/** Konten links, Ordner rechts. */
@Composable
private fun Drawer(model: AppModel, close: () -> Unit) {
    Row(Modifier.fillMaxSize()) {
        Column(
            Modifier.width(64.dp).fillMaxHeight().background(Panel).verticalScrollable().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Area(
                Modifier.size(44.dp).clip(CircleShape).background(if (model.account == null) GreenDark else Black)
                    .clickable { model.account = null },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Home, "Alle Konten", tint = Green) }
            model.accounts.forEach { a ->
                Area(
                    Modifier.size(44.dp).clip(CircleShape).background(if (model.account == a.email) GreenDark else Black)
                        .clickable { model.account = a.email },
                    contentAlignment = Alignment.Center,
                ) { Text(a.email.take(1).uppercase(), color = Green, fontWeight = FontWeight.Bold) }
            }
            IconButton({ close(); model.go(Screen.Setup) }) { Icon(Icons.Outlined.Add, "Konto hinzufügen") }
        }
        Column(Modifier.weight(1f).verticalScrollable().padding(vertical = 12.dp)) {
            Text(model.account ?: "Alle Konten", Modifier.padding(horizontal = 20.dp, vertical = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val inbox = model.visible()
            val icons = mapOf(
                Box.INBOX to Icons.Outlined.AllInbox, Box.DRAFTS to Icons.Outlined.Drafts, Box.SENT to Icons.Outlined.MailIcon,
                Box.ARCHIVE to Icons.Outlined.Archive, Box.TRASH to Icons.Outlined.Delete, Box.SPAM to Icons.Outlined.Close,
            )
            Box.entries.forEach { box ->
                DrawerItem(box.label, icons.getValue(box), if (box == Box.INBOX) inbox.count { it.unread } else 0, box == Box.INBOX) {
                    close()
                    model.openBox(box)
                }
            }
            Section("    VIRTUELLE ORDNER")
            model.folders.forEach { f ->
                DrawerItem(f.name, Icons.Outlined.FolderIcon, inbox.count { it.unread && f.matches(it) }) { close(); model.go(Screen.FolderView(f.name)) }
            }
            DrawerItem("Neuer Ordner", Icons.Outlined.Add) { close(); model.go(Screen.FolderEdit(null)) }
            Section("    MEHR")
            DrawerItem("Aufräumen", Icons.Outlined.CleaningServices) { close(); model.go(Screen.Cleanup) }
            DrawerItem("Kalender", Icons.Outlined.CalendarMonth) { close(); model.go(Screen.Calendar) }
            DrawerItem("Einstellungen", Icons.Outlined.SettingsIcon) { close(); model.go(Screen.SettingsView) }
        }
    }
}

@Composable
fun BottomBar(model: AppModel, calendar: Boolean) =
    Segmented(listOf("✉  E-Mail", "▦  Kalender"), if (calendar) 1 else 0, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        if (it == 1 && !calendar) model.go(Screen.Calendar)
        if (it == 0 && calendar) model.home()
    }

@Composable
fun InboxScreen(model: AppModel) {
    var other by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("Alle") }
    var tickerOpen by remember { mutableStateOf(false) }
    var currentTick by remember { mutableStateOf<String?>(null) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val all = model.visible()
    val tab = all.filter { it.relevant != other }
    val visible = tab.filter { m ->
        model.folders.none { it.hide && it.matches(m) } && (!other || category == "Alle" || m.category == category)
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        // Wischen gehört den Mails; das Menü öffnet über den Knopf
        gesturesEnabled = drawer.isOpen,
        drawerContent = { ModalDrawerSheet(Modifier.width(320.dp)) { Drawer(model) { scope.launch { drawer.close() } } } },
    ) {
        Area(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (model.selected.isNotEmpty()) {
                    SelectionBar(model, visible)
                } else {
                    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ scope.launch { drawer.open() } }) { Icon(Icons.Outlined.Home, "Konten öffnen", tint = Green) }
                        Text("Posteingang", Modifier.weight(1f).padding(start = 4.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        IconButton({ model.refresh() }, enabled = !model.busy) { Icon(Icons.Outlined.Refresh, "Neu laden") }
                        IconButton({ model.go(Screen.Search) }) { Icon(Icons.Outlined.Search, "Suchen") }
                    }
                }
                Area(Modifier.weight(1f)) {
                    Column(Modifier.fillMaxSize()) {
                        TickerStrip(model, tab, tickerOpen, { tickerOpen = !tickerOpen }) { currentTick = it?.folder }
                        Segmented(listOf("Relevant", "Sonstige"), if (other) 1 else 0, Modifier.padding(16.dp, 8.dp)) {
                            other = it == 1
                            model.selected = emptySet()
                        }
                        if (other) {
                            ActionRow {
                                listOf("Alle", "Social", "Werbung", "Updates", "Newsletter").forEach {
                                    FilterChip(category == it, { category = it }, { Text(it) })
                                }
                            }
                        }
                        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        MailList(model, visible) { if (!other) InfoBar(model, visible) }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = tickerOpen,
                        modifier = Modifier.offset(y = 50.dp).zIndex(2f),
                    ) {
                        TickerList(model, tab, currentTick)
                    }
                }
                BottomBar(model, false)
            }
            FloatingActionButton(
                { model.go(Screen.Compose()) },
                Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 80.dp),
                containerColor = Green, contentColor = Black,
            ) { Icon(Icons.Outlined.Edit, "Neue Mail") }
        }
    }
}

@Composable
fun FolderScreen(model: AppModel, name: String) {
    val folder = model.folders.firstOrNull { it.name == name }
    val list = if (folder == null) emptyList() else model.visible().filter(folder::matches)
    Column(Modifier.fillMaxSize()) {
        if (model.selected.isNotEmpty()) SelectionBar(model, list)
        else Header(name, { model.back() }) {
            IconButton({ model.go(Screen.FolderEdit(name)) }) { Icon(Icons.Outlined.Edit, "Regeln bearbeiten") }
        }
        MailList(model, list)
    }
}

@Composable
fun BoxScreen(model: AppModel, box: Box) {
    Column(Modifier.fillMaxSize()) {
        if (model.selected.isNotEmpty()) SelectionBar(model, model.boxMails)
        else Header(box.label, { model.back() }) {
            IconButton({ model.loadBox(box) }, enabled = !model.busy) { Icon(Icons.Outlined.Refresh, "Neu laden") }
        }
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        MailList(model, model.boxMails, swipeable = false)
    }
}
