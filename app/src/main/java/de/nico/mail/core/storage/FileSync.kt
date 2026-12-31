package de.nico.mail.core.storage

import de.nico.mail.App
import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject

/**
 * Gleicht die Konfiguration (nie Passwörter) über eine selbst gewählte Datei ab, z. B. in Google Drive.
 * Die App sieht nur diese eine Datei und braucht weder Konto noch Cloud-Projekt.
 */
object FileSync {
    private const val MAX = 2_000_000

    enum class Step { APPLY, WRITE, NOTHING }

    /**
     * Was mit der Datei zu tun ist. [adopt] übernimmt eine vorhandene Datei unabhängig vom Zeitstempel.
     * Eine Datei mit fremdem Inhalt wird nie überschrieben.
     */
    fun decide(text: String, localChanged: Long, adopt: Boolean): Pair<Step, JSONObject?> {
        if (text.isBlank()) {
            require(!adopt) { "Die Datei ist leer" }
            return Step.WRITE to null
        }
        val remote = runCatching { JSONObject(text) }.getOrNull()
        require(remote != null && remote.has("changed") && remote.has("folders") && remote.has("settings")) {
            "Das ist keine Sync-Datei dieser App"
        }
        val changed = remote.getLong("changed")
        return when {
            adopt || changed > localChanged -> Step.APPLY to remote
            changed < localChanged -> Step.WRITE to null
            else -> Step.NOTHING to null
        }
    }

    fun read(context: Context, file: Uri): String {
        val stream = context.contentResolver.openInputStream(file) ?: error("Sync-Datei nicht erreichbar")
        return stream.use {
            val buffer = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val n = it.read(chunk)
                if (n < 0) break
                buffer.write(chunk, 0, n)
                require(buffer.size() <= MAX) { "Die Datei ist zu groß für eine Sync-Datei" }
            }
            buffer.toString("UTF-8")
        }
    }

    fun write(context: Context, file: Uri, config: JSONObject) {
        val stream = context.contentResolver.openOutputStream(file, "wt") ?: error("Sync-Datei nicht beschreibbar")
        stream.use { it.write(config.toString().toByteArray()) }
    }

    /** Der Zugriff auf die gewählte Datei soll Neustarts überleben. */
    fun keep(context: Context, file: Uri) = context.contentResolver.takePersistableUriPermission(
        file, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    )
}
