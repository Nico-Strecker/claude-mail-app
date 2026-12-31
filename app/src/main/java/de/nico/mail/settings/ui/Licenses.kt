package de.nico.mail.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.panel
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.ActionButton
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.rememberLeave

private data class Library(val name: String, val license: String, val url: String, val text: String, val note: String = "")

private const val APACHE = "Apache-Lizenz 2.0"
private const val APACHE_FILE = "apache-2.0.txt"

private val libraries = listOf(
    Library("Jetpack Compose und Material 3", APACHE, "https://developer.android.com/jetpack/androidx/releases/compose", APACHE_FILE),
    Library("Material Icons", APACHE, "https://github.com/google/material-design-icons", APACHE_FILE),
    Library("AndroidX", APACHE, "https://github.com/androidx/androidx", APACHE_FILE, "Core, Activity, Lifecycle, WorkManager, WebKit"),
    Library("Kotlin und kotlinx.coroutines", APACHE, "https://github.com/JetBrains/kotlin", APACHE_FILE),
    Library("AndroidSVG", APACHE, "https://github.com/BigBadaboom/androidsvg", APACHE_FILE),
    Library("ML Kit GenAI (KI auf dem Gerät)", "Google ML Kit Terms of Service", "https://developers.google.com/ml-kit/terms", "mlkit.txt", "Läuft über Android AICore"),
    Library("JavaMail und Activation für Android", "Eclipse Public License 2.0", "https://github.com/jakartaee/mail-api", "epl-2.0.txt", "Wahlweise GPL 2.0 mit Classpath-Ausnahme"),
)

private val blocklists = listOf(
    Library("destroylist", "MIT", "https://github.com/phishdestroy/destroylist", "mit-destroylist.txt", "Phishing-Domains von PhishDestroy"),
    Library("ShadowWhisperer · Scam", "Unlicense (gemeinfrei)", "https://github.com/ShadowWhisperer/BlockLists/blob/master/Lists/Scam", "unlicense.txt", "Betrugs-Domains"),
    Library("ShadowWhisperer · Malware", "Unlicense (gemeinfrei)", "https://github.com/ShadowWhisperer/BlockLists/blob/master/Lists/Malware", "unlicense.txt", "Domains, die Schadsoftware verbreiten"),
)

/** Womit die App gebaut ist, samt Lizenz und Quelle. */
@Composable
fun Licenses() {
    val leave = rememberLeave()
    var shown by remember { mutableStateOf<Library?>(null) }
    Column {
        Heading("BIBLIOTHEKEN")
        libraries.forEach { Card(it, { shown = it }, { leave(it.url) }) }
        Heading("SPERRLISTEN · WERDEN ZUR LAUFZEIT GELADEN")
        blocklists.forEach { Card(it, { shown = it }, { leave(it.url) }) }
    }
    shown?.let { LicenseText(it) { shown = null } }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(start = 6.dp, top = 18.dp, bottom = 6.dp), color = Grey, fontSize = 12.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Card(library: Library, text: () -> Unit, source: () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).panel(18).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)) {
        Text(library.name, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (library.note.isNotEmpty()) Text(library.note, color = Grey, fontSize = 12.sp, lineHeight = 16.sp)
        Text(library.license, color = Green, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionButton(Icons.Outlined.Description, "Lizenztext", onClick = text)
            ActionButton(Icons.AutoMirrored.Outlined.OpenInNew, "Quelle", onClick = source)
        }
    }

/** Ganzer Bildschirm mit dem Text aus der App; absatzweise, damit auch lange Texte sicher erscheinen. */
@Composable
private fun LicenseText(library: Library, close: () -> Unit) {
    val context = LocalContext.current
    val paragraphs = remember(library.text) {
        runCatching { context.assets.open(library.text).bufferedReader().use { it.readText() } }
            .getOrElse { "Der Text fehlt in dieser Version. Er steht auch unter ${library.url}" }
            .split(Regex("\\n\\s*\\n")).map { it.trim('\n') }.filter { it.isNotBlank() }
    }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Black).safeDrawingPadding()) {
            Header(library.name, close)
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                items(paragraphs) { Text(it, Modifier.padding(bottom = 10.dp), color = White, fontSize = 12.sp, lineHeight = 17.sp) }
            }
        }
    }
}
