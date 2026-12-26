package de.nico.mail.core.designsystem


import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Red = Color(0xFFD9645A)
val RedDark = Color(0xFF3A1A17)
val Yellow = Color(0xFFD9B45A)
val Orange = Color(0xFFD98C5A)
/** Unterkante des grünen Kopfes; die Liste läuft von dieser Farbe weich ins Schwarze. */
val HeaderEnd = Color(0xFF0F160A)
val Green = Color(0xFF94B872)
val GreenDark = Color(0xFF1E2618)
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
