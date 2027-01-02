package de.nico.mail.maillist.ui

<<<<<<< HEAD:app/src/main/java/de/nico/mail/maillist/ui/MailRow.kt
import de.nico.mail.core.designsystem.Avatar
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.HeaderEnd
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.core.designsystem.Red
import de.nico.mail.core.designsystem.RedDark
import de.nico.mail.core.designsystem.Shield
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.senderName
import de.nico.mail.core.designsystem.tint
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
=======
import de.nico.mail.ui.tint
import androidx.compose.runtime.snapshots.Snapshot
>>>>>>> main:app/src/main/java/de/nico/mail/ui/components/MailRow.kt
import androidx.compose.ui.unit.Dp
import de.nico.mail.core.domain.Letters
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.delay
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import de.nico.mail.App
import de.nico.mail.AppModel
import de.nico.mail.core.domain.Risk
import de.nico.mail.core.domain.SortMode
import de.nico.mail.core.domain.When
import de.nico.mail.core.domain.formatSize
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.SwipeAction
import de.nico.mail.core.storage.openAttachment

private fun icon(action: SwipeAction) = when (action) {
    SwipeAction.READ -> Icons.Outlined.MarkEmailRead
    SwipeAction.TRASH -> Icons.Outlined.Delete
    SwipeAction.ARCHIVE -> Icons.Outlined.Archive
    SwipeAction.FOLDER -> Icons.Outlined.FolderIcon
}

/**
 * Wischen mit Federung: rastet ab einem Drittel der Breite (mit Vibration) ein. Nur eine klar
 * waagerechte Bewegung zählt, und nie während die Liste gerade läuft.
 */
