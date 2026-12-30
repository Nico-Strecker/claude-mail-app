package de.nico.mail.email.domain

import kotlin.math.pow

/**
 * Wie oft an wen geschrieben wurde. Alte Nutzung verblasst: Nach [HALF_LIFE] zählt ein Senden nur
 * noch halb, so überholt eine neue Adresse bald eine früher oft genutzte.
 */
object Recipients {
    data class Use(val score: Double, val last: Long)

    private const val HALF_LIFE = 60L * 86_400_000
    private val address = Regex("[^\\s<>,;\"]+@[^\\s<>,;\"]+\\.[^\\s<>,;\"]+")

    fun score(use: Use, now: Long) = use.score * 0.5.pow((now - use.last).coerceAtLeast(0).toDouble() / HALF_LIFE)

    fun add(history: Map<String, Use>, fields: String, now: Long): Map<String, Use> {
        val next = history.toMutableMap()
        address.findAll(fields).map { it.value.lowercase() }.distinct().forEach { a ->
            next[a] = Use((next[a]?.let { score(it, now) } ?: 0.0) + 1, now)
        }
        return next
    }

    /** Das Stück, das gerade getippt wird (hinter dem letzten Komma). */
    fun typing(field: String) = field.substringAfterLast(',').substringAfterLast(';').trim()

    /** Zuerst die bewährten Adressen, dahinter [others] (z. B. Absender eigener Mails). */
    fun suggest(history: Map<String, Use>, others: List<String>, field: String, now: Long, limit: Int = 4): List<String> {
        val part = typing(field)
        if (part.isEmpty()) return emptyList()
        val taken = address.findAll(field).map { it.value.lowercase() }.toSet()
        val known = history.entries.sortedByDescending { score(it.value, now) }.map { it.key }
        return (known + others).distinct().filter { it.contains(part, true) && it !in taken }.take(limit)
    }

    /** Fertige Empfänger und das noch Getippte; ohne [editing] ist auch das letzte Stück fertig. */
    fun parts(field: String, editing: Boolean): Pair<List<String>, String> {
        val cut = maxOf(field.lastIndexOf(','), field.lastIndexOf(';'))
        val done = (if (editing) field.take(cut + 1) else field).split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        return done to (if (editing) field.substring(cut + 1).trimStart() else "")
    }

    /** Neuer Feldinhalt: Komma, Semikolon oder Leerzeichen hinter einer Adresse schließen sie ab. */
    fun type(done: List<String>, input: String): String {
        val head = done.joinToString("") { "$it, " }
        val closed = input.length > 1 && input.last() in ",; " && '@' in input
        return head + if (closed) "${input.dropLast(1).trim()}, " else input
    }

    fun complete(field: String, pick: String): String {
        val cut = maxOf(field.lastIndexOf(','), field.lastIndexOf(';'))
        return (if (cut < 0) "" else field.substring(0, cut + 1) + " ") + pick + ", "
    }
}
