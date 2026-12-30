package de.nico.mail.calendar.domain

import de.nico.mail.folder.domain.Ticker

/** Termine für die Ticker-Leiste. */
object Agenda {
    /** Unter welchem Tag steht der Termin? Ganztägige in UTC gelesen, laufende mehrtägige unter heute. */
    fun day(begin: Long, allDay: Boolean, today: java.time.LocalDate, zone: java.time.ZoneId): java.time.LocalDate =
        maxOf(java.time.Instant.ofEpochMilli(begin).atZone(if (allDay) java.time.ZoneOffset.UTC else zone).toLocalDate(), today)

    /** Kommen alle Suchwörter in Titel, Ort oder Kalender vor? Tippfehler werden verziehen. */
    fun found(query: String, text: String): Boolean {
        val words = de.nico.mail.email.domain.MailIndex.words(text)
        val wanted = de.nico.mail.email.domain.MailIndex.words(query)
        return wanted.isNotEmpty() && wanted.all { w ->
            words.any { w in it } || w.length >= 4 && words.any { de.nico.mail.email.domain.MailIndex.close(w, it, 1) }
        }
    }

    /** „in 25 Min.“ oder „läuft“ für den nächsten Termin; sonst nichts. */
    fun soon(begin: Long, end: Long, now: Long): String? {
        val minutes = (begin - now + 59_999) / 60_000
        return when {
            now in begin until end -> "läuft"
            minutes in 1..59 -> "in $minutes Min."
            minutes in 60..(12 * 60) -> "in ${(minutes + 30) / 60} Std."
            else -> null
        }
    }

    /** Liegt der Termin heute und ist noch nicht vorbei? Ganztägige speichert Android als UTC-Mitternacht. */
    fun pending(begin: Long, end: Long, allDay: Boolean, now: Long, zone: java.time.ZoneId): Boolean {
        fun date(time: Long, at: java.time.ZoneId) = java.time.Instant.ofEpochMilli(time).atZone(at).toLocalDate()
        val today = date(now, zone)
        if (!allDay) return end > now && date(begin, zone) <= today
        val utc = java.time.ZoneOffset.UTC
        return date(begin, utc) <= today && today < date(end, utc)
    }
}