@Composable
private fun Swipeable(
    model: AppModel, mail: Mail, enabled: Boolean, scrolling: () -> Boolean, modifier: Modifier, content: @Composable () -> Unit,
) {
    val offset = remember { Animatable(0f) }
    // Höhe beim Verschwinden: die Zeile klappt selbst zu, dadurch springt nichts
    val height = remember { Animatable(1f) }
    var width by remember { mutableIntStateOf(1) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val latest by rememberUpdatedState(mail)
    val settings by rememberUpdatedState(model.settings)
    val busy by rememberUpdatedState(scrolling)
    val right by remember { derivedStateOf { offset.value > 0 } }
    val armed by remember { derivedStateOf { abs(offset.value) > width * 0.32f } }
    val visible by remember { derivedStateOf { offset.value != 0f } }

    suspend fun release(velocity: Float) {
        val fling = abs(velocity) > 2500f && velocity * offset.value > 0 && abs(offset.value) > width * 0.15f
        if (!armed && !fling) {
            offset.animateTo(0f, spring(dampingRatio = 0.75f), velocity)
            return
        }
        val action = if (offset.value > 0) settings.swipeRight else settings.swipeLeft
        val leaves = action == SwipeAction.TRASH || action == SwipeAction.ARCHIVE
        if (leaves) {
            offset.animateTo(if (offset.value > 0) width.toFloat() else -width.toFloat(), tween(160), velocity)
            height.animateTo(0f, tween(180))
        }
        model.swipe(latest, action)
        // Bleibt die Mail (gelesen, Ordner), federt die Zeile zurück
        if (!leaves) offset.animateTo(0f, spring(dampingRatio = 0.75f))
    }

    Box(
        modifier
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, (placeable.height * height.value).roundToInt()) { placeable.place(0, 0) }
            }
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Wer eine laufende Liste anhält, will nicht wischen
                    if (busy()) return@awaitEachGesture
                    val tracker = VelocityTracker()
                    var total = Offset.Zero
                    var dragging = false
                    var buzzed = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (dragging) change.consume()
                            break
                        }
                        val delta = change.positionChange()
                        if (!dragging) {
                            if (change.isConsumed) break
                            total += delta
                            if (abs(total.y) > viewConfiguration.touchSlop) break
                            dragging = abs(total.x) > viewConfiguration.touchSlop * 1.8f && abs(total.x) > 2.5f * abs(total.y)
                        }
                        if (dragging) {
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val next = offset.value + delta.x
                            scope.launch { offset.snapTo(next) }
                            val now = abs(next) > width * 0.32f
                            if (now && !buzzed) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            buzzed = now
                        }
                    }
                    if (dragging) {
                        val velocity = tracker.calculateVelocity().x
                        scope.launch { release(velocity) }
                    }
                }
            },
    ) {
        if (visible) {
            val action = if (right) settings.swipeRight else settings.swipeLeft
            val trash = action == SwipeAction.TRASH
            val color by animateColorAsState(
                if (trash) { if (armed) Red else RedDark } else { if (armed) Green else GreenDark }, label = "color",
            )
            val scale by animateFloatAsState(if (armed) 1.25f else 1f, spring(dampingRatio = 0.5f), label = "scale")
            Box(
                Modifier.matchParentSize().padding(horizontal = 14.dp, vertical = 2.7.dp)
                    .drawBehind {
                        // Die Farbe läuft bis zur Kante der weggezogenen Karte weich aus
                        val shown = abs(offset.value).coerceAtLeast(1f)
                        val from = if (right) 0f else size.width
                        val to = if (right) shown else size.width - shown
                        drawRoundRect(
                            Brush.horizontalGradient(0f to color, 0.45f to color, 0.98f to color.copy(alpha = 0f), startX = from, endX = to),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(20.dp.toPx()),
                        )
                    }
                    .padding(horizontal = 22.dp),
                contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd,
            ) { Icon(icon(action), action.label, Modifier.scale(scale), tint = if (armed) Black else White) }
        }
        Box(Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MailRow(
    model: AppModel, mail: Mail, swipeable: Boolean, modifier: Modifier = Modifier, scrolling: () -> Boolean = { false },
) {
    val selecting = model.selected.isNotEmpty()
    val selected = mail.key in model.selected
    val haptics = LocalHapticFeedback.current
    val background by animateColorAsState(if (selected) GreenDark else Panel, label = "selection")
    val time = remember(mail.date) { When.short(mail.date, System.currentTimeMillis()) }
    val context = LocalContext.current
    val verdict = model.verdict(mail)
    fun toggle() {
        model.selected = if (mail.key in model.selected) model.selected - mail.key else model.selected + mail.key
    }
    Swipeable(model, mail, swipeable && !selecting, scrolling, modifier) {
        val shape = RoundedCornerShape(20.dp)
        // Ungelesene bekommen einen sanften grünen Schimmer
        val fill = Brush.horizontalGradient(listOf(if (mail.unread && !selected) tint(0.17f) else background, background))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.7.dp)
                .clip(shape).background(fill)
                .border(1.dp, if (selected) Green else if (mail.unread) tint(0.36f) else Line, shape)
                // Langes Drücken übernimmt die Liste (damit man weiterziehen kann)
                .clickable { if (model.selected.isNotEmpty()) toggle() else model.open(mail) }
                .padding(horizontal = 14.dp, vertical = 13.dp),
        ) {
            Box {
                Avatar(
                    mail.from, mail.fromAddress, model.settings.logos && verdict.risk == Risk.NONE, 42, contact = verdict.risk == Risk.NONE,
                )
                // Auswahl: Logo bleibt, bekommt Ring und kleines Zeichen
                androidx.compose.animation.AnimatedVisibility(selected, Modifier.matchParentSize(), scaleIn() + fadeIn(), scaleOut() + fadeOut()) {
                    Box(Modifier.border(2.dp, Green, CircleShape)) {
                        Box(
                            Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(Green).border(2.dp, GreenDark, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Check, "Ausgewählt", Modifier.size(12.dp), tint = Black) }
                    }
                }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                val weight = if (mail.unread) FontWeight.Bold else FontWeight.Normal
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Shield(verdict.risk, Modifier.padding(end = 4.dp).size(16.dp), trusted = model.trustedSender(mail))
                    Text(senderName(mail.from, mail.fromAddress), Modifier.weight(1f), fontWeight = weight, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (mail.unread && model.settings.unreadDot) Box(Modifier.padding(start = 8.dp).size(8.dp).clip(CircleShape).background(Green))
                    val meta = if (model.sort == SortMode.LARGEST && mail.size > 0) "${formatSize(mail.size)} · $time" else time
                    Text(meta, Modifier.padding(start = 6.dp), color = if (mail.unread) Green else Grey, fontSize = 12.sp, maxLines = 1)
                }
                Text(mail.subject, color = if (mail.unread) White else Color(0xFFBDBDBD), fontSize = 14.sp, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (mail.preview.isNotEmpty()) Text(mail.preview, color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (mail.hasAttachment) AttachmentPills(mail.attachments) { name ->
                    if (model.selected.isNotEmpty()) toggle()
                    else model.attachment(mail, name) { a, bytes ->
                        runCatching { openAttachment(context, a, bytes) }.onFailure { model.fail("Keine App zum Öffnen gefunden") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentPills(names: List<String>, open: (String) -> Unit) =
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        names.take(2).forEach { name ->
            Row(
                Modifier.weight(1f, fill = false).clip(CircleShape).background(Black).border(1.dp, Line, CircleShape)
                    .clickable { open(name) }.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AttachFile, null, Modifier.size(13.dp), tint = Green)
                Text(name, Modifier.padding(start = 4.dp), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (names.size > 2) Text("+${names.size - 2}", color = Grey, fontSize = 12.sp)
    }

/**
 * Sobald gescrollt ist, lösen sich die Karten oben in Grün auf, und das Datum der obersten Mails
 * bleibt stehen. Alle Datums-Überschriften werden hier über dem Verlauf gezeichnet (in der Liste
 * halten sie nur den Platz frei). Alles hängt stufenlos an der Scrollposition: Die nächste
 * Überschrift schiebt die stehende hinaus, während diese verblasst. Gelesen wird erst beim
 * Zeichnen, dadurch hinkt nichts hinterher und nichts wird neu zusammengesetzt.
 */
@Composable
private fun Modifier.dateFade(state: LazyListState, labels: Map<String, String>, grouped: Boolean): Modifier {
    val measurer = rememberTextMeasurer()
    val style = LocalTextStyle.current.merge(TextStyle(color = Grey, fontSize = 13.sp, fontWeight = FontWeight.Bold))
    return clipToBounds().drawWithContent {
        drawContent()
        val height = 56.dp.toPx()
        // Der Verlauf wächst mit den ersten Pixeln, statt umzuschalten
        val strength = if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / 40.dp.toPx()).coerceIn(0f, 1f)
        if (strength > 0f) {
            drawRect(
                Brush.verticalGradient(0f to HeaderEnd, 0.6f to HeaderEnd.copy(alpha = 0.9f), 1f to HeaderEnd.copy(alpha = 0f), endY = height),
                size = androidx.compose.ui.geometry.Size(size.width, height), alpha = strength,
            )
        }
        if (!grouped) return@drawWithContent
        val items = state.layoutInfo.visibleItemsInfo
        val headings = items.filter { (it.key as? String)?.startsWith("group-") == true }
        val rest = 12.dp.toPx()
        fun label(text: String, y: Float, alpha: Float) =
            drawText(measurer.measure(text, style), topLeft = Offset(24.dp.toPx(), y), alpha = alpha)
        headings.filter { it.offset > 0 }.forEach { label((it.key as String).removePrefix("group-").substringBefore('\u0000'), it.offset + rest, 1f) }
        // Stehendes Datum: die zuletzt oben angekommene Überschrift, sonst die der obersten Mail
        val arrived = headings.lastOrNull { it.offset <= 0 }
        val pinned = if (arrived != null) (arrived.key as String).removePrefix("group-").substringBefore('\u0000')
            else labels[items.firstOrNull { it.offset + it.size > 0 }?.key]
        if (pinned != null) {
            val next = headings.firstOrNull { it.offset > 0 }
            val room = next?.let { (it.offset / (it.size.toFloat())).coerceIn(0f, 1f) } ?: 1f
            val push = next?.let { (it.offset - it.size).coerceAtMost(0).toFloat() } ?: 0f
            label(pinned, rest + push, room)
        }
    }
}

/** Platzhalter in der Liste; sichtbar gezeichnet wird das Datum in [dateFade]. */
@Composable
private fun GroupHeading(label: String, drawn: Boolean) = Text(
    label,
    Modifier.fillMaxWidth().padding(start = 24.dp, top = 12.dp, bottom = 10.dp),
    color = if (drawn) Color.Transparent else Grey, fontSize = 13.sp, fontWeight = FontWeight.Bold,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MailList(
    model: AppModel, mails: List<Mail>, swipeable: Boolean = true,
    onEnd: (() -> Unit)? = null, loading: Boolean = false, header: (@Composable () -> Unit)? = null,
    /** Ein Ordner holt gerade Älteres. */
    older: Boolean = false,
    /** Zählt hoch, wenn die Liste nach ganz oben soll. */
    top: Int = 0,
    /** Bis zum ersten eigenen Scrollen oben bleiben; ein neuer Wert beginnt von vorn. */
    pin: String? = null,
    /** Karten lösen sich oben weich auf, statt an einer Kante abzuschneiden. */
    topFade: Boolean = false,
    /** Platz, den die Laufleiste unten frei lässt. */
    barBelow: () -> Dp = { 16.dp },
    /** Meldet die unterste sichtbare Mail, damit sie beim Nachladen in der Liste bleibt. */
    onSeen: ((String) -> Unit)? = null,
    /** Meldet, ob die Liste von ganz oben weggerollt ist. */
    collapsed: ((Boolean) -> Unit)? = null,
    /** Trennzeile vor der Mail mit diesem Platz (oder ganz am Ende), etwa für „Ähnliche Treffer“. */
    divider: Pair<Int, @Composable () -> Unit>? = null,
) {
    val state = rememberLazyListState()
    if (onSeen != null) {
        val tell by rememberUpdatedState(onSeen)
        LaunchedEffect(state) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull { it.contentType == "mail" }?.key as? String }
                .collect { it?.let(tell) }
        }
    }
    if (collapsed != null) {
        val report by rememberUpdatedState(collapsed)
        val limit = with(LocalDensity.current) { 24.dp.roundToPx() }
        LaunchedEffect(state) {
            // Der Abstand dazwischen verhindert Hin- und Herspringen bei kurzen Listen
            snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (index, offset) ->
                if (index == 0 && offset == 0) report(false) else if (index > 0 || offset > limit) report(true)
            }
        }
    }
    var lastTop by rememberSaveable { mutableIntStateOf(top) }
    LaunchedEffect(top) {
        if (top != lastTop) {
            lastTop = top
            state.animateScrollToItem(0)
        }
    }
    if (pin != null) {
        var pinned by rememberSaveable { mutableStateOf("") }
        var touched by rememberSaveable { mutableStateOf(false) }
        val dragged by state.interactionSource.collectIsDraggedAsState()
        if (dragged) touched = true
        SideEffect {
            if (pinned != pin) {
                pinned = pin
                touched = false
            }
            // Sonst hielte sich die Liste an "Suche läuft" fest und spränge ans Ende
            if (!touched) state.requestScrollToItem(0)
        }
    }
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(mails)
    var edge by remember { mutableFloatStateOf(0f) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var anchor by remember { mutableStateOf<String?>(null) }
    var before by remember { mutableStateOf(setOf<String>()) }
    var pressed by remember { mutableFloatStateOf(0f) }
    var moved by remember { mutableStateOf(false) }

    // Die Auswahlleiste ist höher als der Kopf und macht die Liste kürzer. Noch im selben Durchgang
    // rollt die Liste um dieses Stück mit: die Mails bleiben stehen, ohne zu springen.
    val selecting = model.selected.isNotEmpty()
    val kept = remember { Kept() }
    val hold = Modifier.layout { measurable, constraints ->
        val height = constraints.maxHeight
        if (selecting != kept.selecting) {
            val delta = kept.height - height
            if (kept.height > 0 && delta != 0) Snapshot.withoutReadObservation {
                state.requestScrollToItem(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset + delta)
            }
            kept.selecting = selecting
        }
        kept.height = height
        val placed = measurable.measure(constraints)
        layout(placed.width, placed.height) { placed.place(0, 0) }
    }

    fun keyAt(y: Float) = state.layoutInfo.visibleItemsInfo
        .firstOrNull { y >= it.offset && y < it.offset + it.size }?.key as? String

    /** Alles vom ersten bis zum Element unter dem Finger auswählen. */
    fun extend() {
        val start = current.indexOfFirst { it.key == anchor }
        val end = keyAt(finger.y)?.let { key -> current.indexOfFirst { it.key == key } } ?: -1
        if (start < 0 || end < 0) return
        val range = current.subList(minOf(start, end), maxOf(start, end) + 1).map { it.key }
        model.selected = before + range
    }

    // Am oberen oder unteren Rand weiterrollen
    LaunchedEffect(edge != 0f) {
        while (edge != 0f) {
            state.scrollBy(edge)
            extend()
            delay(16)
        }
    }
    if (onEnd != null) {
        val nearEnd by remember {
            derivedStateOf {
                val info = state.layoutInfo
                (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 30
            }
        }
        // Erneut prüfen, sobald ein Nachladen fertig ist: ein Filter kann alles Neue verschlucken
        LaunchedEffect(nearEnd, model.loadingOlder, model.busy, loading, older) {
            if (nearEnd) onEnd()
        }
    }
    val drag = Modifier.pointerInput(Unit) {
        val border = 80.dp.toPx()
        // Ein ruhig gehaltener Finger zittert: erst eine deutliche Bewegung wählt mehr aus
        val slop = 16.dp.toPx()
        detectDragGesturesAfterLongPress(
            onDragStart = { position ->
                val key = keyAt(position.y)
                if (current.any { it.key == key }) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    anchor = key
                    finger = position
                    pressed = size.height - position.y
                    moved = false
                    before = model.selected
                    model.selected = if (key!! in before && before.isNotEmpty()) before - key else before + key
                }
            },
            onDrag = { change, _ ->
                if (anchor != null) {
                    finger = change.position
                    if (kotlin.math.abs(size.height - finger.y - pressed) > slop) moved = true
                    if (!moved) return@detectDragGesturesAfterLongPress
                    val y = finger.y
                    edge = when {
                        y < border -> -(border - y) / 4
                        y > size.height - border -> (y - (size.height - border)) / 4
                        else -> 0f
                    }
                    extend()
                }
            },
            onDragEnd = { anchor = null; edge = 0f },
            onDragCancel = { anchor = null; edge = 0f },
        )
    }
    val indexed = model.sort == SortMode.SENDER && mails.size > 12
    val scope = rememberCoroutineScope()
    val bySender = model.sort == SortMode.SENDER
    val dated = model.sort == SortMode.NEWEST || model.sort == SortMode.OLDEST
    val now = System.currentTimeMillis()
    // Überschrift je Mail: Datum oder Anfangsbuchstabe; bei "Größte zuerst" keine
    val groups = remember(mails, model.sort) {
        mails.map { if (dated) When.group(it.date, now) else if (bySender) Letters.initial(it.from).toString() else "" }
    }
    Box {
    // Liegt hinter der Liste: auch in Ruhe keine Kante unter dem Kopf
    if (topFade) Box(Modifier.fillMaxWidth().height(48.dp).background(Brush.verticalGradient(listOf(HeaderEnd, Color.Transparent))))
    val labels = remember(mails, groups) { mails.indices.associate { mails[it].key to groups[it] } }
    // Die Suche nach Absender bekommt den stehenden Buchstaben auch ohne weichen Rand
    val heading = topFade || bySender
    val fade = if (heading) Modifier.dateFade(state, labels, dated || bySender) else Modifier
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().then(fade).then(hold).then(drag), state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 90.dp)) {
        // Mindesthöhe: ein leeres erstes Element bringt die Scrollposition durcheinander
        // Ohne Überschriften braucht die erste Mail selbst Abstand zu den Hinweisen
        if (header != null) item(key = "header", contentType = "header") {
            Box(Modifier.padding(bottom = if (dated || bySender) 0.dp else 10.dp).heightIn(min = 1.dp)) { header() }
        }
        var last = ""
        val seenLabels = HashMap<String, Int>()
        mails.forEachIndexed { i, mail ->
            if (divider?.first == i) {
                item(key = "divider", contentType = "divider") { divider.second() }
                // Darunter beginnen die Überschriften von vorn
                last = ""
            }
            val label = groups[i]
            if (label != last) {
                last = label
                // Der Schlüssel bleibt gleich, wenn oben Mails dazukommen; "#" kann zweimal vorkommen
                val nth = seenLabels.merge(label, 1, Int::plus)
                item(key = "group-$label\u0000$nth", contentType = "group") { GroupHeading(label, drawn = heading) }
            }
            // Nur die Mails weichen der Laufleiste aus; Ticker und Hinweise behalten die volle Breite
            item(key = mail.key, contentType = "mail") {
                Box(Modifier.padding(end = if (indexed) 34.dp else 0.dp)) {
                    MailRow(model, mail, swipeable, scrolling = { state.isScrollInProgress })
                }
            }
        }
        if (divider != null && divider.first >= mails.size) item(key = "divider", contentType = "divider") { divider.second() }
        if (mails.isEmpty() && divider == null && !model.busy && !model.loadingOlder && !loading && !model.starting) item(key = "empty") { Text("Keine Mails", Modifier.padding(24.dp), color = Grey) }
        if (loading) item(key = "searching") { Text("Suche läuft …", Modifier.padding(24.dp), color = Grey) }
        else if (onEnd != null && (older || model.loadingOlder)) item(key = "older") {
            Text("Lade ältere Mails …", Modifier.padding(24.dp), color = Grey)
        }
    }
    if (indexed) LetterBar(
        mails, Modifier.matchParentSize(),
        below = barBelow,
        // Die Leiste beginnt unter Ticker und Hinweisen, damit sie dort keine Knöpfe verdeckt
        from = { state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "header" }?.let { it.offset + it.size } ?: 0 },
        here = { state.layoutInfo.visibleItemsInfo.firstOrNull { it.contentType == "mail" && it.offset + it.size > 0 }?.let { labels[it.key]?.firstOrNull() } },
    ) { position ->
        // Vor der Mail liegen der Kopf und die Überschriften; steht sie ganz vorne, springt die Überschrift mit
        val cut = divider?.first ?: -1
        fun starts(i: Int) = i == 0 || i == cut || groups[i] != groups[i - 1]
        var headings = 0
        for (i in 0..position) if (starts(i)) headings++
        val above = if (cut in 0..position) 1 else 0
        val index = (if (header != null) 1 else 0) + above + position + headings - if (starts(position)) 1 else 0
        scope.launch { state.scrollToItem(index) }
    }
    }
}

/** Merkt sich ohne Neuzeichnen, wie hoch die Liste zuletzt war. */
private class Kept { var height = 0; var selecting = false }
