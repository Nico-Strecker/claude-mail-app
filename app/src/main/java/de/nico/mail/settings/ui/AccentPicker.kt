package de.nico.mail.settings.ui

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
        val hsv = remember(accent) { FloatArray(3).also { colorToHSV(accent.toInt(), it) } }
        @Composable
        fun channel(label: String, index: Int, range: ClosedFloatingPointRange<Float>) {
            var value by remember(accent) { mutableStateOf(hsv[index].coerceIn(range.start, range.endInclusive)) }
            Text(label, color = Grey, fontSize = 12.sp)
            Slider(
                value, { value = it }, valueRange = range,
                onValueChangeFinished = {
                    val next = hsv.copyOf().also { it[index] = value }
                    pick(HSVToColor(next).toLong() and 0xFFFFFFFFL)
                },
            )
        }
        channel("Farbton", 0, 0f..360f)
        channel("Sättigung", 1, 0.15f..0.85f)
        channel("Helligkeit", 2, 0.6f..1f)
    }
}
