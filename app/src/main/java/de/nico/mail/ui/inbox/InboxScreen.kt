package de.nico.mail.ui.inbox

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.outlined.MoveToInbox
import de.nico.mail.ui.components.LoadHint
import de.nico.mail.ui.components.SlowHint
import de.nico.mail.ai.infrastructure.OnDeviceAi
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.ui.platform.LocalConfiguration
import de.nico.mail.ui.HeaderTop
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import de.nico.mail.settings.domain.SelectionAction
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.material.icons.outlined.PersonSearch
import de.nico.mail.ui.Line
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.outlined.Check
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import de.nico.mail.email.domain.Detect
import de.nico.mail.email.domain.Info
import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.Mailbox
import de.nico.mail.email.domain.SortMode
import de.nico.mail.folder.domain.Ticker
import de.nico.mail.security.domain.Risk
import de.nico.mail.ui.AppModel
import de.nico.mail.ui.Black
import de.nico.mail.ui.Green
import de.nico.mail.ui.HeaderEnd
import de.nico.mail.ui.Grey
import de.nico.mail.ui.Panel
import de.nico.mail.ui.Red
import de.nico.mail.ui.Screen
import de.nico.mail.ui.White
import de.nico.mail.ui.components.AccountImage
import de.nico.mail.ui.components.ActionButton
import de.nico.mail.ui.components.ActionRow
import de.nico.mail.ui.components.Header
import de.nico.mail.ui.components.LoadingBar
import de.nico.mail.ui.components.MailList
import de.nico.mail.ui.components.Segmented
import de.nico.mail.ui.components.panel

/** Bis zu so vielen Mails wird ohne Rückfrage gelöscht. */
private const val ASK_ABOVE = 50

/** Was zu einer laufenden Auswahl gehört: oben die Anzahl, unten die Aktionen. */
class Selection {
    var list: List<Mail> = emptyList()
    var more = false
    var all by mutableStateOf(false)
    var confirm by mutableStateOf(false)
    val collecting get() = all && more
}

@Composable
fun rememberSelection(model: AppModel, list: List<Mail>, more: Boolean = false, load: () -> Unit = {}): Selection {
    // Jede neue Auswahl beginnt ohne "Alle"
    val active = model.selected.isNotEmpty()
    val selection = remember(active) { Selection() }
    selection.list = list
    selection.more = more
    LaunchedEffect(selection.all, list, more, model.loadingOlder) {
        if (selection.all) {
            model.selected = list.map { it.key }.toSet()
            if (more) load()
        }
    }
    return selection
}

/**
 * Die Auswahl liegt genau über der Kopfzeile und braucht keinen eigenen Platz: so verrutscht die
 * Liste unter dem Finger nicht.
 */
@Composable
fun SelectionHeader(model: AppModel, selection: Selection, header: @Composable () -> Unit) {
    val active = model.selected.isNotEmpty()
    Box {
        Column(Modifier.alpha(if (active) 0f else 1f)) { header() }
        if (active) Row(
            // Tipper daneben dürfen die verdeckte Kopfzeile nicht treffen
            Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton({ selection.all = false; model.selected = emptySet() }) { Icon(Icons.Outlined.Close, "Auswahl aufheben") }
            Text("${model.selected.size} ausgewählt", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            TextButton({ selection.all = true }) { Text("Alle") }
        }
    }
}

@Composable
fun SelectionActions(model: AppModel, selection: Selection, modifier: Modifier = Modifier) {
    if (model.selected.isEmpty()) return
    val chosen = selection.list.filter { it.key in model.selected }
    Column(modifier.fillMaxWidth().padding(12.dp).panel(28).padding(vertical = 8.dp)) {
            // Solange noch geladen wird, wäre "alle" nur ein Teil
            if (selection.collecting) {
                Text("Weitere werden geladen …", Modifier.padding(horizontal = 14.dp), color = Grey, fontSize = 13.sp)
                LoadingBar()
            }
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
                        val allSpam = chosen.all { it.box == Mailbox.SPAM || model.verdict(it).risk != Risk.NONE }
                        if (chosen.size > ASK_ABOVE && !oneSender && !allSpam) selection.confirm = true
                        else model.move(chosen, Mailbox.TRASH)
                    }
                }
            }
        }
    }
    if (selection.confirm) AlertDialog(
        onDismissRequest = { selection.confirm = false },
        title = { Text("${chosen.size} Mails löschen?") },
        text = { Text("Sie kommen von verschiedenen Absendern und wandern in den Papierkorb.") },
        confirmButton = { TextButton({ selection.confirm = false; model.move(chosen, Mailbox.TRASH) }) { Text("Löschen", color = Red) } },
        dismissButton = { TextButton({ selection.confirm = false }) { Text("Abbrechen") } },
    )
}

