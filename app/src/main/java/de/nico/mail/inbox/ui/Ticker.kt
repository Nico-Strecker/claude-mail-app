package de.nico.mail.inbox.ui

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import de.nico.mail.App
import de.nico.mail.AppModel
import de.nico.mail.Screen
import de.nico.mail.core.data.Calendars
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.domain.Agenda
import de.nico.mail.core.domain.Count
import de.nico.mail.core.domain.Ticker
import de.nico.mail.core.model.Event
import de.nico.mail.core.model.Mail

@Composable
fun rememberCounts(model: AppModel, mails: List<Mail>): List<Count> = remember(model.folders, mails, model.settings.days) {
    Ticker.counts(model.folders, mails, System.currentTimeMillis() - model.settings.days * DateUtils.DAY_IN_MILLIS)
}

/** Heutige Termine, die noch nicht vorbei sind; jede Minute neu geprüft, solange die App offen ist. */
@Composable
fun rememberToday(): List<Event> {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val events by produceState(emptyList<Event>(), owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        val now = System.currentTimeMillis()
                        val zone = java.time.ZoneId.systemDefault()
                        Calendars.upcoming(context, 2).filter { Agenda.pending(it.begin, it.end, it.allDay, now, zone) }
                    }.getOrDefault(emptyList())
                }
                delay(60_000)
            }
        }
    }
    return events
}

private fun whenToday(e: Event): String {
    val now = System.currentTimeMillis()
    fun clock(time: Long) = android.text.format.DateFormat.format("HH:mm", time).toString()
    return when {
        e.allDay -> "Heute"
        e.begin <= now -> "Jetzt bis ${clock(e.end)}"
        else -> clock(e.begin)
    }
}

/** Ein Eintrag im Durchlauf: ein Ordner oder ein Termin. */
private data class Slide(val label: String, val text: String, val folder: String?, val event: Long?)

/** Schmale Ticker-Leiste; die aufgeklappte Liste liegt über dem Inhalt. */
@Composable
fun TickerStrip(model: AppModel, counts: List<Count>, events: List<Event>, open: Boolean, toggle: () -> Unit, current: (folder: String?, event: Long?) -> Unit) {
    val context = LocalContext.current
    val now = System.currentTimeMillis() / 60_000
    val ticks = remember(counts, events, now) {
        events.map { Slide(whenToday(it), it.title, null, it.id) } + Ticker.ticks(counts).map { Slide(it.folder, it.text, it.folder, null) }
    }
    var index by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(open, ticks) {
        while (!open && ticks.size > 1) {
            delay(3800)
            index++
        }
    }
    val tick = if (ticks.isEmpty()) null else ticks[index % ticks.size]
    LaunchedEffect(tick) { current(tick?.folder, tick?.event) }
    val rotation by animateFloatAsState(if (open) 90f else 0f, label = "chevron")
    Row(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(44.dp).panel(12), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = if (open) null to true else tick to false,
            modifier = Modifier.weight(1f).fillMaxHeight().clickable {
                val folder = tick?.folder
                val event = tick?.event
                when {
                    open -> toggle()
                    folder != null -> model.go(Screen.FolderView(folder))
                    event != null -> runCatching { Calendars.open(context, event) }.onFailure { model.fail("Keine Kalender-App gefunden") }
                    else -> toggle()
                }
            },
            transitionSpec = {
                (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
            },
            label = "tick",
        ) { (shown, expanded) ->
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                when {
                    expanded -> Text("${counts.sumOf { it.new }} neu · ${counts.sumOf { it.unread }} ungelesen", color = Grey)
                    shown != null -> {
                        Text(shown.label + "  ", fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(shown.text, color = Green, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    else -> Text("Nichts Neues", color = Grey)
                }
            }
        }
        Box(Modifier.width(48.dp).fillMaxHeight().clickable(onClickLabel = "Ordner-Liste", onClick = toggle).semantics { contentDescription = "Ordner-Liste" }, contentAlignment = Alignment.Center) {
            Text("›", Modifier.rotate(rotation), color = Green, fontSize = 22.sp)
        }
    }
}

@Composable
fun TickerList(model: AppModel, counts: List<Count>, events: List<Event>, current: String?, currentEvent: Long?) {
    val context = LocalContext.current
    val sorted = if (model.settings.currentFirst) counts.sortedByDescending { it.name == current } else counts
    val state = rememberLazyListState()
    // Kurzes Aufleuchten des Termins, der beim Aufklappen gerade durchlief
    val glow = remember { Animatable(0f) }
    var target by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) {
        val position = events.indexOfFirst { it.id == currentEvent }
        if (position < 0) return@LaunchedEffect
        delay(220)
        // Ordner, dann die Überschrift, dann die Termine
        state.animateScrollToItem(sorted.size + 1 + position)
        target = currentEvent
        glow.animateTo(1f, tween(220))
        delay(450)
        glow.animateTo(0f, tween(700))
    }
    // Höchstens fünf Zeilen, der Rest wird gescrollt
    Column(Modifier.padding(horizontal = 14.dp).fillMaxWidth().shadow(16.dp, RoundedCornerShape(12.dp)).panel(12)) {
        LazyColumn(Modifier.heightIn(max = 280.dp), state = state) {
            items(sorted, key = { it.name }) { c ->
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
            if (events.isNotEmpty()) item(key = "termine") {
                Text(
                    "TERMINE HEUTE", Modifier.padding(start = 14.dp, top = 12.dp, bottom = 4.dp),
                    color = Grey, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                )
            }
            items(events, key = { "termin-${it.id}-${it.begin}" }) { e ->
                Row(
                    Modifier.fillMaxWidth().height(56.dp)
                        .background(Green.copy(alpha = if (e.id == target) glow.value * 0.22f else 0f))
                        .clickable { runCatching { Calendars.open(context, e.id) }.onFailure { model.fail("Keine Kalender-App gefunden") } }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(e.title, Modifier.weight(1f).padding(end = 10.dp), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(whenToday(e), color = Green, fontSize = 13.sp)
                }
            }
        }
        // Immer erreichbar, auch wenn schon Ordner da sind
        TextButton({ model.go(Screen.FolderEdit(null)) }, Modifier.fillMaxWidth()) { Text("+ Virtuellen Ordner anlegen") }
    }
}
