package de.nico.mail.settings.infrastructure

import android.content.Context
import java.io.File

/**
 * Hält den letzten Absturz fest, damit man ihn unter „Meldungen“ nachlesen und weitergeben kann.
 * Die Datei bleibt auf dem Handy; gespeichert werden Art und Stelle des Fehlers, keine Mails.
 */
object CrashLog {
    private var installed = false

    /**
     * Für Bibliotheken, die Fehler in eigenen Hintergrund-Threads werfen, wo sie niemand abfangen kann:
     * gibt der Prüfer true zurück, läuft die App weiter. Auf dem Haupt-Thread geht das nicht.
     */
    @Volatile var survive: ((Throwable) -> Boolean)? = null

    /** Fehler aus Googles KI-Bibliothek in deren eigenen Threads sind nie ein Grund, die App zu beenden. */
    fun harmless(error: Throwable) = generateSequence(error) { it.cause }.take(5).any { it.javaClass.name.startsWith("com.google.mlkit.genai") }

    private fun file(context: Context) = File(context.filesDir, "absturz.txt")

    fun describe(error: Throwable): String = buildString {
        var cause: Throwable? = error
        var depth = 0
        while (cause != null && depth++ < 4) {
            appendLine("${cause.javaClass.name}: ${cause.message.orEmpty().take(160)}")
            cause.stackTrace.take(12).forEach { appendLine("  $it") }
            cause = cause.cause
        }
    }.take(4000)

    fun install(context: Context) {
        if (installed) return
        installed = true
        val target = file(context.applicationContext)
        val version = runCatching {
            "Build " + context.packageManager.getPackageInfo(context.packageName, 0).let { androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(it) }
        }.getOrDefault("")
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val main = thread === android.os.Looper.getMainLooper().thread
            if (!main && runCatching { survive?.invoke(error) == true || harmless(error) }.getOrDefault(false)) return@setDefaultUncaughtExceptionHandler
            runCatching { target.writeText("$version\n" + describe(error)) }
            before?.uncaughtException(thread, error)
        }
    }

    /** Liefert den festgehaltenen Absturz einmal und vergisst ihn. */
    fun take(context: Context): String? = file(context).takeIf { it.exists() }?.let { f -> runCatching { f.readText() }.getOrNull().also { f.delete() } }
}