/** Dezente Hinweise (Code, Paket, Termin, Rechnung); scrollen mit der Liste weg. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InfoBar(model: AppModel, mails: List<Mail>) {
    val context = LocalContext.current
    val hidden = model.settings.hiddenInfos
    val off = model.settings.offInfos
    // Im Hintergrund: die Liste ruckelt sonst bei jeder Änderung; bis dahin bleibt der alte Stand
    val infos by produceState(emptyList<Info>(), mails, hidden, off) {
        value = withContext(Dispatchers.Default) {
            val now = System.currentTimeMillis()
            Detect.infos(mails.filter { now - it.date < 21 * 86_400_000L && model.verdict(it).risk == Risk.NONE }, now, hidden)
                .filter { it.kind !in off }
        }
    }
    var explain by remember { mutableStateOf<Info?>(null) }
    explain?.let { info ->
        AlertDialog(
            onDismissRequest = { explain = null },
            title = { Text("Warum dieser Hinweis?") },
            text = { Text("${info.title.substringBefore(" ·")}: ${info.reason}.\n\n${info.mail.subject}") },
            confirmButton = { TextButton({ explain = null; model.open(info.mail) }) { Text("Mail öffnen") } },
            dismissButton = {
                TextButton({
                    model.saveSettings(model.settings.copy(hiddenInfos = model.settings.hiddenInfos + "${info.kind}:${info.mail.key}"))
                    explain = null
                }) { Text("Ausblenden") }
            },
        )
    }
    if (infos.isEmpty()) return
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        infos.forEach { info ->
            Column(
                // Langes Drücken erklärt den Hinweis und kann ihn ausblenden
                Modifier.width(190.dp).panel(12).combinedClickable(onLongClick = { explain = info }) {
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
fun BottomBar(model: AppModel, calendar: Boolean, again: () -> Unit = {}) {
    // Die Pille startet auf der Seite, von der man kommt, und gleitet herüber
    var shown by remember { mutableStateOf(model.lastCalendar) }
    LaunchedEffect(calendar) {
        shown = calendar
        model.lastCalendar = calendar
    }
    Segmented(listOf("✉  E-Mail", "▦  Kalender"), if (shown) 1 else 0, Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
        if (it == 1 && !calendar) model.go(Screen.Calendar)
        if (it == 0) if (calendar) model.home() else again()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InboxTab(model: AppModel, other: Boolean, top: Int, onPull: (Float) -> Unit, collapsed: (Boolean) -> Unit, barBelow: () -> Dp, ticker: @Composable () -> Unit) {
    val tab = model.tab(other)
    val sort = model.sort
    val visible = remember(tab, model.folders, model.category, model.onlyFiles, model.onlyUnread, sort) {
        sort.apply(model.inbox(other))
    }
    Column(Modifier.fillMaxSize()) {
        PullBar(model.busy, { model.refresh() }, onPull = onPull) {
            // Ticker und Hinweise gehören zur Liste und rollen mit weg
            MailList(model, visible, onEnd = model::loadOlder, top = top, topFade = true, collapsed = collapsed, barBelow = barBelow, header = {
                Column(Modifier.padding(top = 8.dp)) {
                    ticker()
                    // Die Filter stehen unter der Ordner-Leiste
                    if (other) ActionRow {
                        listOf("Alle", "Social", "Werbung", "Updates", "Newsletter").forEach {
                            FilterChip(model.category == it, { model.category = it }, { Text(it) })
                        }
                    }
                    if (!other) InfoBar(model, model.tab(false))
                }
            })
        }
    }
}

/** Herunterziehen zum Neuladen, mit unserem Balken statt des Kreises. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PullBar(busy: Boolean, refresh: () -> Unit, onPull: ((Float) -> Unit)? = null, content: @Composable () -> Unit) {
    val state = rememberPullToRefreshState()
    // Im Posteingang zeigt die Kopfzeile den Fortschritt, dort wo auch der Ladebalken läuft
    if (onPull != null) LaunchedEffect(state) { snapshotFlow { state.distanceFraction }.collect { onPull(it) } }
    PullToRefreshBox(
        busy, refresh, Modifier.fillMaxSize(), state = state,
        indicator = {
            if (onPull == null) {
                if (busy) LoadingBar() else PullLine(state.distanceFraction)
            }
        },
    ) { content() }
}

@Composable
private fun PullLine(fraction: Float) {
    if (fraction > 0.02f) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.fillMaxWidth(fraction.coerceAtMost(1f) * 0.9f).padding(vertical = 2.dp).height(3.dp).background(Green, CircleShape))
    }
}

/** Fester Platz unter der Überschrift für Laden und Herunterziehen. */
@Composable
private fun StatusLine(loading: Boolean, pull: () -> Float) =
    Box(Modifier.fillMaxWidth().height(5.dp)) { if (loading) LoadingBar() else PullLine(pull()) }

