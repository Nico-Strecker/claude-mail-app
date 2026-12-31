package de.nico.mail.settings.ui

import de.nico.mail.App
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import kotlin.math.PI
import kotlin.math.sin

private val greetings = listOf(
    "Zugestellt: ein Papierflieger, ganz ohne Werbung.",
    "Posteingang leer, Kopf frei. Fast.",
    "Kein Newsletter wurde für diesen Flug verletzt.",
    "Du hast Post – von deiner eigenen App.",
)

/** Ganz unten in den Einstellungen: die Version. Antippen schickt einen Papierflieger los. */
@Composable
fun VersionFooter() {
    val context = LocalContext.current
    val version = remember {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "Version ${info.versionName} · Build ${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)}"
    }
    var taps by remember { mutableIntStateOf(0) }
    val flight = remember { Animatable(0f) }
    LaunchedEffect(taps) {
        if (taps == 0) return@LaunchedEffect
        flight.snapTo(0f)
        flight.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
    }
    Column(
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null) { taps++ }.padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(44.dp)) {
            val t = flight.value
            if (t > 0f && t < 1f) Icon(
                Icons.AutoMirrored.Outlined.Send, null,
                Modifier.offset(x = (maxWidth + 40.dp) * t - 30.dp, y = 12.dp - (sin(t * PI * 2).toFloat() * 12).dp)
                    .size(24.dp).rotate(-sin(t * PI * 2 + PI / 2).toFloat() * 20),
                tint = Green,
            )
        }
        Text(version, color = Grey, fontSize = 12.sp)
        Text(
            if (taps == 0) "" else greetings[(taps - 1) % greetings.size],
            Modifier.padding(top = 4.dp).alpha(if (flight.value > 0.3f) 1f else 0f), color = Green, fontSize = 12.sp, textAlign = TextAlign.Center,
        )
    }
}
