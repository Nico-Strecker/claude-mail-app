package de.nico.mail.ui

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
import de.nico.mail.domain.*
import kotlinx.coroutines.delay

@Composable
fun rememberCounts(model: AppModel, mails: List<Mail>): List<Count> = remember(model.folders, mails, model.settings.days) {
    Ticker.counts(model.folders, mails, System.currentTimeMillis() - model.settings.days * DateUtils.DAY_IN_MILLIS)
}

/** Schmale Ticker-Leiste; die aufgeklappte Liste liegt über dem Inhalt. */
@Composable
fun TickerStrip(model: AppModel, counts: List<Count>, open: Boolean, toggle: () -> Unit, current: (String?) -> Unit) {
    val ticks = remember(counts) { Ticker.ticks(counts) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(open, ticks) {
        while (!open && ticks.size > 1) {
            delay(3800)
            index++
        }
    }
    val tick = if (ticks.isEmpty()) null else ticks[index % ticks.size]
    LaunchedEffect(tick) { current(tick?.folder) }
    val rotation by animateFloatAsState(if (open) 90f else 0f, label = "chevron")
    Row(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(44.dp).panel(12), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = if (open) null to true else tick to false,
            modifier = Modifier.weight(1f).fillMaxHeight().clickable {
                if (!open && tick != null) model.go(Screen.FolderView(tick.folder)) else toggle()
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
                        Text(shown.folder + "  ", fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(shown.text, color = Green, maxLines = 1)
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
fun TickerList(model: AppModel, counts: List<Count>, current: String?) {
    val sorted = if (model.settings.currentFirst) counts.sortedByDescending { it.name == current } else counts
    // Höchstens fünf Zeilen, der Rest wird gescrollt
    Column(Modifier.padding(horizontal = 14.dp).fillMaxWidth().shadow(16.dp, RoundedCornerShape(12.dp)).panel(12)) {
        LazyColumn(Modifier.heightIn(max = 280.dp)) {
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
        }
        // Immer erreichbar, auch wenn schon Ordner da sind
        TextButton({ model.go(Screen.FolderEdit(null)) }, Modifier.fillMaxWidth()) { Text("+ Virtuellen Ordner anlegen") }
    }
}
