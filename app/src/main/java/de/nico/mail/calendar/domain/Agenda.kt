package de.nico.mail.calendar.domain

import de.nico.mail.folder.domain.Ticker

/** Termine für die Ticker-Leiste. */
object Agenda {
    /** Liegt der Termin heute und ist noch nicht vorbei? Ganztägige speichert Android als UTC-Mitternacht. */
    fun pending(begin: Long, end: Long, allDay: Boolean, now: Long, zone: java.time.ZoneId): Boolean {
        fun date(time: Long, at: java.time.ZoneId) = java.time.Instant.ofEpochMilli(time).atZone(at).toLocalDate()
        val today = date(now, zone)
        if (!allDay) return end > now && date(begin, zone) <= today
        val utc = java.time.ZoneOffset.UTC
        return date(begin, utc) <= today && today < date(end, utc)
    }
}
