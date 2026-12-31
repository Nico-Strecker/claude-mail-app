package de.nico.mail.core.domain

import de.nico.mail.core.model.Mail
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
private val named = mapOf(
    "nbsp" to " ", "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
    "auml" to "ä", "ouml" to "ö", "uuml" to "ü", "Auml" to "Ä", "Ouml" to "Ö", "Uuml" to "Ü", "szlig" to "ß",
    "eacute" to "é", "egrave" to "è", "aacute" to "á", "iacute" to "í", "scaron" to "š", "Scaron" to "Š",
    "euro" to "€", "copy" to "©", "reg" to "®", "ndash" to "–", "mdash" to "—", "hellip" to "…", "zwnj" to "",
)
private val entity = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});")

/** "Amt&#115;gericht" -> "Amtsgericht"; Unbekanntes bleibt stehen. */
fun decodeEntities(text: String): String = entity.replace(text) { m ->
    val name = m.groupValues[1]
    if (!name.startsWith("#")) named[name] ?: m.value
    else {
        val code = if (name[1] == 'x' || name[1] == 'X') name.drop(2).toIntOrNull(16) else name.drop(1).toIntOrNull()
        if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
    }
}

fun friendly(text: String?): String {
    if (text.isNullOrBlank()) return "Unbekannter Fehler"
    val host = Regex("connect to host, port: ([^,;\\s]+)").find(text)?.groupValues?.get(1)
    if (host != null) return text.substringBefore("Couldn't connect") + "Keine Verbindung zu $host"
    // Manche Server antworten nur mit einer Kennung in eckigen Klammern; damit allein kann niemand etwas anfangen
    val code = Regex("^(.*?)(\\[[^\\]\\s]+])$").find(text.trim())
    if (code != null && (code.groupValues[1].isBlank() || code.groupValues[1].trim().endsWith(":"))) {
        return "${code.groupValues[1]}Der Mail-Server hat eine Anfrage ohne Begründung abgelehnt ${code.groupValues[2]}".trim()
    }
    return text
}