@Composable
fun InboxScreen(model: AppModel) {
    var other by rememberSaveable { mutableStateOf(false) }
    var tickerOpen by remember { mutableStateOf(false) }
    var currentTick by remember { mutableStateOf<String?>(null) }
    var currentEvent by remember { mutableStateOf<Long?>(null) }
    var menu by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    // Erneutes Antippen scrollt nach oben
    var topRelevant by rememberSaveable { mutableIntStateOf(0) }
    var topOther by rememberSaveable { mutableIntStateOf(0) }
    var pull by remember { mutableFloatStateOf(0f) }
    // Die Ordner-Liste hängt genau unter der Ticker-Leiste, wo auch immer die gerade ist
    var areaTop by remember { mutableFloatStateOf(0f) }
    var stripBottom by remember { mutableFloatStateOf(0f) }
    var screenTop by remember { mutableFloatStateOf(0f) }
    var listTop by remember { mutableFloatStateOf(0f) }
    // Relevant/Sonstige ist nur ganz oben groß; der Wechsel läuft immer in Ruhe, egal wie schnell gewischt wird
    var small by remember { mutableStateOf(false) }
    // Im geteilten Bildschirm zählt jede Zeile
    val cramped = LocalConfiguration.current.screenHeightDp < 560
    val shrink = animateFloatAsState(if (small || cramped) 1f else 0f, tween(280, easing = FastOutSlowInEasing), label = "shrink")
    // Der Umschalter unten geht beim Runterlesen weg und kommt beim Zurückwischen wieder
    var down by remember { mutableStateOf(false) }
    val hideBar = down && small
    val fabBottom by animateDpAsState(if (hideBar) 20.dp else 80.dp, label = "fab")
    // Mit Laufleiste rückt der Schreiben-Knopf nach links; so kann die Leiste immer gleich lang bleiben
    val fabEnd by animateDpAsState(if (model.sort == SortMode.SENDER) 52.dp else 20.dp, label = "fabEnd")
    val scope = rememberCoroutineScope()
    val closeOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                tickerOpen = false
                if (available.y < -4f) down = true else if (available.y > 4f) down = false
                return Offset.Zero
            }
        }
    }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val tabs = rememberSaveableStateHolder()
    val density = LocalDensity.current
    val counts = rememberCounts(model, model.tab(other))
    val selection = rememberSelection(model, model.inbox(other), model.hasOlder, model::loadOlder)
    val today = rememberToday()

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { tickerOpen = false }

    ModalNavigationDrawer(
        drawerState = drawer,
        // Wischen gehört den Mails; das Menü öffnet über den Knopf
        gesturesEnabled = drawer.isOpen,
        drawerContent = { ModalDrawerSheet(Modifier.width(320.dp)) { Drawer(model) { scope.launch { drawer.close() } } } },
    ) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { screenTop = it.boundsInRoot().top }) {
            Box(
                // Endet genau in der Farbe, mit der die Liste darunter beginnt
                Modifier.fillMaxSize().drawBehind {
                    val end = if (listTop > screenTop) listTop - screenTop else 160.dp.toPx()
                    drawRect(Brush.verticalGradient(listOf(HeaderTop, HeaderEnd), 0f, end), size = Size(size.width, end))
                },
            )
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.animateContentSize()) {
                    SelectionHeader(model, selection) {
                        // Knöpfe bündig mit den Mail-Karten
                        Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            val chosen = model.account
                            RoundButton({ scope.launch { drawer.open() } }) {
                                if (chosen == null) Icon(Icons.Outlined.Home, "Konten öffnen", tint = Green)
                                else Box(Modifier.semantics { contentDescription = "Konten öffnen" }) { AccountImage(model, chosen, 42) }
                            }
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text("Posteingang", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp, maxLines = 1)
                                // Beim ersten Einbinden dauert es: sagen, was passiert
                                if (model.loadingOlder) Text("wird geladen · ${model.visibleMails.size} Mails", color = Grey, fontSize = 11.sp, maxLines = 1)
                            }
                            Box {
                                IconButton({ menu = true }) { Icon(Icons.Outlined.MoreVert, "Mehr") }
                                if (model.unseen) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(9.dp).background(Red, CircleShape))
                                DropdownMenu(menu, { menu = false }) {
                                    if (model.problems.isNotEmpty()) DropdownMenuItem(
                                        { Text("Meldungen (${model.problems.size})") }, { menu = false; model.go(Screen.Messages) },
                                        leadingIcon = { Icon(Icons.Outlined.ErrorOutline, null, tint = if (model.unseen) Red else Grey) },
                                    )
                                    DropdownMenuItem(
                                        { Text("Statistik") }, { menu = false; model.go(Screen.Stats) },
                                        leadingIcon = { Icon(Icons.Outlined.BarChart, null, tint = Green) },
                                    )
                                    DropdownMenuItem(
                                        { Text("Debug") }, { menu = false; model.go(Screen.Insight) },
                                        leadingIcon = { Icon(Icons.Outlined.Insights, null, tint = Green) },
                                    )
                                }
                            }
                            Box {
                                IconButton({ sorting = true }) {
                                    // Grünes Zeichen: andere Sortierung. Zahl daran: so viele Filter sind aktiv.
                                    val count = listOf(model.onlyFiles, model.onlyUnread).count { it }
                                    Box {
                                        Icon(Icons.AutoMirrored.Outlined.Sort, "Sortieren und filtern", tint = if (model.sort == SortMode.NEWEST) White else Green)
                                        if (count > 0) Box(
                                            Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-6).dp).size(14.dp).clip(CircleShape).background(Green),
                                            contentAlignment = Alignment.Center,
                                        ) { Text("$count", color = Color.Black, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold) }
                                    }
                                }
                                SortMenu(model, sorting, filters = true) { sorting = false }
                            }
                            RoundButton({ model.go(Screen.Search()) }) { Icon(Icons.Outlined.Search, "Suchen", tint = Green) }
                        }
                    }
                }
                StatusLine(model.busy || model.loadingOlder) { pull }
                Box(Modifier.weight(1f).onGloballyPositioned { areaTop = it.boundsInRoot().top }) {
                    Column(Modifier.fillMaxSize().nestedScroll(closeOnScroll)) {
                        Segmented(
                            listOf("Relevant", "Sonstige"), if (other) 1 else 0, Modifier.padding(start = 14.dp, end = 14.dp), { shrink.value },
                            leading = if (model.assistant.state == OnDeviceAi.State.NONE) null else { side -> AiButton(side) { tickerOpen = false; model.go(Screen.Assistant) } },
                        ) {
                            if (other == (it == 1)) { if (other) topOther++ else topRelevant++ }
                            other = it == 1
                            tickerOpen = false
                            model.selected = emptySet()
                        }
                        AnimatedContent(
                            other,
                            Modifier.weight(1f).onGloballyPositioned { listTop = it.boundsInRoot().top },
                            transitionSpec = {
                                val dir = if (targetState) 1 else -1
                                (slideInHorizontally(tween(260)) { dir * it / 4 } + fadeIn(tween(260))) togetherWith
                                    (slideOutHorizontally(tween(200)) { -dir * it / 4 } + fadeOut(tween(160)))
                            },
                            label = "tab",
                        ) { shown ->
                            tabs.SaveableStateProvider(shown) {
                                InboxTab(model, shown, if (shown) topOther else topRelevant, { if (shown == other) pull = it }, { if (shown == other) small = it }, { 68.dp }) {
                                    Box(Modifier.onGloballyPositioned { if (shown == other) stripBottom = it.boundsInRoot().bottom }) {
                                        TickerStrip(model, counts, today, tickerOpen, { tickerOpen = !tickerOpen }) { folder, event -> currentTick = folder; currentEvent = event }
                                    }
                                }
                            }
                        }
                    }
                    // Ein Tippen oder Wischen daneben schließt nur den Ticker
                    if (tickerOpen) Box(
                        Modifier.matchParentSize().zIndex(1f).pointerInput(Unit) { detectTapGestures(onPress = { tickerOpen = false }) },
                    )
                    Overlay(
                        tickerOpen,
                        Modifier.offset { IntOffset(0, (stripBottom - areaTop + 4.dp.toPx()).roundToInt()) }.zIndex(2f),
                    ) { TickerList(model, counts, today, currentTick, currentEvent) }
                }
            }
            // Liegt über der Liste und gleitet nur: so ruckelt beim Scrollen nichts
            AnimatedVisibility(
                !hideBar && model.selected.isEmpty(),
                Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(tween(240)) { it } + fadeIn(tween(240)),
                exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(180)),
            ) {
                Box(Modifier.background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Black))) {
                    BottomBar(model, false) {
                        down = false
                        if (other) topOther++ else topRelevant++
                    }
                }
            }
            SelectionActions(model, selection, Modifier.align(Alignment.BottomCenter).zIndex(3f))
            if (model.selected.isEmpty()) FloatingActionButton(
                { model.go(Screen.Compose()) },
                Modifier.align(Alignment.BottomEnd).padding(end = fabEnd, bottom = fabBottom),
                containerColor = Green, contentColor = Black,
            ) { Icon(Icons.Outlined.Edit, "Neue Mail") }
        }
    }
}

