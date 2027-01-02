package de.nico.mail.insights.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.core.designsystem.AccountImage
import de.nico.mail.core.designsystem.Avatar
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.LoadingBar
import de.nico.mail.core.designsystem.Red
import de.nico.mail.core.designsystem.Segmented
import de.nico.mail.core.designsystem.Yellow
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.domain.formatSize

@Composable
private fun Meter(share: Float, color: Color = Green) =
    Canvas(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(CircleShape)) {
        drawRect(Line)
        drawRect(color, size = Size(size.width * share.coerceIn(0.01f, 1f), size.height))
    }

/** Wie voll sind die Postfächer, und wer füllt sie? */
@Composable
fun StatsScreen(state: StatsUiState, back: () -> Unit, sort: (Boolean) -> Unit, open: (String) -> Unit) {
    val bySize = state.bySize
    val sorted = state.senders

    Column(Modifier.fillMaxSize()) {
        Header("Statistik", back)
        if (state.loading) LoadingBar()
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.accounts, key = { it.email }) { a ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp).panel(20).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AccountImage(a.email, 36)
                        Text(a.email, Modifier.padding(start = 10.dp), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        "Posteingang: ${a.count} Mails · ${a.unread} ungelesen · ${formatSize(a.bytes)}",
                        Modifier.padding(top = 8.dp), color = Grey, fontSize = 13.sp,
                    )
                    val q = a.quota
                    if (q != null && q.second > 0) {
                        val share = q.first.toFloat() / q.second
                        Meter(share, if (share > 0.9f) Red else if (share > 0.75f) Yellow else Green)
                        Text("${formatSize(q.first)} von ${formatSize(q.second)} belegt (alle Ordner)", color = Grey, fontSize = 12.sp)
                    } else Text("Der Anbieter meldet keinen Speicherplatz.", color = Grey, fontSize = 12.sp)
                }
            }
            item {
                Segmented(listOf("Nach Anzahl", "Nach Größe"), if (bySize) 1 else 0, Modifier.padding(16.dp, 10.dp)) { sort(it == 1) }
            }
            val max = sorted.firstOrNull()?.let { if (bySize) it.bytes else it.count.toLong() }?.coerceAtLeast(1) ?: 1L
            items(sorted, key = { "von:" + it.address }) { s ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp).panel(16)
                        .clickable { open(s.address) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(s.name, s.address, state.logos, 36)
                    Column(Modifier.padding(start = 10.dp)) {
                        Row {
                            Text(s.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (bySize) formatSize(s.bytes) else "${s.count}", color = Green, fontWeight = FontWeight.Bold)
                        }
                        Text("${s.count} Nachrichten · ${formatSize(s.bytes)}", color = Grey, fontSize = 12.sp)
                        Meter((if (bySize) s.bytes else s.count.toLong()).toFloat() / max)
                    }
                }
            }
        }
    }
}
