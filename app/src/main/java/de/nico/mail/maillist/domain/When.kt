package de.nico.mail.maillist.domain

/** Kurze Zeitangaben und Gruppen wie in Outlook. */
object When {
    // Einmal gebaut: die Gruppierung läuft bei tausenden Mails
    private val month = java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.GERMANY)
    private fun day(time: Long, zone: java.time.ZoneId) = java.time.Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

    fun group(time: Long, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val date = day(time, zone)
        val today = day(now, zone)
        return when {
            !date.isBefore(today) -> "Heute"
            date == today.minusDays(1) -> "Gestern"
            date.isAfter(today.minusDays(7)) -> "Letzte 7 Tage"
            date.year == today.year && date.month == today.month -> "Diesen Monat"
            else -> date.format(month)
        }
    }

    fun short(time: Long, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val date = day(time, zone)
        val today = day(now, zone)
        val pattern = when {
            !date.isBefore(today) -> "HH:mm"
            date.isAfter(today.minusDays(7)) -> "EEE"
            date.year == today.year -> "d. MMM"
            else -> "dd.MM.yy"
        }
        return java.time.Instant.ofEpochMilli(time).atZone(zone)
            .format(java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale.GERMANY))
    }
}
