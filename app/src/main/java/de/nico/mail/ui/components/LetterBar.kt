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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.derivedStateOf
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
fun LetterBar(
    mails: List<Mail>, modifier: Modifier,
    /** Ab hier (in Pixeln) ist Platz für die Leiste. */
    from: () -> Int,
    /** Buchstabe der obersten sichtbaren Mail. */
    here: () -> Char?,
    jump: (Int) -> Unit,
) = BoxWithConstraints(modifier) {
    val names = remember(mails) { mails.map { Letters.key(it.from) } }
    val firsts = remember(names) { Letters.at(names, "") }
    var pick by remember { mutableStateOf<Pick?>(null) }
    var barHeight by remember { mutableStateOf(1) }
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(firsts to names)
    val go by rememberUpdatedState(jump)
    val density = LocalDensity.current
    val area = with(density) { maxHeight.toPx() }
    val row = with(density) { 26.dp.toPx() }
    // Nie höher als der weiche Verlauf am oberen Rand und nie tiefer als Ticker samt Hinweisen
    val lowest = with(density) { 100.dp.roundToPx() }
    val highest = with(density) { 200.dp.roundToPx() }
    val start = remember { derivedStateOf { from().coerceIn(lowest, highest) } }
    // Während des Ziehens bleibt die Leiste stehen, auch wenn der Kopf dabei wegrollt
    var held by remember { mutableStateOf<Int?>(null) }
    val gap = with(density) { 6.dp.toPx() }
    // Wird erst beim Platzieren gelesen: beim Scrollen wandert die Leiste nur, nichts wird neu aufgebaut
    fun barTop() = (held ?: start.value) + gap
    var finger by remember { mutableStateOf(0f) }
    val shown by remember { derivedStateOf { here() } }
    // Feste Höhe je Buchstabe, unten bleibt Platz für den Schreiben-Knopf
    val letterHeight = minOf(19.dp, (maxHeight - 284.dp).coerceAtLeast(200.dp) / firsts.size.coerceAtLeast(1))

    fun choose(next: Pick) {
        val old = pick
        pick = next
        if (old?.first == next.first && old.second == next.second) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val position = Letters.find(current.second, next.first, next.second)
        if (position >= 0) go(position)
    }

    Column(
        // Breit und mit Abstand zum Rand, damit die Zurück-Geste des Handys nicht dazwischenfunkt
        Modifier.align(Alignment.TopEnd).offset { IntOffset(0, barTop().roundToInt()) }.padding(end = 12.dp).width(28.dp)
            .systemGestureExclusion()
            .clip(CircleShape).background(Panel.copy(alpha = 0.85f))
            .onSizeChanged { barHeight = it.height.coerceAtLeast(1) }
            .pointerInput(Unit) {
                val left = 36.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    held = start.value
                    var change = down
                    while (change.pressed) {
                        val letters = current.first
                        val x = change.position.x
                        val y = change.position.y
                        finger = y
                        val old = pick
                        if (x > -left || old == null) {
                            val i = (y / barHeight * letters.size).toInt().coerceIn(0, letters.size - 1)
                            letters.getOrNull(i)?.let { choose(Pick(it, null, 0f)) }
                        } else {
                            val seconds = Letters.at(current.second, old.first.toString())
                            // Die zweite Spalte erscheint auf Höhe des Fingers und bleibt dann stehen
                            val columnTop = if (old.second != null) old.secondTop
                            else (barTop() + y - seconds.size * row / 2).coerceIn(0f, maxOf(0f, area - seconds.size * row))
                            val i = ((barTop() + y - columnTop) / row).toInt().coerceIn(0, maxOf(0, seconds.size - 1))
                            seconds.getOrNull(i)?.let { choose(Pick(old.first, it, columnTop)) }
                        }
                        change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                    }
                    pick = null
                    held = null
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        firsts.forEach { letter ->
            val active = if (pick != null) pick?.first == letter else shown == letter
            Box(
                Modifier.height(letterHeight).width(22.dp).clip(CircleShape).background(if (active) GreenDark else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    letter.toString(), fontSize = 12.sp, lineHeight = 13.sp,
                    color = if (active) Green else Grey, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                )
            }
        }
    }

    pick?.let { p ->
        Box(
            Modifier.align(Alignment.TopEnd)
                .offset { IntOffset(-112.dp.toPx().roundToInt(), (barTop() + finger - 100.dp.toPx()).coerceAtLeast(0f).roundToInt()) }
                .size(84.dp).clip(CircleShape).background(GreenDark).border(2.dp, Green, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("${p.first}${p.second?.toString()?.lowercase() ?: ""}", fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Green)
        }
        if (p.second != null) {
            val seconds = Letters.at(names, p.first.toString())
            Column(
                Modifier.align(Alignment.TopEnd).offset { IntOffset(-58.dp.toPx().roundToInt(), p.secondTop.roundToInt()) }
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
