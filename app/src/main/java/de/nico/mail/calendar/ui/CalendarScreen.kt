package de.nico.mail.calendar.ui

import de.nico.mail.core.designsystem.HeaderTop
import de.nico.mail.core.designsystem.HeaderEnd
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import android.Manifest
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import de.nico.mail.App
import de.nico.mail.AppModel
import de.nico.mail.core.data.Calendars
import de.nico.mail.core.data.showRoute
import de.nico.mail.core.designsystem.ActionButton
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.Section
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.model.Event
import de.nico.mail.inbox.ui.BottomBar

@Composable
fun CalendarScreen(model: AppModel) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Calendars.allowed(context)) }
    var events by remember { mutableStateOf(listOf<Event>()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val owner = LocalLifecycleOwner.current
    // Nach Rückkehr aus der Kalender-App neu laden
    LaunchedEffect(allowed, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            events = withContext(Dispatchers.IO) { runCatching { Calendars.upcoming(context) }.getOrDefault(emptyList()) }
        }
    }
    // Derselbe grüne Verlauf wie im Posteingang
    Column(Modifier.fillMaxSize().drawBehind {
        val end = 190.dp.toPx()
        drawRect(Brush.verticalGradient(0f to HeaderTop, 0.55f to HeaderEnd, 1f to Color.Transparent, endY = end), size = Size(size.width, end))
    }) {
        Header("Kalender", { model.home() })
        if (!allowed) {
            Column(Modifier.weight(1f).padding(16.dp)) {
                Text("Damit deine Termine (Samsung, Google, Exchange …) hier erscheinen, braucht die App Lesezugriff auf den Kalender.")
                Button({ permission.launch(Manifest.permission.READ_CALENDAR) }) { Text("Kalender erlauben") }
            }
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            val days = events.groupBy { DateFormat.format("EEEE, d. MMMM", it.begin).toString() }
            days.forEach { (day, list) ->
                item { Column(Modifier.padding(horizontal = 16.dp)) { Section(day.uppercase()) } }
                items(list) { e ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp).panel()
                            .clickable { runCatching { Calendars.open(context, e.id) } }.padding(12.dp),
                    ) {
                        Text(if (e.allDay) "ganztags" else DateFormat.format("HH:mm", e.begin).toString(), Modifier.width(72.dp), color = Green)
                        Column(Modifier.weight(1f)) {
                            Text(e.title, fontWeight = FontWeight.Bold)
                            Text(listOf(e.location, e.calendar).filter { it.isNotBlank() }.joinToString(" · "), color = Grey, fontSize = 12.sp)
                        }
                        // Terminorte, die keine Links sind (Videokonferenzen), bekommen eine Route
                        if (e.location.isNotBlank() && "://" !in e.location) androidx.compose.material3.TextButton({
                            runCatching { showRoute(context, e.location) }.onFailure { model.fail("Keine Karten-App gefunden") }
                        }) { Text("Route") }
                    }
                }
            }
            if (events.isEmpty()) item { Text("Keine Termine in den nächsten 60 Tagen.", Modifier.padding(24.dp), color = Grey) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
            ActionButton(Icons.Outlined.Add, "Termin") {
                runCatching { Calendars.add(context, "") }.onFailure { model.fail("Keine Kalender-App gefunden") }
            }
        }
        BottomBar(model, true)
    }
}
