package de.nico.mail.email.domain

/** Jemand, dem man schreiben kann: aus dem Verlauf des Schreibens und den Absendern der Mails. */
data class Contact(val name: String, val address: String, val automatic: Boolean = false)

object Addresses {
    private val asked = Regex("\\b(e-?)?mail[- ]?(adresse|address)\\b|\\bmailadresse\\b", RegexOption.IGNORE_CASE)
    private val filler = setOf(
        "was", "ist", "die", "der", "das", "den", "dem", "des", "von", "vom", "mir", "mich", "gib", "such", "suche", "sag", "zeig", "find", "finde",
        "wie", "lautet", "heißt", "raus", "heraus", "bitte", "mal", "eine", "einer", "und", "für", "ich", "brauche", "hat", "welche", "hast", "du",
        "kannst", "suchen", "finden", "raussuchen", "email", "mail", "adresse", "zu",
    )

    /** Die gesuchte Person, wenn nach einer Mail-Adresse gefragt wird; sonst null. */
    fun asked(question: String): String? {
        if (!asked.containsMatchIn(question)) return null
        return asked.replace(question, " ").split(Regex("[^\\p{L}\\p{N}&.-]+")).map { it.trim('.', '-') }
            .filter { it.length > 1 && it.lowercase() !in filler }.joinToString(" ").ifEmpty { null }
    }

    /** Ein im Wunsch genannter Bekannter, auch klein geschrieben und ohne "an": "schreib chiara …". */
    fun named(contacts: List<Contact>, text: String): String {
        val first = contacts.filterNot { it.automatic }.flatMap { it.name.split(' ') }.filter { it.length > 2 }.associateBy { it.lowercase() }
        return text.split(Regex("[^\\p{L}]+")).firstNotNullOfOrNull { first[it.lowercase()] }.orEmpty()
    }

    /** Alle Wörter müssen in Name oder Adresse stehen; Menschen vor automatischen Absendern. */
    fun find(contacts: List<Contact>, query: String, limit: Int = 6): List<Contact> {
        val words = query.lowercase().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
        return contacts.filter { c -> words.all { it in c.name.lowercase() || it in c.address.lowercase() } }
            .sortedBy { it.automatic }.take(limit)
    }
}
