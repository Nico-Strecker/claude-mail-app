package de.nico.mail.core.storage

import de.nico.mail.App
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Eine veröffentlichte Version der App. */
data class Release(val build: Int, val url: String, val size: Long)

/**
 * Holt neue Versionen aus den Veröffentlichungen des eigenen GitHub-Projekts, nur über HTTPS.
 * Installiert wird durch Android selbst, das nur Pakete mit demselben Signaturschlüssel annimmt.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/Nico-Strecker/claude-mail-app/releases/latest"
    private const val DOWNLOADS = "https://github.com/Nico-Strecker/claude-mail-app/releases/download/"
    private const val MAX_BYTES = 200_000_000L

    /** Null, wenn die Antwort keine brauchbare APK aus dem eigenen Projekt nennt. */
    fun parse(json: String): Release? = runCatching {
        val o = JSONObject(json)
        val build = o.getString("tag_name").removePrefix("build-").toInt()
        val assets = o.getJSONArray("assets")
        (0 until assets.length()).map(assets::getJSONObject)
            .firstOrNull { it.getString("name").endsWith(".apk") && it.getString("browser_download_url").startsWith(DOWNLOADS) }
            ?.let { Release(build, it.getString("browser_download_url"), it.getLong("size")) }
    }.getOrNull()

    private fun open(url: String) = (URL(url).openConnection() as HttpsURLConnection).apply {
        connectTimeout = 15000
        readTimeout = 30000
    }

    /** Null, wenn noch nichts veröffentlicht ist. */
    fun latest(): Release? {
        val c = open(LATEST)
        try {
            if (c.responseCode == 404) return null
            require(c.responseCode == 200) { "GitHub antwortet mit ${c.responseCode}" }
            return parse(c.inputStream.bufferedReader().use { it.readText() })
        } finally {
            c.disconnect()
        }
    }

    fun download(context: Context, release: Release, progress: (Int) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val file = File(dir, "mail.apk")
        val c = open(release.url)
        try {
            require(c.responseCode == 200) { "Download ging nicht (${c.responseCode})" }
            var done = 0L
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        done += n
                        require(done <= MAX_BYTES) { "Datei ist unerwartet groß" }
                        out.write(buffer, 0, n)
                        if (release.size > 0) progress((done * 100 / release.size).toInt().coerceAtMost(100))
                    }
                }
            }
            require(release.size <= 0 || done == release.size) { "Download unvollständig" }
        } finally {
            c.disconnect()
        }
        val name = context.packageManager.getPackageArchiveInfo(file.path, 0)?.packageName
        require(name == context.packageName) { "Das ist nicht diese App" }
        return file
    }

    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
