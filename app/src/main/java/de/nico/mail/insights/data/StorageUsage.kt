package de.nico.mail.insights.data

import de.nico.mail.App
import de.nico.mail.core.data.Logos
import de.nico.mail.core.domain.Spam
import de.nico.mail.core.model.Mail
import android.content.Context
import java.io.File

/** Wofür die App Platz auf dem Handy belegt. */
object StorageUsage {
    /** Ordnet eine Datei nach ihrem Pfad unterhalb des App-Ordners ein. */
    fun group(path: String): String = when {
        path.startsWith("files/mails") -> "Mail-Index (Zwischenspeicher)"
        path.startsWith("files/texte") -> "Offline gespeicherte Mails"
        path.startsWith("files/blocklist") -> "Spam- und Phishing-Listen"
        path.startsWith("cache/logos") -> "Absender-Logos"
        path.startsWith("files/konten") -> "Eigene Bilder"
        path.startsWith("cache/attachments") -> "Geöffnete Anhänge"
        path.startsWith("shared_prefs/") -> "Konten und Einstellungen"
        "webview" in path.lowercase() -> "Mail-Anzeige (WebView)"
        else -> "Sonstiges"
    }

    /** Gruppen mit ihrer Größe, die größte zuerst; dazu die App selbst. */
    fun usage(context: Context): List<Pair<String, Long>> {
        val root = context.dataDir
        val files = root.walkTopDown().onFail { _, _ -> }.filter { it.isFile }
            .groupBy({ group(it.relativeTo(root).invariantSeparatorsPath) }, { it.length() })
            .map { (name, sizes) -> name to sizes.sum() }
        val app = "App selbst (Installation)" to File(context.applicationInfo.sourceDir).length()
        return (files + app).sortedByDescending { it.second }
    }
}
