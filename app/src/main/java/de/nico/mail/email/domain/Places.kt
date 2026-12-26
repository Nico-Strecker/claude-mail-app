package de.nico.mail.email.domain

/** Postanschriften in Mailtexten: Straße mit Hausnummer, Postleitzahl und Ort. */
object Places {
    private const val SUFFIX = "(?:[Ss]tra(?:ße|sse)|[Ss]tr\\.|[Ww]eg|[Gg]asse|[Pp]latz|[Aa]llee|[Rr]ing|[Dd]amm|[Uu]fer|[Hh]of|[Mm]arkt|[Gg]raben|[Cc]haussee|[Ss]teig|[Pp]fad)"
    private const val WORD = "(?:[A-ZÄÖÜ][\\wäöüÄÖÜß.\\-]*|der|den|dem)"
    // "Hauptstraße 5", "Berliner Allee 12a" oder "Am Anger 3"
    private const val STREET = "(?:(?=[A-ZÄÖÜ])(?:$WORD ){0,3}[A-Za-zÄÖÜäöüß\\-]*$SUFFIX|(?:Am|An|Im|Zum|Zur|Auf) (?:$WORD ){0,2}[A-ZÄÖÜ][a-zäöüß\\-]+)"
    private val pattern = Regex(
        "($STREET ?\\d{1,4}(?: ?[a-z](?![a-zäöü]))?(?: ?[-/] ?\\d{1,4})?) ?(?:[,|·•–]|\\n)[ \\n]*(?:D-|DE-)?(\\d{5}) " +
            "([A-ZÄÖÜ][\\wäöüß\\-]+(?: (?:am|an der|a\\.d\\.|i\\.d\\.|im|bei|ob der) [A-ZÄÖÜ][\\wäöüß.\\-]*)?)",
    )
    private val entities = mapOf(
        "&auml;" to "ä", "&ouml;" to "ö", "&uuml;" to "ü", "&Auml;" to "Ä", "&Ouml;" to "Ö", "&Uuml;" to "Ü", "&szlig;" to "ß",
    )

    fun find(text: String): List<String> {
        var clean = text.take(60_000)
        entities.forEach { (from, to) -> clean = clean.replace(from, to) }
        clean = clean.replace('\u00a0', ' ').replace(Regex("[ \t\r]+"), " ").replace(Regex(" ?\n ?"), "\n")
        return pattern.findAll(clean).map { "${it.groupValues[1]}, ${it.groupValues[2]} ${it.groupValues[3]}" }
            .distinct().take(2).toList()
    }
}
