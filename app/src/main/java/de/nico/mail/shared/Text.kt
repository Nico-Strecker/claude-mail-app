package de.nico.mail.shared

/** Dateinamen aus Mails sind nicht vertrauenswürdig (Pfad-Tricks). */
fun safeName(name: String): String =
    name.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^\\p{L}\\p{N} ._-]"), "_")
        .trim().trimStart('.').takeLast(100).ifEmpty { "anhang" }

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(java.util.Locale.GERMANY, "%.1f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(java.util.Locale.GERMANY, "%.1f MB", bytes / (1L shl 20).toDouble())
    bytes in 1 until 1024 -> "< 1 KB"
    else -> "${bytes / 1024} KB"
}

/** Technische Verbindungsfehler in verständliches Deutsch. */
fun friendly(text: String?): String {
    if (text.isNullOrBlank()) return "Unbekannter Fehler"
    val host = Regex("connect to host, port: ([^,;\\s]+)").find(text)?.groupValues?.get(1)
    if (host != null) return text.substringBefore("Couldn't connect") + "Keine Verbindung zu $host"
    return text
}
