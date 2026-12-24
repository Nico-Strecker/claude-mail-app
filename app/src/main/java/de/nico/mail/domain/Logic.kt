package de.nico.mail.domain


/** Reine Logik ohne Android-Abhängigkeiten, damit sie testbar bleibt. */
object Categorize {
    private val social = listOf("facebook", "facebookmail", "instagram", "linkedin", "twitter", "x", "tiktok", "reddit", "discord", "discordapp", "xing", "snapchat", "pinterest")

    fun of(address: String, bulk: Boolean): String {
        val a = address.lowercase()
        val labels = a.substringAfter('@').split('.')
        val main = labels.getOrNull(labels.size - 2) ?: ""
        val local = a.substringBefore('@')
        return when {
            main in social -> "Social"
            local.startsWith("newsletter") || local == "news" -> "Newsletter"
            local.startsWith("noreply") || local.startsWith("no-reply") || local.startsWith("notification") -> "Updates"
            bulk -> "Werbung"
            else -> ""
        }
    }
}

data class Info(val kind: String, val title: String, val value: String, val mail: Mail)

object Detect {
    private val codeHint = Regex("(?i)(code|passcode|\\bTAN\\b|\\bPIN\\b|verifizier|bestätigungs|einmal|verification|\\bOTP\\b)")
    private val codeValue = Regex("(?<![\\w.,/-])(\\d{3}[ -]\\d{3}|\\d{4,8})(?![\\w/-]|[.,]\\d)")
    private val date = Regex("(?<!\\d)([0-3]?\\d)\\.\\s?([01]?\\d)\\.(\\s?20\\d\\d)?(?!\\d)")

    fun code(subject: String, text: String): String? {
        val all = "$subject\n$text"
        val hint = codeHint.find(all) ?: return null
        val window = all.substring(maxOf(0, hint.range.first - 80), minOf(all.length, hint.range.last + 160))
        return codeValue.findAll(window).map { it.value }.firstOrNull { !it.matches(Regex("20[2-4]\\d")) }
    }

    /** Höchstens ein Hinweis je Art, aus den neuesten relevanten Mails. */
    fun infos(mails: List<Mail>, now: Long): List<Info> {
        val day = 86_400_000L
        val result = LinkedHashMap<String, Info>()
        for (m in mails.sortedByDescending { it.date }) {
            val age = now - m.date
            val text = m.subject + " " + m.preview
            if (age < day / 4) code(m.subject, m.preview)?.let { result.getOrPut("code") { Info("code", "Code · ${m.from}", it, m) } }
            if (age < 5 * day && Regex("(?i)paket|sendung|zustellung|lieferung|delivery|versendet").containsMatchIn(text)) {
                result.getOrPut("paket") { Info("paket", "Paket · ${m.from}", date.find(text)?.value ?: "unterwegs", m) }
            }
            if (age < 14 * day && Regex("(?i)termin|einladung|appointment").containsMatchIn(text)) {
                date.find(text)?.let { d -> result.getOrPut("termin") { Info("termin", "Termin · ${m.from}", d.value, m) } }
            }
            if (age < 21 * day && Regex("(?i)rechnung|invoice|abrechnung").containsMatchIn(text)) {
                result.getOrPut("rechnung") { Info("rechnung", "Rechnung · ${m.from}", date.find(text)?.value ?: "neu", m) }
            }
        }
        return result.values.toList()
    }
}

data class Count(val name: String, val new: Int, val unread: Int, val mode: TickerMode)
data class Tick(val folder: String, val text: String)

object Ticker {
    fun counts(folders: List<Folder>, mails: List<Mail>, since: Long): List<Count> =
        folders.filter { it.ticker != TickerMode.NONE }.sortedBy { it.name.lowercase() }.map { f ->
            val hits = mails.filter(f::matches)
            Count(f.name, hits.count { it.date >= since }, hits.count { it.unread }, f.ticker)
        }

    /** Wechselt zwischen "neu" und "ungelesen", nur wenn die Zahl über null liegt. */
    fun ticks(counts: List<Count>): List<Tick> = counts.flatMap {
        listOfNotNull(
            if (it.new > 0 && it.mode != TickerMode.UNREAD) Tick(it.name, "${it.new} neu") else null,
            if (it.unread > 0 && it.mode != TickerMode.NEW) Tick(it.name, "${it.unread} ungelesen") else null,
        )
    }
}

object Html {
    private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Text nach HTML; [images] ersetzt Marken wie [Bild: name] durch eingebettete cid-Bilder. */
    fun of(text: String, images: Map<String, String>): String =
        images.entries.fold(escape(text).replace("\n", "<br>")) { html, (name, cid) ->
            html.replace(escape("[Bild: $name]"), "<img src=\"cid:$cid\" style=\"max-width:100%\">")
        }
}

object Unsubscribe {
    fun https(header: String?) = header?.let { Regex("<(https://[^>\\s]+)>").find(it)?.groupValues?.get(1) }
    fun mailto(header: String?) = header?.let { Regex("<mailto:([^>?\\s]+)").find(it)?.groupValues?.get(1) }
}

/** Dateinamen aus Mails sind nicht vertrauenswürdig (Pfad-Tricks). */
fun safeName(name: String): String =
    name.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[^\\p{L}\\p{N} ._-]"), "_")
        .trim().trimStart('.').takeLast(100).ifEmpty { "anhang" }

/** Kurze Zeitangaben und Gruppen wie in Outlook. */
object When {
    private fun day(time: Long, zone: java.time.ZoneId) = java.time.Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

    fun group(time: Long, now: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val date = day(time, zone)
        val today = day(now, zone)
        return when {
            !date.isBefore(today) -> "Heute"
            date == today.minusDays(1) -> "Gestern"
            date.isAfter(today.minusDays(7)) -> "Letzte 7 Tage"
            date.year == today.year && date.month == today.month -> "Diesen Monat"
            else -> date.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.GERMANY))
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
