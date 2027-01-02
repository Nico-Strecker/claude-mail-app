package de.nico.mail.maillist.domain

import de.nico.mail.core.model.Mail

enum class SortMode(val label: String) {
    NEWEST("Neueste zuerst"), OLDEST("Älteste zuerst"), LARGEST("Größte zuerst"), SENDER("Nach Absender");

    fun apply(list: List<Mail>) = when (this) {
        NEWEST -> list
        OLDEST -> list.asReversed()
        LARGEST -> list.sortedByDescending { it.size }
        SENDER -> list.sortedBy { Letters.key(it.from) }
    }
}

/** Anfangsbuchstaben für die Laufleiste; passt genau zur Sortierung nach Absender. */
object Letters {
    /** "\"Ärzte Team\"" -> "arzte team" */
    fun key(name: String): String = name.lowercase()
        .replace("ä", "a").replace("ö", "o").replace("ü", "u").replace("ß", "ss")
        .dropWhile { !it.isLetterOrDigit() }

    private fun bucket(c: Char?) = when {
        c == null || c == ' ' -> '·'
        c in 'a'..'z' -> c.uppercaseChar()
        else -> '#'
    }

    /** Die vorkommenden Zeichen an der Stelle hinter [prefix] (leer = erster Buchstabe). */
    fun at(keys: List<String>, prefix: String): List<Char> =
        keys.filter { prefix.isEmpty() || bucket(it.getOrNull(0)) == prefix[0] }
            .map { bucket(it.getOrNull(prefix.length)) }.distinct()

    fun initial(name: String): Char = bucket(key(name).getOrNull(0))

    /** Erste Stelle in der sortierten Liste mit diesen Anfangsbuchstaben. */
    fun find(keys: List<String>, first: Char, second: Char?): Int =
        keys.indexOfFirst { bucket(it.getOrNull(0)) == first && (second == null || bucket(it.getOrNull(1)) == second) }
}
