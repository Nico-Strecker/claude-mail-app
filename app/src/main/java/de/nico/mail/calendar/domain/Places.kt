package de.nico.mail.calendar.domain

/** Postanschriften in Mailtexten: Straße mit Hausnummer und Ort, mit oder ohne Postleitzahl. */
object Places {
    const val MAX = 5
    private const val SUFFIX = "(?:[Ss]tra(?:ße|sse)|[Ss]tr\\.|[Ww]eg|[Gg]asse|[Pp]latz|[Aa]llee|[Rr]ing|[Dd]amm|[Uu]fer|[Hh]of|[Mm]arkt|[Gg]raben|[Cc]haussee|[Ss]teig|[Pp]fad)"
    private const val WORD = "(?:[A-ZÄÖÜ][\\wäöüÄÖÜß.\\-]*|der|den|dem)"
    // "Hauptstraße 5", "Berliner Allee 12a" oder "Am Anger 3"
    private const val STREET = "(?:(?=[A-ZÄÖÜ])(?:$WORD ){0,3}[A-Za-zÄÖÜäöüß\\-]*$SUFFIX|(?:Am|An|Im|Zum|Zur|Auf) (?:$WORD ){0,2}[A-ZÄÖÜ][a-zäöüß\\-]+)"
    private const val NUMBER = "\\d{1,4}(?: ?[a-zA-Z](?![\\wäöüÄÖÜ]))?(?: ?[-/] ?\\d{1,4})?"
    private const val TOWN = "[A-ZÄÖÜ][\\wäöüß\\-]+(?: (?:am|an der|a\\.d\\.|i\\.d\\.|im|bei|ob der) [A-ZÄÖÜ][\\wäöüß.\\-]*)?"
    private val withCode = Regex("($STREET ?$NUMBER) ?(?:[,|·•–]|\\n)[ \\n]*(?:D-|DE-)?(\\d{5}) ($TOWN)")

    // Ohne Postleitzahl nur eng gefasst: Komma, Ort und dann Zeilen- oder Satzende, sonst wird jedes "Am Montag 5, ..." zur Adresse
    private val withoutCode = Regex("($STREET ?$NUMBER) ?, ?($TOWN)(?= ?(?:\\n|[.;!?)](?: |\\n|$)|$))")
    private val entities = mapOf(
        "&auml;" to "ä", "&ouml;" to "ö", "&uuml;" to "ü", "&Auml;" to "Ä", "&Ouml;" to "Ö", "&Uuml;" to "Ü", "&szlig;" to "ß",
    )

    fun find(text: String): List<String> {
        var clean = text.take(60_000)
        entities.forEach { (from, to) -> clean = clean.replace(from, to) }
        clean = clean.replace('\u00a0', ' ').replace(Regex("[ \t\r]+"), " ").replace(Regex(" ?\n ?"), "\n")
        val full = withCode.findAll(clean).map { it.range.first to "${it.groupValues[1]}, ${it.groupValues[2]} ${it.groupValues[3]}" }
        val short = withoutCode.findAll(clean).map { it.range.first to "${it.groupValues[1]}, ${it.groupValues[2]}" }
        // In der Reihenfolge der Mail; höchstens fünf, damit eine Mail voller Adressen nichts flutet
        return (full + short).sortedBy { it.first }.map { it.second }.distinctBy { it.substringBefore(',').lowercase() }.take(MAX).toList()
    }
}
