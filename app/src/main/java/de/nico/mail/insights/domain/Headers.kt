package de.nico.mail.insights.domain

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
     * Ohne Umbruch darf keine Zeile endlos werden: Android kann nur begrenzt breit zeichnen und stürzt sonst ab.
     * Getrennt wird an Leerzeichen; nur ein einzelnes überlanges Wort wird hart geteilt.
     */
    fun limit(value: String, max: Int = 600): String {
        if (value.length <= max) return value
        val out = StringBuilder()
        var rest = value
        while (rest.length > max) {
            val space = rest.lastIndexOf(' ', max)
            val cut = if (space > 0) space else max
            out.append(rest, 0, cut).append('\n')
            rest = rest.substring(if (space > 0) cut + 1 else cut)
        }
        return out.append(rest).toString()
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
