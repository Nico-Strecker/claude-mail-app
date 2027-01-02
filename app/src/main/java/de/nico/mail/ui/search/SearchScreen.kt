package de.nico.mail.ui.search

import de.nico.mail.ui.Yellow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.text.style.TextOverflow
import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.SearchQuery
import de.nico.mail.ui.AppModel
import de.nico.mail.ui.Green
import de.nico.mail.ui.Grey
import de.nico.mail.ui.White
import de.nico.mail.ui.components.ActionRow
import de.nico.mail.ui.components.Input
import de.nico.mail.ui.components.LoadingBar
import de.nico.mail.ui.components.MailList
import de.nico.mail.ui.components.PillBorder
import de.nico.mail.ui.components.PillFill
import de.nico.mail.ui.inbox.SelectionActions
import de.nico.mail.ui.inbox.SelectionHeader
import de.nico.mail.ui.inbox.rememberSelection
import de.nico.mail.ui.inbox.SortMenu

private enum class Range(val label: String, val days: Int) {
    YEAR("Dieses Jahr", 0), DAY("Letzter Tag", 1), WEEK("Letzte Woche", 7), MONTH("Letzter Monat", 31), LAST_YEAR("Letztes Jahr", 365);

    fun start(): Long {
        val calendar = java.util.Calendar.getInstance()
        if (days == 0) calendar.set(calendar.get(java.util.Calendar.YEAR), 0, 1, 0, 0, 0)
        else calendar.add(java.util.Calendar.DAY_OF_YEAR, -days)
        // Auf volle Stunden, damit dieselbe Auswahl dieselbe Suche bleibt
        calendar.set(java.util.Calendar.MINUTE, 0)
        calendar.set(java.util.Calendar.SECOND, 0)
        calendar.set(java.util.Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }
}

@Composable
fun SearchScreen(model: AppModel, start: String = "") {
    var text by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf(start) }
    var subject by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var extended by rememberSaveable { mutableStateOf(start.isNotEmpty()) }
    var attachment by rememberSaveable { mutableStateOf(false) }
    var unread by rememberSaveable { mutableStateOf(false) }
    var range by rememberSaveable { mutableStateOf(Range.YEAR) }
    var ranged by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    // Vorausgefüllt braucht es keine Tastatur
    var focused by rememberSaveable { mutableStateOf(start.isNotEmpty()) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(from) { model.searchSender = from }
    LaunchedEffect(model.senderRequest) {
        model.senderRequest?.let {
            text = ""; subject = ""; body = ""; from = it; extended = true
            model.senderRequest = null
        }
    }
    val since = remember(range, ranged) { if (ranged) range.start() else 0L }
    val query = SearchQuery(text, from, subject, body, unread, attachment, since)
    LaunchedEffect(query, model.sort) { model.search(query) }
    // Nur beim ersten Öffnen die Tastatur zeigen, nicht nach der Rückkehr aus einer Mail
    LaunchedEffect(Unit) {
        if (!focused) {
            focused = true
            focus.requestFocus()
        }
    }

    // Wer in den Treffern liest, braucht die Felder nicht: sie klappen weich ein, die Filter bleiben
    val collapse = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6f && extended) {
                    extended = false
                    keyboard?.hide()
                }
                return Offset.Zero
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ model.back() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
            Row(
                Modifier.weight(1f).height(52.dp).clip(CircleShape).background(PillFill).border(1.5.dp, PillBorder, CircleShape).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = Green)
                Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    if (text.isEmpty()) Text("Mails durchsuchen", color = Grey)
                    BasicTextField(
                        text, { text = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                        textStyle = TextStyle(color = White, fontSize = 16.sp), cursorBrush = SolidColor(Green),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    )
                }
                if (text.isNotEmpty()) IconButton({ text = "" }) { Icon(Icons.Outlined.Close, "Leeren", Modifier.size(18.dp)) }
                // Einklappen blendet nur die Felder aus, die Filter gelten weiter
                IconButton({ extended = !extended }) {
                    val active = extended || from.isNotEmpty() || subject.isNotEmpty() || body.isNotEmpty()
                    Icon(Icons.Outlined.Tune, "Erweiterte Suche", tint = if (active) Green else Grey)
                }
            }
        }
        AnimatedVisibility(extended) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Input("Von", from) { from = it }
                Input("Betreff", subject) { subject = it }
                Input("Im Text", body) { body = it }
            }
        }
        ActionRow {
            // Eingeklappt bleibt sichtbar, wonach noch gefiltert wird; das Kreuz entfernt den Filter
            if (!extended) listOf<Triple<String, String, () -> Unit>>(
                Triple("Von", from) { from = "" }, Triple("Betreff", subject) { subject = "" }, Triple("Text", body) { body = "" },
            ).filter { it.second.isNotEmpty() }.forEach { (name, value, clear) ->
                FilterChip(
                    true, clear, { Text("$name: ${value.take(24)}") }, shape = CircleShape,
                    trailingIcon = { Icon(Icons.Outlined.Close, "Filter entfernen", Modifier.size(18.dp)) },
                )
            }
            FilterChip(unread, { unread = !unread }, { Text("Ungelesen") }, shape = CircleShape)
            FilterChip(attachment, { attachment = !attachment }, { Text("Mit Anhang") }, shape = CircleShape)
            // Zeitraum steht am Ende; der Pfeil öffnet die Auswahl
            Box {
                FilterChip(
                    ranged, { ranged = !ranged }, { Text(range.label) }, shape = CircleShape,
                    trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, "Zeitraum wählen", Modifier.size(24.dp).clip(CircleShape).clickable { menu = true }) },
                )
                DropdownMenu(menu, { menu = false }) {
                    Range.entries.forEach { r ->
                        DropdownMenuItem({ Text(r.label, color = if (ranged && r == range) Green else White) }, { range = r; ranged = true; menu = false })
                    }
                }
            }
        }
        if (model.searching) LoadingBar()
        val sort = model.sort
        val all = remember(model.results, sort) { sort.apply(model.results) }
        // Kommen während der Suche Treffer dazu, darf die gerade gelesene Stelle nicht hinten herausfallen
        val seen = remember(query, sort) { arrayOfNulls<String>(1) }
        var similarOpen by rememberSaveable { mutableStateOf(true) }
        var debug by remember { mutableStateOf(false) }
        // Genaue Treffer zuerst; bloß ähnliche stehen in einem eigenen Abschnitt darunter
        val (close, exact) = remember(all, model.indexVersion) { all.partition(model::fuzzy) }
        val matching = remember(exact, close, similarOpen) { if (similarOpen) exact + close else exact }
        val list = remember(matching, model.shown) {
            val at = seen[0]?.let { key -> matching.indexOfFirst { it.key == key } } ?: -1
            matching.take(maxOf(model.shown, at + 200))
        }
        // "Alle" meint alle Treffer, nicht nur die gerade angezeigten
        val selection = rememberSelection(model, matching, model.hasMoreResults, model::searchMore)
        SelectionHeader(model, selection) { Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${exact.size} Mails", color = Grey, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            IconButton({ debug = true }) {
                Icon(Icons.Outlined.BugReport, "Suchlauf ansehen", Modifier.size(18.dp), tint = Grey)
            }
            Box {
                TextButton({ sorting = true }) { Text(model.sort.label + " ▾", fontSize = 13.sp) }
                SortMenu(model, sorting) { sorting = false }
            }
        } }
        // Die Trennzeile bleibt auch zugeklappt stehen
        val divider: Pair<Int, @Composable () -> Unit>? = if (close.isEmpty() || list.size < exact.size) null else exact.size to {
            SimilarHeading(close.size, similarOpen) { similarOpen = !similarOpen }
        }
        Box(Modifier.weight(1f).nestedScroll(collapse)) {
            MailList(model, list, swipeable = false, onEnd = model::searchMore, loading = model.searching, pin = "$query ${model.sort}", onSeen = { seen[0] = it }, divider = divider)
            SelectionActions(model, selection, Modifier.align(Alignment.BottomCenter))
        }
        if (debug) SearchRun(model, all, close) { debug = false }
        if (matching.size > list.size) TextButton({ model.shown += 1000 }, Modifier.fillMaxWidth()) {
            Text("Mehr anzeigen (${matching.size - list.size} weitere)")
        }
    }
}

