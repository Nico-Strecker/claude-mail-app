package de.nico.mail.calendar.ui

import de.nico.mail.core.designsystem.HeaderTop
import de.nico.mail.core.designsystem.HeaderEnd
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import de.nico.mail.core.domain.Agenda
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.core.designsystem.White
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import java.time.YearMonth
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import android.Manifest
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import de.nico.mail.core.model.Event
import de.nico.mail.core.data.Calendars
import de.nico.mail.core.data.showRoute
import de.nico.mail.AppModel
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.panel
import de.nico.mail.inbox.ui.BottomBar

/** So viele Tage lädt und zeigt der Kalender ab dem gewählten Tag. */
private const val SPAN = 400

private const val NOT_PICKED = Long.MIN_VALUE

@Composable
fun CalendarScreen(model: AppModel) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Calendars.allowed(context)) }
    var events by remember { mutableStateOf<List<Event>?>(null) }
    var from by rememberSaveable { mutableStateOf(NOT_PICKED) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var page by remember { mutableStateOf(YearMonth.now()) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val owner = LocalLifecycleOwner.current
    // Nach Rückkehr aus der Kalender-App neu laden, offen jede Minute
    LaunchedEffect(allowed, owner, from, today) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                events = withContext(Dispatchers.IO) {
                    runCatching {
                        if (from == NOT_PICKED || from == today.toEpochDay()) Calendars.upcoming(context, SPAN, 1500)
                        else LocalDate.ofEpochDay(from).atStartOfDay(zone).toInstant().toEpochMilli()
                            .let { Calendars.range(context, it, it + SPAN * 86_400_000L, 1500) }
                    }.getOrDefault(emptyList())
                }
                now = System.currentTimeMillis()
                delay(60_000)
            }
        }
    }
    // Ab diesem Tag zeigen Liste und Tagesleiste; die Datumswahl verschiebt ihn
    val anchor = if (from == NOT_PICKED) today else LocalDate.ofEpochDay(from)
    val days = remember(events, anchor) {
        events.orEmpty().groupBy { Agenda.day(it.begin, it.allDay, anchor, zone) }.toSortedMap()
            // Der gewählte Tag steht auch ohne Termine da
            .apply { if (from != NOT_PICKED) putIfAbsent(anchor, emptyList()) }
    }
    // Position jeder Tagesüberschrift in der Liste
    val starts = remember(days) {
        var at = 0
        days.entries.associate { (day, list) -> day to at.also { at += maxOf(1, list.size) + 1 } }
    }
    val next = remember(events, now) { events.orEmpty().firstOrNull { !it.allDay && it.end > now }?.let { it.id to it.begin } }
    val list = rememberLazyListState()
    val strip = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    val visible by remember(starts) {
        derivedStateOf { starts.entries.lastOrNull { it.value <= list.firstVisibleItemIndex }?.key }
    }
    val selected = picked ?: visible ?: anchor
    // Beim Blättern in der Liste läuft die Tagesleiste mit
    LaunchedEffect(selected) {
        val at = ChronoUnit.DAYS.between(anchor, selected).toInt()
        if (at < 0) return@LaunchedEffect
        // Beim wilden Blättern erst nachziehen, wenn die Liste kurz ruht, und dann gemächlich
        delay(180)
        val first = (at - 3).coerceAtLeast(0)
        // Weit entfernte Tage zuerst in die Nähe holen, damit nicht alles vorbeirast
        if (kotlin.math.abs(strip.firstVisibleItemIndex - first) > 7) {
            strip.scrollToItem(if (first > strip.firstVisibleItemIndex) (first - 4).coerceAtLeast(0) else first + 4)
        }
        val width = strip.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return@LaunchedEffect
        val step = width + strip.layoutInfo.mainAxisItemSpacing
        val distance = (first - strip.firstVisibleItemIndex) * step - strip.firstVisibleItemScrollOffset
        strip.animateScrollBy(distance.toFloat(), tween(500, easing = FastOutSlowInEasing))
    }
    var hidden by remember { mutableStateOf(false) }
    // Wird die Tagesleiste selbst gewischt, zeigt der Kopf den Monat, der gerade zu sehen ist
    var stripDriven by remember { mutableStateOf(false) }
    val dragged by strip.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) stripDriven = true }
    val middle by remember {
        derivedStateOf { strip.layoutInfo.visibleItemsInfo.let { it.getOrNull(it.size / 2)?.index ?: 0 } }
    }
    val shownDay = if (stripDriven) anchor.plusDays(middle.toLong()) else selected
    val scroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 4f) hidden = false
                // Wer selbst blättert, bestimmt wieder den Tag
                if (source == NestedScrollSource.UserInput) {
                    picked = null
                    stripDriven = false
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Nur ausblenden, wenn die Liste wirklich rollt; kurze Listen behalten den Umschalter
                if (consumed.y < -4f) hidden = true
                return Offset.Zero
            }
        }
    }
    val fabBottom by animateDpAsState(if (hidden) 20.dp else 80.dp, label = "fab")

    fun jump(day: LocalDate) {
        val next = if (day == today) NOT_PICKED else day.toEpochDay()
        // Nur leeren, wenn wirklich neu geladen wird; sonst bliebe die Liste eine Minute lang leer
        if (next != from) events = null
        from = next
        stripDriven = false
        picked = day
        choosing = false
        scope.launch { list.scrollToItem(0) }
        // Auch die Tagesleiste springt zurück, selbst wenn sich die Auswahl nicht ändert
        if (next != NOT_PICKED || day == today) scope.launch { strip.animateScrollToItem(0) }
    }
    BackHandler(choosing) { choosing = false }

    BoxWithConstraints(Modifier.fillMaxSize().drawBehind {
        // Derselbe grüne Verlauf wie im Posteingang
        val end = 220.dp.toPx()
        drawRect(Brush.verticalGradient(0f to HeaderTop, 0.6f to HeaderEnd, 1f to Color.Transparent, endY = end), size = Size(size.width, end))
    }) {
        // Im geteilten Bildschirm ist kein Platz für Auswahl und Liste zugleich
        val cramped = maxHeight < 620.dp
        Column(Modifier.fillMaxSize()) {
            Header("Kalender", { model.home() }) {
                if (shownDay != today) Text(
                    "Heute", Modifier.clip(CircleShape).clickable { jump(today) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    color = Green, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                )
                // Zeigt den Monat und öffnet die Datumswahl
                Row(
                    Modifier.padding(end = 10.dp).clip(CircleShape).background(GreenDark).border(1.dp, Green.copy(alpha = 0.45f), CircleShape)
                        .clickable(onClickLabel = "Datum wählen") {
                            if (!choosing) page = YearMonth.from(shownDay)
                            choosing = !choosing
                        }
                        .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Der Monatsname blendet weich um, statt zu springen
                    AnimatedContent(
                        shownDay.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.GERMANY)),
                        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) },
                        label = "monat",
                    ) { Text(it, color = Green, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    val turned by animateFloatAsState(if (choosing) 180f else 0f, label = "auf")
                    Icon(Icons.Outlined.ExpandMore, null, Modifier.size(20.dp).rotate(turned), tint = Green)
                }
            }
            if (!allowed) {
                Column(Modifier.weight(1f).padding(16.dp)) {
                    Text("Damit deine Termine (Samsung, Google, Exchange …) hier erscheinen, braucht die App Lesezugriff auf den Kalender.")
                    Button({ permission.launch(Manifest.permission.READ_CALENDAR) }) { Text("Kalender erlauben") }
                }
            } else {
                AnimatedVisibility(choosing, enter = expandVertically(tween(240)) + fadeIn(), exit = shrinkVertically(tween(200)) + fadeOut()) {
                    Box(if (cramped) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
                        DatePanel(selected, today, page, { page = it }, ::jump)
                    }
                }
                if (!choosing) LazyRow(
                    state = strip,
                    // Rastet auf ganzen Tagen ein
                    flingBehavior = rememberSnapFlingBehavior(strip),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(SPAN) { offset ->
                        val day = anchor.plusDays(offset.toLong())
                        DayChip(day, day == selected, day == today, days[day].orEmpty()) {
                            picked = day
                            stripDriven = false
                            // Ohne Termine an dem Tag zum nächsten, der welche hat
                            val to = starts.entries.firstOrNull { it.key >= day }?.value
                            if (to != null) scope.launch { list.animateScrollToItem(to) }
                        }
                    }
                }
                if (!choosing || !cramped) LazyColumn(
                    Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp).nestedScroll(scroll),
                    state = list,
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 150.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    days.forEach { (day, entries) ->
                        item(key = "tag-$day") { DayTitle(day, today) }
                        if (entries.isEmpty()) item(key = "leer-$day") {
                            Text("Nichts geplant", Modifier.padding(start = 6.dp, bottom = 4.dp), color = Grey, fontSize = 13.sp)
                        }
                        items(entries, key = { "${it.id}-${it.begin}" }) { e ->
                            EventCard(model, e, if (next == e.id to e.begin) Agenda.soon(e.begin, e.end, now) else null)
                        }
                    }
                    if (events?.isEmpty() == true) item { Text("Keine Termine im Jahr danach.", Modifier.padding(12.dp), color = Grey) }
                }
            }
        }
        AnimatedVisibility(
            !hidden,
            Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(240)) { it } + fadeIn(tween(240)),
            exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(180)),
        ) {
            Box(Modifier.background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Black))) { BottomBar(model, true) }
        }
        if (allowed && !(choosing && cramped)) FloatingActionButton(
            { runCatching { Calendars.add(context, "") }.onFailure { model.fail("Keine Kalender-App gefunden") } },
            Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = fabBottom),
            containerColor = Green, contentColor = Black,
        ) { Icon(Icons.Outlined.Add, "Neuer Termin") }
    }
}

