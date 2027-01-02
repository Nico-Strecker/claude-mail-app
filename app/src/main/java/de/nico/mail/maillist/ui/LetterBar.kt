package de.nico.mail.maillist.ui

import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.panel
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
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
import de.nico.mail.maillist.domain.Letters
import de.nico.mail.core.model.Mail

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
    /** So viel Platz bleibt unten frei, z. B. für den Schreiben-Knopf. */
    below: () -> Dp,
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
    // Oben unter Ticker und Hinweisen; rollen die weg, dehnt sich die Leiste bis unter den weichen Verlauf aus
    val lowest = with(density) { 62.dp.roundToPx() }
    val start = remember(area) { derivedStateOf { from().coerceIn(lowest, maxOf(lowest, (area * 0.45f).roundToInt())) } }
    // Während des Ziehens bleibt die Leiste stehen
    var held by remember { mutableStateOf<Float?>(null) }
    val gap = with(density) { 16.dp.toPx() }
    // Ohne eigene Animation: die Leiste hängt direkt am Kopf der Liste, hin wie zurück ohne Nachlaufen
    fun barTop() = (held ?: start.value.toFloat()) + gap
    var finger by remember { mutableStateOf(0f) }
    // Beim Halten wächst die Pille schon mit; die Buchstaben bleiben stehen und rücken erst nach dem Loslassen nach
    val inset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    fun pillTop() = minOf(held ?: start.value.toFloat(), start.value.toFloat()) + gap
    fun extra() = held?.let { maxOf(0f, it - start.value) } ?: inset.value
    val shown by remember { derivedStateOf { here() } }

    fun choose(next: Pick) {
        val old = pick
        pick = next
        if (old?.first == next.first && old.second == next.second) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val position = Letters.find(current.second, next.first, next.second)
        if (position >= 0) go(position)
    }

    Layout(
        content = {
            firsts.forEach { letter ->
                val active = if (pick != null) pick?.first == letter else shown == letter
                Box(
                    Modifier.size(22.dp, 20.dp).clip(CircleShape).background(if (active) GreenDark else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        letter.toString(), fontSize = 12.sp, lineHeight = 13.sp,
                        color = if (active) Green else Grey, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                    )
                }
            }
        },
        // Breit und mit Abstand zum Rand, damit die Zurück-Geste des Handys nicht dazwischenfunkt
        Modifier.align(Alignment.TopEnd)
            // Höhe und Lage erst beim Vermessen bestimmen: nichts wird neu zusammengesetzt
            .layout { measurable, constraints ->
                val top = pillTop().roundToInt()
                val room = constraints.maxHeight - top - below().roundToPx()
                val height = minOf(room, firsts.size * 26.dp.roundToPx() + extra().roundToInt()).coerceAtLeast(minOf(firsts.size * 8.dp.roundToPx(), room.coerceAtLeast(60.dp.roundToPx())))
                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, height) { placeable.place(0, top) }
            }
            .padding(end = 12.dp).width(28.dp)
            .systemGestureExclusion()
            .clip(CircleShape).background(Panel.copy(alpha = 0.85f))
            .onSizeChanged { barHeight = it.height.coerceAtLeast(1) }
            .pointerInput(Unit) {
                val left = 36.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    scope.launch { inset.snapTo(0f) }
                    held = start.value.toFloat()
                    var change = down
                    while (change.pressed) {
                        val letters = current.first
                        val x = change.position.x
                        // Der obere Rand der Pille kann beim Halten nach oben wandern
                        val above = extra()
                        val y = change.position.y - above
                        finger = change.position.y
                        val old = pick
                        if (x > -left || old == null) {
                            val i = (y / (barHeight - above).coerceAtLeast(1f) * letters.size).toInt().coerceIn(0, letters.size - 1)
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
                    val rest = extra()
                    scope.launch {
                        inset.snapTo(rest)
                        held = null
                        inset.animateTo(0f, tween(260))
                    }
                }
            },
    ) { measurables, constraints ->
        val items = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val above = extra().coerceIn(0f, constraints.maxHeight.toFloat())
            val slot = (constraints.maxHeight - above) / items.size.coerceAtLeast(1)
            // Wird es eng, stehen nicht alle da; wählen lässt sich beim Ziehen trotzdem jeder
            val every = kotlin.math.ceil(13.dp.toPx() / slot).toInt().coerceAtLeast(1)
            // Auf Bruchteile von Pixeln verschoben: beim Wachsen zittern die Buchstaben nicht einzeln
            items.forEachIndexed { i, item ->
                if (i % every == 0) item.placeWithLayer((constraints.maxWidth - item.width) / 2, 0) { translationY = above + slot * i + (slot - item.height) / 2 }
            }
        }
    }

    pick?.let { p ->
        Box(
            Modifier.align(Alignment.TopEnd)
                .offset { IntOffset(-112.dp.toPx().roundToInt(), (pillTop() + finger - 100.dp.toPx()).coerceAtLeast(0f).roundToInt()) }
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
