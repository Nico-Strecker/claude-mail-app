package de.nico.mail.settings.infrastructure

import android.content.Context
import java.io.File

/**
 * Hält den letzten Absturz fest, damit man ihn unter „Meldungen“ nachlesen und weitergeben kann.
 * Die Datei bleibt auf dem Handy; gespeichert werden Art und Stelle des Fehlers, keine Mails.
 */
object CrashLog {
    private var installed = false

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
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { target.writeText(describe(error)) }
            before?.uncaughtException(thread, error)
        }
    }

    /** Liefert den festgehaltenen Absturz einmal und vergisst ihn. */
    fun take(context: Context): String? = file(context).takeIf { it.exists() }?.let { f -> runCatching { f.readText() }.getOrNull().also { f.delete() } }
}
