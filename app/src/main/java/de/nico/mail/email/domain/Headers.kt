package de.nico.mail.email.domain

/** Kopfzeilen einer Mail lesbar machen. */
object Headers {
    /** Name und Wert; umgebrochene Zeilen gehören zur Zeile davor. */
    fun parse(raw: String): List<Pair<String, String>> {
        val lines = mutableListOf<String>()
        raw.lineSequence().forEach { line ->
            if ((line.startsWith(" ") || line.startsWith("\t")) && lines.isNotEmpty()) lines[lines.lastIndex] += " " + line.trim()
            else if (line.isNotBlank()) lines += line.trimEnd()
        }
        return lines.filter { ':' in it }.map { it.substringBefore(':') to it.substringAfter(':').trim() }
    }

    /**
     * SPF, DKIM und DMARC laut Server. Nur die oberste Prüfzeile zählt: sie stammt vom eigenen Postfach,
     * tiefere könnte der Absender selbst hineingeschrieben haben.
     */
    fun checks(headers: List<Pair<String, String>>): List<Pair<String, String>> {
        val result = headers.firstOrNull { it.first.equals("Authentication-Results", true) }?.second ?: return emptyList()
        return listOf("SPF", "DKIM", "DMARC").mapNotNull { name ->
            Regex("(?i)\\b$name=([a-z]+)").find(result)?.let { name to it.groupValues[1].lowercase() }
        }
    }
}
