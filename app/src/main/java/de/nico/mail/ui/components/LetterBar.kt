package de.nico.mail.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import de.nico.mail.email.domain.Letters
import de.nico.mail.email.domain.Mail
import de.nico.mail.ui.Green
import de.nico.mail.ui.GreenDark
import de.nico.mail.ui.Grey
import de.nico.mail.ui.Panel
import de.nico.mail.ui.White

/** Was gerade angetippt wird: erster Buchstabe, nach dem Ziehen nach links auch der zweite. */
private data class Pick(val first: Char, val second: Char?, val secondTop: Float)

/**
 * Laufleiste rechts bei Sortierung nach Absender. Hoch und runter wählt den ersten Buchstaben,
 * nach links ziehen öffnet die zweiten Buchstaben dazu.
 */
@Composable
fun LetterBar(mails: List<Mail>, modifier: Modifier, jump: (Int) -> Unit) = BoxWithConstraints(modifier) {
    val names = remember(mails) { mails.map { Letters.key(it.from) } }
    val firsts = remember(names) { Letters.at(names, "") }
    var pick by remember { mutableStateOf<Pick?>(null) }
    var barHeight by remember { mutableStateOf(1) }
    var barTop by remember { mutableStateOf(0f) }
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(firsts to names)
    val go by rememberUpdatedState(jump)
    val density = LocalDensity.current
    val area = with(density) { maxHeight.toPx() }
    val row = with(density) { 26.dp.toPx() }
    val letterHeight = minOf(17.dp, (maxHeight - 110.dp) / firsts.size.coerceAtLeast(1))

    fun choose(next: Pick) {
        val old = pick
        pick = next
        if (old?.first == next.first && old.second == next.second) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val position = Letters.find(current.second, next.first, next.second)
        if (position >= 0) go(position)
    }

    Column(
        Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 6.dp).width(22.dp)
            .systemGestureExclusion()
            .onSizeChanged { barHeight = it.height.coerceAtLeast(1) }
            .pointerInput(Unit) {
                barTop = 8.dp.toPx()
                val left = 36.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var change = down
                    while (change.pressed) {
                        val letters = current.first
                        val x = change.position.x
                        val y = change.position.y
                        val old = pick
                        if (x > -left || old == null) {
                            val i = (y / barHeight * letters.size).toInt().coerceIn(0, letters.size - 1)
                            letters.getOrNull(i)?.let { choose(Pick(it, null, 0f)) }
                        } else {
                            val seconds = Letters.at(current.second, old.first.toString())
                            // Die zweite Spalte erscheint auf Höhe des Fingers und bleibt dann stehen
                            val top = if (old.second != null) old.secondTop
                            else (barTop + y - seconds.size * row / 2).coerceIn(0f, maxOf(0f, area - seconds.size * row))
                            val i = ((barTop + y - top) / row).toInt().coerceIn(0, maxOf(0, seconds.size - 1))
                            seconds.getOrNull(i)?.let { choose(Pick(old.first, it, top)) }
                        }
                        change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                    }
                    pick = null
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        firsts.forEach { letter ->
            Box(Modifier.height(letterHeight), contentAlignment = Alignment.Center) {
                val active = pick?.first == letter
                Text(
                    letter.toString(), fontSize = 11.sp, lineHeight = 12.sp,
                    color = if (active) Green else Grey, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                )
            }
        }
    }

    pick?.let { p ->
        Box(Modifier.align(Alignment.Center).clip(CircleShape).background(GreenDark).padding(horizontal = 30.dp, vertical = 18.dp)) {
            Text("${p.first}${p.second?.toString()?.lowercase() ?: ""}", fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Green)
        }
        if (p.second != null) {
            val seconds = Letters.at(names, p.first.toString())
            Column(
                Modifier.align(Alignment.TopEnd).offset { IntOffset(-52.dp.toPx().roundToInt(), p.secondTop.roundToInt()) }
                    .width(38.dp).panel(14, Panel),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top,
            ) {
                seconds.forEach { letter ->
                    Box(Modifier.height(26.dp).width(38.dp).background(if (letter == p.second) GreenDark else Panel), contentAlignment = Alignment.Center) {
                        Text(letter.toString(), fontSize = 14.sp, color = if (letter == p.second) Green else White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
