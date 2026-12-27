package de.nico.mail.core.designsystem


import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Red = Color(0xFFD9645A)
val RedDark = Color(0xFF3A1A17)
val Yellow = Color(0xFFD9B45A)
val Orange = Color(0xFFD98C5A)
/** Fertige Akzentfarben zur Auswahl; die erste ist die Voreinstellung. */
val Accents = listOf(
    "DATEV-Grün" to 0xFF94B872L, "Hellgrün" to 0xFFB8E07AL, "Dunkelgrün" to 0xFF5E9E74L, "Blau" to 0xFF72A6D9L,
    "Violett" to 0xFFA892C0L, "Sand" to 0xFFC9AE73L, "Rot" to 0xFFD9786EL,
)

/** Aktuelle Akzentfarbe; alles, was davon abgeleitet ist, zeichnet sich beim Wechsel neu. */
var Accent by mutableStateOf(Color(0xFF94B872))

/** Der Akzent, so weit in Richtung Schwarz gemischt. Bewusst je Farbkanal: lerp() mischt anders und viel dunkler. */
fun tint(share: Float) = Color(Accent.red * share, Accent.green * share, Accent.blue * share)

val Green: Color get() = Accent
val GreenDark: Color get() = tint(0.2f)
/** Unterkante des farbigen Kopfes; die Liste läuft von dieser Farbe weich ins Schwarze. */
val HeaderEnd: Color get() = tint(0.1f)
val HeaderTop: Color get() = tint(0.16f)
val Black = Color(0xFF000000)
val Panel = Color(0xFF141414)
val Line = Color(0xFF2A2A2A)
val Grey = Color(0xFF8A8A8A)
val White = Color(0xFFF2F2F2)

@Composable
fun MailTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Green, onPrimary = Black, background = Black, onBackground = White,
        surface = Black, onSurface = White, surfaceContainerHigh = Panel,
        surfaceContainerLow = Color(0xFF0C0C0C), surfaceContainer = Panel, surfaceContainerHighest = Line, onSurfaceVariant = Grey,
        secondaryContainer = GreenDark, onSecondaryContainer = White, outline = Line,
    ),
    content = content,
)
