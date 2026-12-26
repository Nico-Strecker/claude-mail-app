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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.AppModel
import de.nico.mail.Screen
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

private class Sender(val address: String, val name: String, val count: Int, val bytes: Long)

@Composable
private fun Meter(share: Float, color: Color = Green) =
    Canvas(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(CircleShape)) {
        drawRect(Line)
        drawRect(color, size = Size(size.width * share.coerceIn(0.01f, 1f), size.height))
    }

/** Wie voll sind die Postfächer, und wer füllt sie? */
@Composable
fun StatsScreen(model: AppModel) {
    var bySize by rememberSaveable { mutableStateOf(false) }
    val mails = model.visibleMails
    val senders = remember(mails) {
        mails.groupBy { it.fromAddress.lowercase() }.map { (address, list) -> Sender(address, list.first().from, list.size, list.sumOf { it.size }) }
    }
    val sorted = remember(senders, bySize) { senders.sortedByDescending { if (bySize) it.bytes else it.count.toLong() }.take(100) }
    val accounts = model.accounts.filter { model.account == null || it.email == model.account }

    Column(Modifier.fillMaxSize()) {
        Header("Statistik", { model.back() })
        if (model.loadingOlder) LoadingBar()
        LazyColumn(Modifier.fillMaxSize()) {
            items(accounts, key = { it.email }) { a ->
                val quota by produceState<Pair<Long, Long>?>(null, a.email) { value = model.quota(a) }
                val own = remember(mails, a.email) { mails.filter { it.account == a.email } }
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp).panel(20).padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AccountImage(model, a.email, 36)
                        Text(a.email, Modifier.padding(start = 10.dp), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        "Posteingang: ${own.size} Mails · ${own.count { it.unread }} ungelesen · ${formatSize(own.sumOf { it.size })}",
                        Modifier.padding(top = 8.dp), color = Grey, fontSize = 13.sp,
                    )
                    val q = quota
                    if (q != null && q.second > 0) {
                        val share = q.first.toFloat() / q.second
                        Meter(share, if (share > 0.9f) Red else if (share > 0.75f) Yellow else Green)
                        Text("${formatSize(q.first)} von ${formatSize(q.second)} belegt (alle Ordner)", color = Grey, fontSize = 12.sp)
                    } else Text("Der Anbieter meldet keinen Speicherplatz.", color = Grey, fontSize = 12.sp)
                }
            }
            item {
                Segmented(listOf("Nach Anzahl", "Nach Größe"), if (bySize) 1 else 0, Modifier.padding(16.dp, 10.dp)) { bySize = it == 1 }
            }
            val max = sorted.firstOrNull()?.let { if (bySize) it.bytes else it.count.toLong() }?.coerceAtLeast(1) ?: 1L
            items(sorted, key = { "von:" + it.address }) { s ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp).panel(16)
                        .clickable { model.go(Screen.Sender(s.address)) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(s.name, s.address, model.settings.logos, 36)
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
