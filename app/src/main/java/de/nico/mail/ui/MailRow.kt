package de.nico.mail.ui

import android.text.format.DateUtils
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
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
import de.nico.mail.domain.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private fun icon(action: SwipeAction) = when (action) {
    SwipeAction.READ -> Icons.Outlined.MarkEmailRead
    SwipeAction.TRASH -> Icons.Outlined.Delete
    SwipeAction.ARCHIVE -> Icons.Outlined.Archive
    SwipeAction.FOLDER -> Icons.Outlined.FolderIcon
}

/** Wischen mit Federung: rastet ab einem Drittel der Breite (mit Vibration) ein. */
@Composable
private fun Swipeable(model: AppModel, mail: Mail, enabled: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val latest by rememberUpdatedState(mail)
    val settings by rememberUpdatedState(model.settings)
    val right by remember { derivedStateOf { offset.value > 0 } }
    val armed by remember { derivedStateOf { abs(offset.value) > width * 0.32f } }
    val visible by remember { derivedStateOf { offset.value != 0f } }

    Box(modifier.onSizeChanged { width = it.width.coerceAtLeast(1) }) {
        if (visible) {
            val action = if (right) settings.swipeRight else settings.swipeLeft
            val color by animateColorAsState(if (armed) Green else GreenDark, label = "color")
            val scale by animateFloatAsState(if (armed) 1.25f else 1f, spring(dampingRatio = 0.5f), label = "scale")
            Box(
                Modifier.matchParentSize().padding(horizontal = 10.dp, vertical = 3.dp).panel(14, color).padding(horizontal = 22.dp),
                contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd,
            ) { Icon(icon(action), action.label, Modifier.scale(scale), tint = if (armed) Black else White) }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    rememberDraggableState { delta ->
                        val before = armed
                        scope.launch { offset.snapTo(offset.value + delta) }
                        if (!before && abs(offset.value + delta) > width * 0.32f) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    Orientation.Horizontal,
                    enabled = enabled,
                    onDragStopped = { velocity ->
                        val fling = abs(velocity) > 2500f && velocity * offset.value > 0
                        if (armed || fling) {
                            val action = if (offset.value > 0) settings.swipeRight else settings.swipeLeft
                            val leaves = action == SwipeAction.TRASH || action == SwipeAction.ARCHIVE
                            if (leaves) offset.animateTo(if (offset.value > 0) width.toFloat() else -width.toFloat(), initialVelocity = velocity)
                            model.swipe(latest, action)
                            // Bleibt die Mail (gelesen, Ordner), federt die Zeile zurück
                            if (!leaves) offset.animateTo(0f, spring(dampingRatio = 0.75f))
                        } else {
                            offset.animateTo(0f, spring(dampingRatio = 0.75f), velocity)
                        }
                    },
                ),
        ) { content() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MailRow(model: AppModel, mail: Mail, swipeable: Boolean, modifier: Modifier = Modifier) {
    val selecting = model.selected.isNotEmpty()
    val selected = mail.key in model.selected
    val haptics = LocalHapticFeedback.current
    val background by animateColorAsState(if (selected) GreenDark else Panel, label = "selection")
    val time = remember(mail.date) { DateUtils.getRelativeTimeSpanString(mail.date).toString() }
    fun toggle() {
        model.selected = if (mail.key in model.selected) model.selected - mail.key else model.selected + mail.key
    }
    Swipeable(model, mail, swipeable && !selecting, modifier) {
        Row(
            Modifier.fillMaxWidth().background(Black).padding(horizontal = 10.dp, vertical = 3.dp)
                .panel(14, background)
                .combinedClickable(
                    onClick = { if (model.selected.isNotEmpty()) toggle() else model.open(mail) },
                    onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); toggle() },
                ).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) { Text("✓", color = Black) }
            } else Avatar(mail.from, mail.fromAddress, model.settings.logos)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                val weight = if (mail.unread) FontWeight.Bold else FontWeight.Normal
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(mail.from, Modifier.weight(1f), fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (mail.hasAttachment) Icon(Icons.Outlined.AttachFile, "Mit Anhang", Modifier.size(14.dp), tint = Grey)
                    Text(time, Modifier.padding(start = 6.dp), color = if (mail.unread) Green else Grey, fontSize = 12.sp, maxLines = 1)
                }
                Text(mail.subject, color = if (mail.unread) White else Grey, fontSize = 14.sp, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (mail.preview.isNotEmpty()) Text(mail.preview, color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun MailList(
    model: AppModel, mails: List<Mail>, swipeable: Boolean = true,
    onEnd: (() -> Unit)? = null, header: @Composable () -> Unit = {},
) {
    val state = rememberLazyListState()
    if (onEnd != null) {
        val nearEnd by remember {
            derivedStateOf {
                val info = state.layoutInfo
                (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 10
            }
        }
        // Erneut prüfen, sobald ein Nachladen fertig ist: ein Filter kann alles Neue verschlucken
        LaunchedEffect(nearEnd, model.loadingOlder, model.busy) {
            if (nearEnd) onEnd()
        }
    }
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth(), state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 90.dp)) {
        item(key = "header", contentType = "header") { header() }
        items(mails.size, key = { mails[it].key }, contentType = { "mail" }) {
            MailRow(model, mails[it], swipeable, Modifier.animateItem())
        }
        if (mails.isEmpty() && !model.busy && !model.loadingOlder) item(key = "empty") { Text("Keine Mails", Modifier.padding(24.dp), color = Grey) }
        if (onEnd != null && model.loadingOlder) item(key = "older") {
            Text("Lade ältere Mails …", Modifier.padding(24.dp), color = Grey)
        }
    }
}
