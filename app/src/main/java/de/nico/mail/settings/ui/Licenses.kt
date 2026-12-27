package de.nico.mail.settings.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.panel

private data class Library(val name: String, val license: String, val url: String)

private const val APACHE = "Apache-Lizenz 2.0"

private val libraries = listOf(
    Library("Jetpack Compose und Material 3", APACHE, "https://developer.android.com/jetpack/androidx/releases/compose"),
    Library("Material Icons", APACHE, "https://github.com/google/material-design-icons"),
    Library("AndroidX (Core, Activity, Lifecycle, WorkManager, WebKit)", APACHE, "https://github.com/androidx/androidx"),
    Library("Kotlin und kotlinx.coroutines", APACHE, "https://github.com/JetBrains/kotlin"),
    Library("AndroidSVG", APACHE, "https://github.com/BigBadaboom/androidsvg"),
    Library("JavaMail für Android und Activation", "EPL 2.0 oder GPL 2.0 mit Classpath-Ausnahme", "https://github.com/jakartaee/mail-api"),
    Library("Google Play Services (Anmeldung)", "Lizenz des Android Software Development Kit", "https://developer.android.com/studio/terms"),
    Library("Phishing-Liste: phishdestroy/destroylist", "wird zur Laufzeit vom Anbieter geladen", "https://github.com/phishdestroy/destroylist"),
    Library("Phishing-Liste: hagezi/dns-blocklists", "GPL 3.0, wird zur Laufzeit vom Anbieter geladen", "https://github.com/hagezi/dns-blocklists"),
)

/** Womit die App gebaut ist, samt Lizenz und Quelle. */
@Composable
fun Licenses() {
    val context = LocalContext.current
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    var full by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 12.dp)) {
        libraries.forEach { library ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).panel().clickable { open(library.url) }.padding(12.dp)) {
                Text(library.name, fontSize = 15.sp)
                Text(library.license, color = Grey, fontSize = 12.sp)
            }
        }
        TextButton({ open("https://www.eclipse.org/legal/epl-2.0/") }) { Text("Text der EPL 2.0 öffnen") }
        TextButton({ full = !full }) { Text(if (full) "Apache-Lizenz ausblenden" else "Text der Apache-Lizenz 2.0 anzeigen") }
        if (full) {
            val text = remember { context.assets.open("apache-2.0.txt").bufferedReader().use { it.readText() } }
            Text(text, color = Grey, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}
