package de.nico.mail.ai.ui

import de.nico.mail.ai.domain.Chat
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.ai.domain.Exchange
import de.nico.mail.ai.domain.Trace
import de.nico.mail.AppModel
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.panel

private const val HOLD = 3000L

/** Drei Sekunden halten. Schaut vor den Kindern hin, damit Textauswahl und Karten nicht stören. */
private fun Modifier.hold(done: () -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var ended = false
        withTimeoutOrNull(HOLD) {
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
            ended = true
        }
        if (!ended) {
            done()
            // Das Loslassen soll nicht noch eine Karte öffnen
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

/** Eine Nachricht, zu der es nach langem Halten den Punkt „Debug“ gibt. */
@Composable
internal fun Debuggable(model: AppModel, exchange: Exchange, content: @Composable () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Box(Modifier.fillMaxWidth().hold { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true }) {
        content()
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(
                { Text("Debug") }, { menu = false; sheet = true },
                leadingIcon = { Icon(Icons.Outlined.BugReport, null) },
            )
        }
    }
    if (sheet) DebugSheet(model, exchange) { sheet = false }
}

private fun line(t: Trace) = "[${"%.1f".format(t.ms / 1000.0)} s] ${t.kind}\n${t.text}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebugSheet(model: AppModel, exchange: Exchange, close: () -> Unit) = ModalBottomSheet(close) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Debug", Modifier.weight(1f), color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (exchange.trace.isNotEmpty()) IconButton({
            val all = exchange.trace.joinToString("\n\n", transform = ::line)
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Debug", all))
            model.notice = "Debug-Infos kopiert"
        }) { Icon(Icons.Outlined.ContentCopy, "Alles kopieren", tint = Green) }
    }
    if (exchange.trace.isEmpty()) Text(
        "Zu dieser Nachricht gibt es keine Debug-Infos. Sie werden für neue Fragen gespeichert, je Chat für die letzten drei.",
        Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp), color = Grey, fontSize = 13.sp,
    )
    else SelectionContainer {
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(exchange.trace) { t ->
                var open by remember { mutableStateOf(false) }
                val long = t.text.length > 200 || t.text.count { it == '\n' } > 5
                Column(Modifier.fillMaxWidth().panel(14).padding(12.dp)) {
                    Row {
                        Text(t.kind, Modifier.weight(1f), color = if (t.kind == "Fehler") White else Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("%.1f s".format(t.ms / 1000.0), color = Grey, fontSize = 11.sp)
                    }
                    Text(
                        if (open || !long) t.text else t.text.lineSequence().take(5).joinToString("\n").take(200) + " …",
                        Modifier.padding(top = 4.dp), color = White, fontSize = 12.sp, lineHeight = 17.sp, fontFamily = FontFamily.Monospace,
                    )
                    if (long) androidx.compose.material3.TextButton({ open = !open }) { Text(if (open) "Weniger" else "Alles zeigen", color = Green, fontSize = 12.sp) }
                }
            }
        }
    }
}
