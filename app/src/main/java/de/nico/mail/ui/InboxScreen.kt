package de.nico.mail.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import de.nico.mail.domain.*
import kotlinx.coroutines.launch

@Composable
fun SelectionBar(model: AppModel, list: List<Mail>) {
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
            ActionButton(Icons.Outlined.Archive, "Archiv") { model.move(chosen, Mailbox.ARCHIVE) }
            ActionButton(Icons.Outlined.Delete, "Löschen") { model.move(chosen, Mailbox.TRASH) }
        }
    }
}

/** Dezente Hinweise (Code, Paket, Termin, Rechnung); scrollen mit der Liste weg. */
@Composable
private fun InfoBar(model: AppModel, mails: List<Mail>) {
    val context = LocalContext.current
    val infos = remember(mails) { Detect.infos(mails.filter { (it.relevant || it.category == "Updates") && model.verdict(it).risk == Risk.NONE }, System.currentTimeMillis()) }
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
fun BottomBar(model: AppModel, calendar: Boolean) =
    Segmented(listOf("✉  E-Mail", "▦  Kalender"), if (calendar) 1 else 0, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        if (it == 1 && !calendar) model.go(Screen.Calendar)
        if (it == 0 && calendar) model.home()
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InboxTab(model: AppModel, other: Boolean) {
    var category by rememberSaveable { mutableStateOf("Alle") }
    val tab = model.tab(other)
    val visible = remember(tab, model.folders, category) {
        tab.filter { m ->
            model.folders.none { it.hide && it.matches(m) } && (!other || category == "Alle" || m.category == category)
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (other) {
            ActionRow {
                listOf("Alle", "Social", "Werbung", "Updates", "Newsletter").forEach {
                    FilterChip(category == it, { category = it }, { Text(it) })
                }
            }
        }
        PullToRefreshBox(model.busy, { model.refresh() }, Modifier.fillMaxSize()) {
            MailList(
                model, visible, onEnd = model::loadOlder,
                header = if (other) null else ({ InfoBar(model, model.tab(false)) }),
            )
        }
    }
}

@Composable
fun InboxScreen(model: AppModel) {
    var other by rememberSaveable { mutableStateOf(false) }
    var tickerOpen by remember { mutableStateOf(false) }
    var currentTick by remember { mutableStateOf<String?>(null) }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val tabs = rememberSaveableStateHolder()
    val counts = rememberCounts(model, model.tab(other))

    ModalNavigationDrawer(
        drawerState = drawer,
        // Wischen gehört den Mails; das Menü öffnet über den Knopf
        gesturesEnabled = drawer.isOpen,
        drawerContent = { ModalDrawerSheet(Modifier.width(320.dp)) { Drawer(model) { scope.launch { drawer.close() } } } },
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxWidth().height(220.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFF17200F), Color.Transparent))),
            )
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.animateContentSize()) {
                    if (model.selected.isNotEmpty()) {
                        SelectionBar(model, model.tab(other))
                    } else {
                        // Knöpfe bündig mit den Mail-Karten
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            GradientPill(Modifier.size(44.dp), { scope.launch { drawer.open() } }) {
                                Icon(Icons.Outlined.Home, "Konten öffnen", tint = Green)
                            }
                            Text("Posteingang", Modifier.weight(1f).padding(start = 12.dp), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, maxLines = 1)
                            Box {
                                var menu by remember { mutableStateOf(false) }
                                IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, "Mehr") }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem(
                                        { Text("Debug · Sortier-Einblick") }, { menu = false; model.go(Screen.Insight) },
                                        leadingIcon = { Icon(Icons.Outlined.Insights, null, tint = Green) },
                                    )
                                }
                            }
                            GradientPill(Modifier.height(44.dp).width(76.dp), { model.go(Screen.Search) }) {
                                Icon(Icons.Outlined.Search, "Suchen", tint = Green)
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    Column(Modifier.fillMaxSize()) {
                        TickerStrip(model, counts, tickerOpen, { tickerOpen = !tickerOpen }) { currentTick = it }
                        Segmented(listOf("Relevant", "Sonstige"), if (other) 1 else 0, Modifier.padding(16.dp, 8.dp)) {
                            other = it == 1
                            model.selected = emptySet()
                        }
                        AnimatedContent(
                            other,
                            Modifier.weight(1f),
                            transitionSpec = {
                                val dir = if (targetState) 1 else -1
                                (slideInHorizontally(tween(260)) { dir * it / 4 } + fadeIn(tween(260))) togetherWith
                                    (slideOutHorizontally(tween(200)) { -dir * it / 4 } + fadeOut(tween(160)))
                            },
                            label = "tab",
                        ) { shown -> tabs.SaveableStateProvider(shown) { InboxTab(model, shown) } }
                    }
                    Overlay(tickerOpen, Modifier.offset(y = 50.dp).zIndex(2f)) { TickerList(model, counts, currentTick) }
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
private fun Overlay(visible: Boolean, modifier: Modifier, content: @Composable () -> Unit) =
    AnimatedVisibility(visible, modifier, expandVertically() + fadeIn(), shrinkVertically() + fadeOut()) { content() }

@Composable
fun FolderScreen(model: AppModel, name: String) {
    val folder = model.folders.firstOrNull { it.name == name }
    val all = model.visibleMails
    val list = remember(all, folder) { if (folder == null) emptyList() else all.filter(folder::matches) }
    Column(Modifier.fillMaxSize()) {
        if (model.selected.isNotEmpty()) SelectionBar(model, list)
        else Header(name, { model.back() }) {
            IconButton({ model.go(Screen.FolderEdit(name)) }) { Icon(Icons.Outlined.Edit, "Regeln bearbeiten") }
        }
        MailList(model, list, onEnd = model::loadOlder)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScreen(model: AppModel, box: Mailbox) {
    Column(Modifier.fillMaxSize()) {
        if (model.selected.isNotEmpty()) SelectionBar(model, model.boxMails)
        else Header(box.label, { model.back() })
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        PullToRefreshBox(model.busy, { model.loadBox(box) }, Modifier.fillMaxSize()) {
            MailList(model, model.boxMails, swipeable = false)
        }
    }
}