@Composable
private fun DayChip(day: LocalDate, selected: Boolean, today: Boolean, events: List<Event>, click: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.width(48.dp).clip(shape).background(if (selected) GreenDark else Panel)
            .border(1.dp, if (selected || today) Green.copy(alpha = 0.6f) else Line, shape)
            .clickable(onClick = click).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Am Monatsersten steht der neue Monat statt des Wochentags
        if (day.dayOfMonth == 1) Text(
            day.month.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, Locale.GERMANY).take(3),
            color = Green, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1,
        ) else Text(day.format(DateTimeFormatter.ofPattern("EE", Locale.GERMANY)).take(2), color = if (selected) Green else Grey, fontSize = 11.sp)
        Text("${day.dayOfMonth}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (selected || today) Green else White)
        // Bis zu drei Punkte in den Kalenderfarben
        Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
            events.take(3).forEach { Box(Modifier.size(5.dp).background(colorOf(it), CircleShape)) }
        }
    }
}

@Composable
private fun DayTitle(day: LocalDate, today: LocalDate) {
    val name = when (day) {
        today -> "Heute"
        today.plusDays(1) -> "Morgen"
        else -> day.format(DateTimeFormatter.ofPattern("EEEE", Locale.GERMANY))
    }
    Row(Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (day == today) Green else White)
        Text("  " + day.format(DateTimeFormatter.ofPattern("d. MMMM", Locale.GERMANY)), color = Grey, fontSize = 13.sp)
    }
}