@Composable
private fun RoundButton(onClick: () -> Unit, content: @Composable () -> Unit) =
    Box(Modifier.size(42.dp).clip(CircleShape).background(Panel).clickable(onClick = onClick), contentAlignment = Alignment.Center) { content() }

@Composable
fun SortMenu(model: AppModel, open: Boolean, filters: Boolean = false, close: () -> Unit) = DropdownMenu(open, close) {
    @Composable
    fun heading(text: String) = Text(text, Modifier.padding(start = 12.dp, top = 6.dp, bottom = 2.dp), color = Grey, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    if (filters) heading("SORTIEREN")
    SortMode.entries.forEach { mode ->
        DropdownMenuItem({ Text(mode.label, color = if (model.sort == mode) Green else White) }, { model.sort = mode; close() })
    }
    if (filters) {
        HorizontalDivider(color = Line)
        heading("FILTERN")
        @Composable
        fun toggle(label: String, on: Boolean, set: (Boolean) -> Unit) = DropdownMenuItem(
            { Text(label, color = if (on) Green else White) }, { set(!on); close() },
            trailingIcon = { if (on) Icon(Icons.Outlined.Check, null, tint = Green) },
        )
        toggle("Nur mit Anhang", model.onlyFiles) { model.onlyFiles = it }
        toggle("Nur ungelesene", model.onlyUnread) { model.onlyUnread = it }
    }
}

@Composable
private fun Overlay(visible: Boolean, modifier: Modifier, content: @Composable () -> Unit) =
    AnimatedVisibility(visible, modifier, expandVertically() + fadeIn(), shrinkVertically() + fadeOut()) { content() }

@Composable
fun FolderScreen(model: AppModel, name: String) {
    val folder = model.folders.firstOrNull { it.name == name }
    val all = model.visibleMails
    val sort = model.sort
    val list = remember(all, folder, sort) { if (folder == null) emptyList() else sort.apply(all.filter(folder::matches)) }
    val selection = rememberSelection(model, list, model.hasOlder, model::loadOlder)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SelectionHeader(model, selection) {
                Header(name, { model.back() }) {
                    IconButton({ model.go(Screen.FolderEdit(name)) }) { Icon(Icons.Outlined.Edit, "Regeln bearbeiten") }
                }
            }
            MailList(model, list, onEnd = model::loadOlder)
        }
        SelectionActions(model, selection, Modifier.align(Alignment.BottomCenter))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScreen(model: AppModel, box: Mailbox) {
    // Der Export ist ein Werkzeug zum Verbessern der Filter: erst fünfmal auf "Spam" tippen
    var taps by rememberSaveable { mutableIntStateOf(0) }
    val selection = rememberSelection(model, model.boxMails)
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        SelectionHeader(model, selection) { Header(box.label, { model.back() }, tap = { taps++ }) }
        if (box == Mailbox.SPAM && taps >= 5) SpamExport(model)
        if (model.boxMails.isEmpty()) {
            val error = model.boxError
            if (error != null) LoadHint(error) { model.loadBox(box) }
            else if (model.boxLoading) SlowHint()
        }
        PullBar(model.busy, { model.loadBox(box) }) {
            val sort = model.sort
            val mails = model.boxMails
            MailList(
                model, remember(mails, sort) { sort.apply(mails) }, swipeable = false,
                onEnd = { model.loadOlderBox(box) }, older = model.loadingBox,
            )
        }
    }
    SelectionActions(model, selection, Modifier.align(Alignment.BottomCenter))
    }
}

