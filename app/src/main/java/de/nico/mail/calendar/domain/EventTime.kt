package de.nico.mail.calendar.domain

import de.nico.mail.core.model.Mail
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Der Termin, den eine Mail nennt. [reason] sagt, aus welchen Stellen er stammt. */
data class Slot(val date: LocalDate, val from: LocalTime?, val to: LocalTime?, val reason: String) {
    val allDay get() = from == null

    /** Beginn und Ende in Millisekunden, so wie die Kalender-App sie erwartet. */
    fun millis(zone: ZoneId): Pair<Long, Long> {
        if (from == null) {
            // Ganztägige Termine zählen in UTC
            val start = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            return start to start + 86_400_000L
        }
        val start = date.atTime(from).atZone(zone).toInstant().toEpochMilli()
        val end = to?.let { date.atTime(it).atZone(zone).toInstant().toEpochMilli() }
        return start to if (end != null && end > start) end else start + 3_600_000L
    }
}

/** Liest Datum und Uhrzeit aus dem Mailtext; "heute" und "morgen" zählen ab dem Tag der Mail. */
object EventTime {
    private const val MONTHS = "januar|februar|märz|april|mai|juni|juli|august|september|oktober|november|dezember"
    private val dates = Regex(
        "(?i)\\b(heute|morgen(?!s)|übermorgen|today|tomorrow)\\b" +
            "|(?<![\\d.])([0-3]?\\d)\\.\\s?(1[0-2]|0?[1-9])\\.(?:\\s?(20\\d\\d|\\d\\d(?![\\d:])))?" +
            "|(?<!\\d)([0-3]?\\d)\\.?\\s($MONTHS)(?:\\s(20\\d\\d))?",
    )
    private const val CLOCK = "([01]?\\d|2[0-3])(?:[:.]([0-5]\\d))?"
    private val range = Regex("(?i)(?<![\\d.:])$CLOCK\\s?(?:uhr\\s?)?(?:-|–|—|bis|und|to)\\s?$CLOCK\\s?(?:uhr|h\\b)")
    private val clockRange = Regex("(?<![\\d.:])([01]?\\d|2[0-3]):([0-5]\\d)\\s?(?:-|–|—|bis)\\s?([01]?\\d|2[0-3]):([0-5]\\d)")
    private val single = Regex("(?i)(?<![\\d.:])$CLOCK\\s?uhr|\\b(?:um|at)\\s([01]?\\d|2[0-3]):([0-5]\\d)")

    private class Found<T>(val at: Int, val value: T, val text: String)

    fun find(text: String, mailDay: LocalDate): Slot? {
        val clean = text.take(20_000).replace('\u00a0', ' ').replace(Regex("\\s+"), " ")
        val days = dates.findAll(clean).mapNotNull { m -> date(m, mailDay)?.let { Found(m.range.first, it, m.value) } }
            // Vergangenes (Bestell- oder Rechnungsdatum) ist kein Termin
            .filter { !it.value.isBefore(mailDay) }.toList()
        val spans = (range.findAll(clean) + clockRange.findAll(clean)).map {
            Found(it.range.first, time(it.groupValues[1], it.groupValues[2]) to time(it.groupValues[3], it.groupValues[4]), it.value)
        }.toList()
        val points = single.findAll(clean).map {
            val (h, min) = if (it.groupValues[1].isNotEmpty()) it.groupValues[1] to it.groupValues[2] else it.groupValues[3] to it.groupValues[4]
            Found(it.range.first, time(h, min) to null as LocalTime?, it.value)
        }.filter { p -> spans.none { p.at in it.at until it.at + it.text.length } }.toList()
        val times = spans.map { Found(it.at, it.value.first to it.value.second as LocalTime?, it.text) }.ifEmpty { points }

        // Am sichersten: Datum und Uhrzeit stehen beieinander
        val pair = days.flatMap { d -> times.map { d to it } }.filter { (d, t) -> kotlin.math.abs(d.at - t.at) < 80 }
            .minByOrNull { (d, t) -> d.at + t.at }
        val day = pair?.first ?: days.firstOrNull()
        val time = pair?.second ?: times.firstOrNull()
        if (day == null && time == null) return null
        return Slot(
            day?.value ?: mailDay, time?.value?.first, time?.value?.second,
            listOfNotNull(
                day?.let { "Datum aus „${it.text.trim()}“" } ?: "kein Datum genannt, also der Tag der Mail",
                time?.let { "Uhrzeit aus „${it.text.trim()}“" } ?: "keine Uhrzeit, also ganztägig",
            ).joinToString(", "),
        )
    }

    private fun time(hour: String, minute: String) = LocalTime.of(hour.toInt(), minute.ifEmpty { "0" }.toInt())

    private fun date(m: MatchResult, mailDay: LocalDate): LocalDate? {
        val g = m.groupValues
        if (g[1].isNotEmpty()) return mailDay.plusDays(
            when (g[1].lowercase()) { "heute", "today" -> 0L; "übermorgen" -> 2L; else -> 1L },
        )
        val named = g[5].isNotEmpty()
        val day = (if (named) g[5] else g[2]).toInt()
        val month = if (named) MONTHS.split('|').indexOf(g[6].lowercase()) + 1 else g[3].toInt()
        val year = (if (named) g[7] else g[4]).toIntOrNull()?.let { if (it < 100) 2000 + it else it }
        return runCatching {
            if (year != null) LocalDate.of(year, month, day)
            else LocalDate.of(mailDay.year, month, day).let { if (it.isBefore(mailDay.minusDays(60))) it.plusYears(1) else it }
        }.getOrNull()
    }
}
