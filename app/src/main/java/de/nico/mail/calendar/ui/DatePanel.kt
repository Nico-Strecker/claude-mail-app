package de.nico.mail.calendar.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.calendar.domain.Agenda
import de.nico.mail.core.model.Event
import de.nico.mail.core.data.Calendars
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.panel
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Was die Auswahl gerade zeigt. [page] blättert: ein Monat, ein Jahr oder zwölf Jahre. */
private enum class Level { DAYS, MONTHS, YEARS }

/** Datumswahl unter dem Kopf: Tage eines Monats, über die Überschrift auch Monate und Jahre. */
@Composable
fun DatePanel(selected: LocalDate, today: LocalDate, month: YearMonth, turn: (YearMonth) -> Unit, pick: (LocalDate) -> Unit) {
    var level by remember { mutableStateOf(Level.DAYS) }
    var direction by remember { mutableStateOf(1) }
    fun step(by: Int) {
        direction = by
        turn(
            when (level) {
                Level.DAYS -> month.plusMonths(by.toLong())
                Level.MONTHS -> month.plusYears(by.toLong())
                Level.YEARS -> month.plusYears(12L * by)
            },
        )
    }
    val firstYear = month.year - Math.floorMod(month.year, 12)
    Column(
        Modifier.padding(horizontal = 14.dp).fillMaxWidth().panel(20).animateContentSize().padding(horizontal = 6.dp, vertical = 4.dp)
            // Wischen blättert wie die Pfeile
            .pointerInput(level, month) {
                var moved = 0f
                detectHorizontalDragGestures(
                    onDragStart = { moved = 0f },
                    onDragEnd = { if (moved < -60f) step(1) else if (moved > 60f) step(-1) },
                ) { change, amount -> moved += amount; change.consume() }
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ step(-1) }) { Icon(Icons.Outlined.ChevronLeft, "Zurückblättern", tint = Green) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val title = when (level) {
                    Level.DAYS -> month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.GERMANY))
                    Level.MONTHS -> "${month.year}"
                    Level.YEARS -> "$firstYear – ${firstYear + 11}"
                }
                Text(
                    title,
                    Modifier.clip(CircleShape).clickable(enabled = level != Level.YEARS) { level = Level.entries[level.ordinal + 1] }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    fontWeight = FontWeight.Bold, fontSize = 16.sp,
                )
            }
            IconButton({ step(1) }) { Icon(Icons.Outlined.ChevronRight, "Weiterblättern", tint = Green) }
        }
        AnimatedContent(
            level to month,
            transitionSpec = {
                if (initialState.first != targetState.first) fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                else (slideInHorizontally(tween(220)) { direction * it / 3 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220)) { -direction * it / 3 } + fadeOut(tween(120)))
            },
            label = "datum",
        ) { (shownLevel, shown) ->
            when (shownLevel) {
                Level.DAYS -> Days(shown, selected, today, pick)
                Level.MONTHS -> Grid((1..12).toList(), { java.time.Month.of(it).getDisplayName(TextStyle.SHORT_STANDALONE, Locale.GERMANY) },
                    { it == shown.monthValue }, { it == today.monthValue && shown.year == today.year }) {
                    turn(shown.withMonth(it))
                    level = Level.DAYS
                }
                Level.YEARS -> {
                    val from = shown.year - Math.floorMod(shown.year, 12)
                    Grid((from..from + 11).toList(), { "$it" }, { it == shown.year }, { it == today.year }) {
                        turn(shown.withYear(it))
                        level = Level.MONTHS
                    }
                }
            }
        }
    }
}

@Composable
private fun Days(month: YearMonth, selected: LocalDate, today: LocalDate, pick: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val start = month.atDay(1).minusDays(month.atDay(1).dayOfWeek.value - 1L)
    val weeks = (month.atDay(1).dayOfWeek.value - 1 + month.lengthOfMonth() + 6) / 7
    var marks by remember(month) { mutableStateOf(mapOf<LocalDate, List<Event>>()) }
    LaunchedEffect(month) {
        marks = withContext(Dispatchers.IO) {
            runCatching {
                val zone = ZoneId.systemDefault()
                val from = start.atStartOfDay(zone).toInstant().toEpochMilli()
                val to = start.plusDays(weeks * 7L).atStartOfDay(zone).toInstant().toEpochMilli()
                Calendars.range(context, from, to, 500).groupBy { Agenda.day(it.begin, it.allDay, start, zone) }
            }.getOrDefault(emptyMap())
        }
    }
    Column {
        Row(Modifier.fillMaxWidth()) {
            listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it, color = Grey, fontSize = 11.sp) }
            }
        }
        repeat(weeks) { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val day = start.plusDays(week * 7L + column)
                    Column(
                        Modifier.weight(1f).height(42.dp).clickable { pick(day) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            Modifier.size(30.dp).background(if (day == selected) Green else Color.Transparent, CircleShape)
                                .border(1.5.dp, if (day == today) Green else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${day.dayOfMonth}", fontSize = 14.sp,
                                fontWeight = if (day == selected || day == today) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    day == selected -> Color.Black
                                    YearMonth.from(day) != month -> Grey.copy(alpha = 0.45f)
                                    day == today -> Green
                                    else -> White
                                },
                            )
                        }
                        Row(Modifier.height(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            marks[day].orEmpty().take(3).forEach { Box(Modifier.size(4.dp).background(colorOf(it), CircleShape)) }
                        }
                    }
                }
            }
        }
    }
}

/** Zwölf Monate oder Jahre in drei Spalten. */
@Composable
private fun Grid(values: List<Int>, label: (Int) -> String, chosen: (Int) -> Boolean, now: (Int) -> Boolean, pick: (Int) -> Unit) =
    Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        values.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { value ->
                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(shape).background(if (chosen(value)) GreenDark else Color.Transparent)
                            .border(1.dp, if (now(value)) Green else Color.Transparent, shape).clickable { pick(value) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label(value), color = if (chosen(value) || now(value)) Green else White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