/** Von Hand Eingestuftes gesammelt speichern, um die Filter daran zu verbessern. */
@Composable
private fun SpamExport(model: AppModel) {
    var ask by remember { mutableStateOf(false) }
    val count = model.spamMarks.size
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (count == 0) "Was du ab jetzt als Spam markierst, kannst du hier exportieren." else "Von dir markiert: $count",
            Modifier.weight(1f), color = Grey, fontSize = 13.sp,
        )
        if (count > 0) TextButton({ ask = true }, enabled = !model.busy) { Text("Exportieren") }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("$count Mails exportieren?") },
        text = { Text("Es entsteht spam-beispiele.zip in Downloads: die Originalmails und ein Bericht. Darin stehen deine Adresse und Mailinhalte. Gib die Datei nur gezielt weiter und lade sie nicht öffentlich hoch.") },
        confirmButton = { TextButton({ ask = false; model.exportSpam() }) { Text("Exportieren") } },
        dismissButton = { TextButton({ ask = false }) { Text("Abbrechen") } },
    )
}

/** Erstes Feld in der Pille: so breit wie hoch, gezeichnet wie ein nicht gewählter Reiter, nur in der Akzentfarbe. */
@Composable
private fun AiButton(side: Dp, onClick: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(side).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.AutoAwesome, "KI-Überblick", Modifier.size(side * 0.46f), tint = Green)
    }
    Box(Modifier.padding(end = 3.dp).width(1.dp).height(side * 0.5f).background(Line))
}