@Composable
private fun SimilarHeading(count: Int, open: Boolean, toggle: () -> Unit) = Row(
    Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().clip(CircleShape).background(PillFill)
        .border(1.dp, PillBorder, CircleShape).clickable(onClick = toggle).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text("≈  Ähnliche Treffer", Modifier.weight(1f), color = Yellow, fontSize = 14.sp)
    Text("$count", color = Grey, fontSize = 13.sp)
    Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (open) "Zuklappen" else "Aufklappen", tint = Grey)
}

/** Alles zur letzten Suche an einem Ort: was nacheinander geschah und warum jede Mail dabei ist. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchRun(model: AppModel, all: List<Mail>, close: List<Mail>, dismiss: () -> Unit) {
    var hits by remember { mutableStateOf(false) }
    val similar = remember(close) { close.mapTo(HashSet()) { it.key } }
    ModalBottomSheet(dismiss) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!hits, { hits = false }, { Text("Ablauf") }, shape = CircleShape)
            FilterChip(hits, { hits = true }, { Text("Treffer (${all.size})") }, shape = CircleShape)
        }
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            if (!hits) items(model.searchSteps) { (time, step) ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text("$time ms", Modifier.width(72.dp), color = Green, fontSize = 12.sp)
                    Text(step, color = White, fontSize = 12.sp, lineHeight = 16.sp)
                }
            }
            else items(all.take(150)) { mail ->
                Column(Modifier.padding(vertical = 5.dp)) {
                    Text("${mail.from} · ${mail.subject}", color = White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(model.why(mail), color = if (mail.key in similar) Yellow else Grey, fontSize = 11.sp, lineHeight = 15.sp)
                }
            }
        }
    }
}
