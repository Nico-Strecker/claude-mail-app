package de.nico.mail.settings.ui

import de.nico.mail.core.model.Mail
import android.graphics.Color.HSVToColor
import android.graphics.Color.colorToHSV
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.core.designsystem.Accents
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.HeaderTop
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Accent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth

/** Fertige Farbthemen und ein eigener Farbmischer. */
@Composable
fun AccentPicker(accent: Long, pick: (Long) -> Unit) = Column(Modifier.padding(14.dp)) {
    Text("Farbthema", fontSize = 15.sp)
    Text(Accents.firstOrNull { it.second == accent }?.first ?: "Eigene Farbe", color = Grey, fontSize = 12.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Accents.forEach { (name, value) ->
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Color(value))
                    .border(2.dp, if (value == accent) White else Color.Transparent, CircleShape)
                    .clickable(onClickLabel = name) { pick(value) },
                contentAlignment = Alignment.Center,
            ) { if (value == accent) Icon(Icons.Rounded.Check, name, tint = Black) }
        }
    }
    var designing by remember { mutableStateOf(false) }
    TextButton({ designing = !designing }) { Text(if (designing) "Farbmischer schließen" else "Eigene Farbe mischen") }
    if (designing) {
        // Farbton, Sättigung, Helligkeit; die Helligkeit bleibt so hoch, dass alles auf Schwarz lesbar ist
        var hsv by remember(accent) { mutableStateOf(FloatArray(3).also { colorToHSV(accent.toInt(), it) }) }
        fun mixed(values: FloatArray) = HSVToColor(values).toLong() and 0xFFFFFFFFL
        // Wird die Seite mitten im Ziehen verlassen, gilt wieder die gespeicherte Farbe
        DisposableEffect(accent) { onDispose { Accent = Color(accent) } }
        Preview()

        @Composable
        fun channel(label: String, index: Int, range: ClosedFloatingPointRange<Float>) {
            Text(label, color = Grey, fontSize = 12.sp)
            Slider(
                hsv[index].coerceIn(range.start, range.endInclusive),
                { value ->
                    hsv = hsv.copyOf().also { it[index] = value }
                    // Sofort überall zeigen, gespeichert wird erst beim Loslassen
                    Accent = Color(mixed(hsv))
                },
                valueRange = range,
                onValueChangeFinished = { pick(mixed(hsv)) },
            )
        }
        channel("Farbton", 0, 0f..360f)
        channel("Sättigung", 1, 0.15f..0.85f)
        channel("Helligkeit", 2, 0.6f..1f)
    }
}

/** Ausschnitt der App in der gerade gemischten Farbe: Umschalter, eine Mail und ein Knopf. */
@Composable
private fun Preview() {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(shape).background(Brush.verticalGradient(listOf(HeaderTop, Black))).border(1.dp, Line, shape).padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Relevant", Modifier.clip(CircleShape).background(GreenDark).border(1.dp, Green.copy(alpha = 0.4f), CircleShape).padding(horizontal = 14.dp, vertical = 5.dp), color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("Sonstige", Modifier.padding(horizontal = 14.dp, vertical = 5.dp), color = Grey, fontSize = 13.sp)
        }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(GreenDark), contentAlignment = Alignment.Center) { Text("M", color = Green, fontWeight = FontWeight.Bold) }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text("Max Muster", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = White)
                Text("So sieht eine neue Mail aus", fontSize = 12.sp, color = Grey)
            }
            Box(Modifier.size(9.dp).clip(CircleShape).background(Green))
        }
        Text("Antworten", Modifier.padding(top = 10.dp).align(Alignment.End).clip(CircleShape).background(Green).padding(horizontal = 16.dp, vertical = 6.dp), color = Black, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