internal fun colorOf(e: Event): Color = if (e.color == 0) Green else Color(e.color or 0xFF000000.toInt())

@Composable
private fun EventCard(model: AppModel, e: Event, soon: String?) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).panel(18)
            .clickable { runCatching { Calendars.open(context, e.id) }.onFailure { model.fail("Keine Kalender-App gefunden") } }
            .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(52.dp)) {
            if (e.allDay) Text("ganz-\ntägig", color = Grey, fontSize = 12.sp, lineHeight = 15.sp)
            else {
                Text(DateFormat.format("HH:mm", e.begin).toString(), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(DateFormat.format("HH:mm", e.end).toString(), color = Grey, fontSize = 12.sp)
            }
        }
        Box(Modifier.padding(end = 12.dp).width(4.dp).fillMaxHeight().background(colorOf(e), CircleShape))
        Column(Modifier.weight(1f)) {
            Text(e.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (e.location.isNotBlank()) Text(e.location, color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (soon != null) Text(soon, color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (e.calendar.isNotBlank()) Text(e.calendar, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // Terminorte, die keine Links sind (Videokonferenzen), bekommen eine Route
        if (e.location.isNotBlank() && "://" !in e.location) IconButton({
            runCatching { showRoute(context, e.location) }.onFailure { model.fail("Keine Karten-App gefunden") }
        }) { Icon(Icons.Outlined.Directions, "Route", tint = Green) }
    }
}
