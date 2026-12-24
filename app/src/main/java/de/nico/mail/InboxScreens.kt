package de.nico.mail

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

private data class Count(val name: String, val new: Int, val unread: Int)

@Composable
private fun Ticker(model: AppModel, mails: List<Mail>) {
    if (model.folders.isEmpty()) return
    val since = System.currentTimeMillis() - model.settings.days * DateUtils.DAY_IN_MILLIS
    val counts = model.folders.sortedBy { it.name.lowercase() }.map { f ->
        val hits = mails.filter(f::matches)
        Count(f.name, hits.count { it.date >= since }, hits.count { it.unread })
    }
    // Rotiert zwischen "neu" und "ungelesen", nur wenn die Zahl über null liegt
    val ticks = counts.flatMap {
        listOfNotNull(
            if (it.new > 0) it.name to "${it.new} neu" else null,
            if (it.unread > 0) it.name to "${it.unread} ungelesen" else null,
        )
    }
    var index by rememberSaveable { mutableStateOf(0) }
    var open by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(open, ticks.size) {
        while (!open && ticks.size > 1) {
            delay(3800)
            index++
        }
    }
    val current = if (ticks.isEmpty()) null else ticks[index % ticks.size]
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.padding(horizontal = 16.dp).clip(shape).background(Panel).border(1.dp, Line, shape)) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(enabled = !open && current != null) {
                    model.screen = Screen.FolderView(current!!.first)
                }.height(44.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                if (open) {
                    Text("${counts.sumOf { it.new }} neu · ${counts.sumOf { it.unread }} ungelesen", color = Grey)
                } else if (current != null) {
                    Text(current.first + "  ", fontWeight = FontWeight.Bold)
                    Text(current.second, color = Green)
                } else {
                    Text("Nichts Neues", color = Grey)
                }
            }
            Text(
                if (open) "⌄" else "›", color = Green, fontSize = 22.sp,
                modifier = Modifier.clickable { open = !open }.padding(horizontal = 18.dp, vertical = 6.dp),
            )
        }
        AnimatedVisibility(open) {
            // maximal fünf Zeilen, der Rest wird gescrollt
            LazyColumn(Modifier.heightIn(max = 280.dp)) {
                items(counts) { c ->
                    Row(
                        Modifier.fillMaxWidth().height(56.dp)
                            .clickable { model.screen = Screen.FolderView(c.name) }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(c.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${c.new} neu", color = Green, fontSize = 13.sp)
                            Text("${c.unread} ungelesen", color = Grey, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MailRow(model: AppModel, mail: Mail) {
    val settings by rememberUpdatedState(model.settings)
    val latest by rememberUpdatedState(mail)
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        when (value) {
            SwipeToDismissBoxValue.StartToEnd -> model.act(latest, settings.swipeRight)
            SwipeToDismissBoxValue.EndToStart -> model.act(latest, settings.swipeLeft)
            SwipeToDismissBoxValue.Settled -> {}
        }
        // Die Zeile federt zurück; beim Verschieben verschwindet sie über die Liste
        false
    })
    SwipeToDismissBox(state, backgroundContent = {
        val right = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
        Box(
            Modifier.fillMaxSize().background(GreenDark).padding(horizontal = 20.dp),
            contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd,
        ) { Text(if (right) settings.swipeRight.label else settings.swipeLeft.label) }
    }) {
        Row(
            Modifier.fillMaxWidth().background(Black).clickable { model.open(mail) }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Panel), contentAlignment = Alignment.Center) {
                Text(mail.from.trim('"', ' ').take(1).uppercase(), color = Green, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                val weight = if (mail.unread) FontWeight.Bold else FontWeight.Normal
                Text(mail.from, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    mail.subject, color = if (mail.unread) White else Grey, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                DateUtils.getRelativeTimeSpanString(mail.date).toString(),
                color = if (mail.unread) Green else Grey, fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun MailList(model: AppModel, mails: List<Mail>) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(mails, key = { "${it.account}/${it.uid}" }) { MailRow(model, it) }
        if (mails.isEmpty() && !model.busy) item { Text("Keine Mails", Modifier.padding(24.dp), color = Grey) }
    }
}

@Composable
fun InboxScreen(model: AppModel) {
    var other by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("Alle") }
    val tab = model.mails.filter { it.relevant != other }
    val visible = tab.filter { m ->
        model.folders.none { it.hide && it.matches(m) } && (!other || category == "Alle" || m.category == category)
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Posteingang", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                TextButton({ model.refresh() }, enabled = !model.busy) { Text("Neu laden") }
                TextButton({ model.screen = Screen.SettingsView }) { Text("Einstellungen") }
            }
            Ticker(model, tab)
            Row(
                Modifier.padding(16.dp, 10.dp).clip(RoundedCornerShape(24.dp)).background(Panel).padding(4.dp),
            ) {
                listOf(false to "Relevant", true to "Sonstige").forEach { (value, label) ->
                    Box(
                        Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(21.dp))
                            .background(if (other == value) GreenDark else Panel).clickable { other = value },
                        contentAlignment = Alignment.Center,
                    ) { Text(label, color = if (other == value) Green else Grey, fontWeight = FontWeight.Bold) }
                }
            }
            if (other) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("Alle", "Social", "Werbung", "Updates", "Newsletter").forEach {
                        FilterChip(category == it, { category = it }, { Text(it) })
                    }
                }
            }
            if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            MailList(model, visible)
        }
        FloatingActionButton(
            { model.screen = Screen.Compose() },
            Modifier.align(Alignment.BottomEnd).padding(20.dp).zIndex(1f).shadow(8.dp, RoundedCornerShape(16.dp)),
        ) { Text("+", fontSize = 28.sp) }
    }
}

@Composable
fun FolderScreen(model: AppModel, name: String) {
    val folder = model.folders.firstOrNull { it.name == name }
    Column(Modifier.fillMaxSize()) {
        Header(name) { model.screen = Screen.Inbox }
        MailList(model, if (folder == null) emptyList() else model.mails.filter(folder::matches))
    }
}

@Composable
fun Header(title: String, back: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    TextButton(back) { Text("‹", fontSize = 28.sp, color = White) }
    Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
}
