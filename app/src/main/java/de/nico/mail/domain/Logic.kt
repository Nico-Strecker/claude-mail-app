package de.nico.mail.domain


/** Reine Logik ohne Android-Abhängigkeiten, damit sie testbar bleibt. */
object Categorize {
    private val social = listOf("facebook", "facebookmail", "instagram", "linkedin", "twitter", "x", "tiktok", "reddit", "discord", "discordapp", "xing", "snapchat", "pinterest")

    fun of(address: String, bulk: Boolean): String = decide(address, bulk).first

    /** Kategorie (leer = Relevant) und der Grund dafür; die erste zutreffende Prüfung gewinnt. */
    fun decide(address: String, bulk: Boolean): Pair<String, String> {
        val a = address.lowercase()
        val labels = a.substringAfter('@').split('.')
        val main = labels.getOrNull(labels.size - 2) ?: ""
        val local = a.substringBefore('@')
        return when {
            main in social -> "Social" to "„$main“ ist ein soziales Netzwerk"
            local.startsWith("newsletter") || local == "news" -> "Newsletter" to "Die Adresse beginnt mit „$local@“"
            local.startsWith("noreply") || local.startsWith("no-reply") || local.startsWith("notification") ->
                "Updates" to "Automatische Absenderadresse „$local@“"
            bulk -> "Werbung" to "Massenmail: trägt List-Unsubscribe oder Precedence: bulk"
            else -> "" to "Kein Netzwerk, keine automatische Adresse, keine Massenmail"
        }
    }
}

data class Info(val kind: String, val title: String, val value: String, val mail: Mail, val reason: String = "")

object Detect {
    private val codeHint = Regex("(?i)(code|passcode|\\bTAN\\b|\\bPIN\\b|verifizier|bestätigungs|einmal|verification|\\bOTP\\b)")
    private val codeValue = Regex("(?<![\\w.,/-])(\\d{3}[ -]\\d{3}|\\d{4,8})(?![\\w/-]|[.,]\\d)")
    private val date = Regex("(?<!\\d)([0-3]?\\d)\\.\\s?([01]?\\d)\\.(\\s?20\\d\\d)?(?!\\d)")

    // Im Betreff reicht das Wort; im Text nur eindeutige Wendungen, sonst schlägt jede Werbung an.
    // "per Handyrechnung" und Ähnliches ist eine Zahlart, keine Rechnung.
    private val billSubject = Regex("(?i)(?<!\\bper )(?<!\\bauf )(?<!\\bmit )(?<!\\büber )(?<![\\p{L}])[\\p{L}-]*(rechnung|invoice)(en|s)?(?![\\p{L}])|rechnungs(nummer|betrag)|\\binvoice\\b")
    private val billText = Regex(
        "(?i)\\b(deine|ihre|eine neue|your)\\s+(neue\\s+)?[\\p{L}-]{0,20}(rechnung|invoice)\\s+(ist|vom|für|steht|liegt|nr|über|is)\\b" +
            "|\\brechnungs(nummer|betrag|datum)\\b[^\\n]{0,20}\\d|\\binvoice (number|no\\.|#)",
    )
    private val parcelSubject = Regex("(?i)\\b(\\p{L}*paket\\p{L}*|sendung\\p{L}*|zustellung|lieferung|versendet|delivery|shipped)\\b")
    private val parcelText = Regex("(?i)\\b(dein|deine|ihr|ihre)\\s+(paket|sendung|bestellung|lieferung)\\s+(ist|wurde|kommt|wird)\\b")
    private val dateSubject = Regex("(?i)\\b(termin\\p{L}*|einladung|appointment)\\b")
    private val dateText = Regex("(?i)\\b(dein|ihr|unser) termin\\b|\\btermin am\\b")

    fun code(subject: String, text: String): String? {
        val all = "$subject\n$text"
        val hint = codeHint.find(all) ?: return null
        val window = all.substring(maxOf(0, hint.range.first - 80), minOf(all.length, hint.range.last + 160))
        return codeValue.findAll(window).map { it.value }.firstOrNull { !it.matches(Regex("20[2-4]\\d")) }
    }

    private fun why(subject: Regex, text: Regex, m: Mail): String? =
        subject.find(m.subject)?.let { "„${it.value.trim()}“ steht im Betreff" }
            ?: text.find(m.preview)?.let { "„${it.value.trim()}“ steht im Text" }

    /** Welche Hinweise diese Mail auslösen könnte, jeweils mit Begründung. Ohne Altersgrenze. */
    fun of(m: Mail): List<Info> = buildList {
        val all = m.subject + " " + m.preview
        code(m.subject, m.preview)?.let {
            add(Info("code", "Code · ${m.from}", it, m, "„${codeHint.find(all)?.value}“ und daneben die Zahl $it"))
        }
        why(parcelSubject, parcelText, m)?.let { add(Info("paket", "Paket · ${m.from}", date.find(all)?.value ?: "unterwegs", m, it)) }
        why(dateSubject, dateText, m)?.let { reason ->
            date.find(all)?.let { add(Info("termin", "Termin · ${m.from}", it.value, m, "$reason, dazu das Datum ${it.value}")) }
        }
        why(billSubject, billText, m)?.let { add(Info("rechnung", "Rechnung · ${m.from}", date.find(all)?.value ?: "neu", m, it)) }
    }

    private val maxAge = mapOf("code" to 6L, "paket" to 5 * 24L, "termin" to 14 * 24L, "rechnung" to 21 * 24L)

    /** Höchstens ein Hinweis je Art, aus den neuesten relevanten Mails. */
    fun infos(mails: List<Mail>, now: Long, hidden: Set<String> = emptySet()): List<Info> {
        val result = LinkedHashMap<String, Info>()
        for (m in mails.sortedByDescending { it.date }) {
            val age = now - m.date
            if (age >= 21 * 86_400_000L) break
            of(m).forEach { if (age < maxAge.getValue(it.kind) * 3_600_000L && "${it.kind}:${m.key}" !in hidden) result.getOrPut(it.kind) { it } }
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

enum class Risk { NONE, SUSPECT, DANGER }

data class Verdict(val risk: Risk, val reasons: List<String> = emptyList())

/** Zweite Spam-Prüfung neben dem Filter des Anbieters; läuft komplett auf dem Gerät. */
object Spam {
    private val free = setOf("gmail.com", "googlemail.com", "gmx.de", "gmx.net", "web.de", "outlook.com", "hotmail.com", "yahoo.com", "icloud.com", "t-online.de")
    private val cheapEndings = setOf("site", "top", "xyz", "click", "icu", "buzz", "shop", "online", "website", "space", "monster", "cfd", "sbs", "lol", "quest", "rest", "cyou", "bond", "gq", "tk", "ml", "cf")

    /** Domain und übergeordnete Domains, z. B. a.b.example.com, b.example.com, example.com. */
    fun candidates(address: String): List<String> {
        val labels = address.substringAfter('@', "").lowercase().split('.').filter { it.isNotEmpty() }
        return (0..labels.size - 2).map { labels.drop(it).joinToString(".") }.filter { it !in free }
    }

    fun looksRandom(label: String): Boolean = label.length >= 10 && !label.contains('-') && (
        label.count { it in "qxzjvy" } >= 4 ||
            Regex("[aeiou]{4}").containsMatchIn(label) ||
            Regex("[bcdfghjklmnpqrstvwxz]{6}").containsMatchIn(label) ||
            Regex("[a-z]\\d+[a-z]+\\d").containsMatchIn(label)
        )

    /** Die Punkte-Prüfungen einzeln, damit man nachsehen kann, was angeschlagen hat. */
    fun signals(m: Mail): List<Step> {
        val labels = m.fromAddress.substringAfter('@', "").lowercase().split('.')
        return listOf(
            Step("Dein Anbieter hält die Mail für Spam", m.serverSpam, 3),
            Step("Der Server durfte nicht für diese Domain senden (SPF)", m.spfFail, 2),
            Step("Ungewöhnliche Domain-Endung .${labels.last()}", labels.last() in cheapEndings, 2),
            Step("Die Domain sieht zufällig erzeugt aus", labels.dropLast(1).any(::looksRandom), 2),
        )
    }

    const val LIMIT = 3

    fun check(m: Mail, trusted: Boolean, listed: (String) -> Boolean): Verdict {
        val forged = "Der Absender ist vermutlich gefälscht (DMARC-Prüfung fehlgeschlagen)"
        if (m.dmarcFail) return Verdict(Risk.DANGER, listOf(forged))
        if (trusted) return Verdict(Risk.NONE)
        if (candidates(m.fromAddress).any(listed)) return Verdict(Risk.DANGER, listOf("Die Absender-Domain steht auf einer Phishing-Liste"))

        val hits = signals(m).filter { it.hit }
        var score = hits.sumOf { it.points }
        val reasons = hits.map { it.title }.toMutableList()
        if (m.from.equals(m.fromAddress, true) && score > 0) {
            score += 1
            reasons += "Kein Absendername"
        }
        return if (score >= LIMIT) Verdict(Risk.SUSPECT, reasons) else Verdict(Risk.NONE)
    }
}

data class Step(val title: String, val hit: Boolean, val points: Int = 0)

object Events {
    private val word = Regex("(?i)termin|einladung|veranstaltung|meeting|besprechung|appointment|reservierung|buchung|webinar|konzert|invitation")
    private val whenever = Regex(
        "(?i)(?<!\\d)[0-3]?\\d\\.\\s?[01]?\\d\\.|\\d{1,2}([:.]\\d\\d)?\\s?uhr|\\d{1,2}\\.?\\s(januar|februar|märz|april|mai|juni|juli|august|september|oktober|november|dezember)",
    )

    /** Kalender nur anbieten, wenn die Mail nach einem Termin aussieht. */
    fun looksLikeEvent(subject: String, text: String): Boolean {
        val all = subject + "\n" + text.take(5000)
        return word.containsMatchIn(all) && whenever.containsMatchIn(all)
    }
}

/** Wo man nach dem Logo eines Absenders sucht. */
object LogoSources {
    // Private Postfach-Anbieter: deren Logo sagt nichts über den Absender
    private val free = setOf(
        "gmail.com", "googlemail.com", "gmx.de", "gmx.net", "gmx.at", "gmx.ch", "gmx.com", "web.de", "outlook.com", "outlook.de",
        "hotmail.com", "hotmail.de", "live.com", "live.de", "msn.com", "yahoo.com", "yahoo.de", "icloud.com", "me.com", "mac.com",
        "t-online.de", "freenet.de", "posteo.de", "mail.de", "email.de", "arcor.de", "aol.com", "aol.de", "online.de", "mailbox.org",
        "proton.me", "protonmail.com", "vodafone.de", "kabelmail.de",
    )
    private val suffixes = setOf("co.uk", "org.uk", "com.au", "co.at", "or.at", "co.jp", "com.br", "co.nz", "com.tr")

    /** support.check24.de -> [support.check24.de, check24.de] */
    fun domains(address: String): List<String> {
        val domain = address.substringAfter('@', "").lowercase()
        if (!domain.matches(Regex("[a-z0-9.-]+\\.[a-z]{2,}")) || domain in free) return emptyList()
        val labels = domain.split('.')
        return (0..labels.size - 2).map { labels.drop(it).joinToString(".") }.filter { it !in suffixes && it !in free }
    }

    /** Symbole aus dem HTML einer Webseite, große zuerst; nur https. */
    fun links(html: String, base: String): List<String> =
        Regex("(?i)<link\\s[^>]*>").findAll(html).map { it.value }.mapNotNull { tag ->
            fun attribute(name: String) =
                Regex("(?i)\\b$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))").find(tag)
                    ?.let { m -> m.groupValues.drop(2).firstOrNull { it.isNotEmpty() } }
            val rel = attribute("rel")?.lowercase() ?: return@mapNotNull null
            val href = attribute("href") ?: return@mapNotNull null
            if ("icon" !in rel || "mask-icon" in rel) return@mapNotNull null
            val vector = href.substringBefore('?').endsWith(".svg", true)
            val url = runCatching { java.net.URI(base).resolve(href.trim().replace(" ", "%20")).toString() }.getOrNull()
            val size = attribute("sizes")?.substringBefore('x')?.toIntOrNull() ?: if ("apple" in rel) 180 else if (vector) 100 else 32
            url?.takeIf { it.startsWith("https://") }?.let { it to size }
        }.sortedByDescending { it.second }.map { it.first }.distinct().take(4).toList()
}

/** Regeln: eine Mail passt, wenn in irgendeiner Gruppe (ODER) alle Bedingungen (UND) zutreffen. */
object Rules {
    fun hits(rules: List<Rule>, mails: List<Mail>, done: Set<String>): List<Mail> =
        if (rules.isEmpty()) emptyList()
        else mails.filter { m -> m.unread && m.box == Mailbox.INBOX && m.key !in done && rules.any { it.matches(m) } }
}

/** Such-Filter; leere Felder zählen nicht. */
data class SearchQuery(
    val text: String = "",
    val from: String = "",
    val subject: String = "",
    val body: String = "",
    val unread: Boolean = false,
    val attachment: Boolean = false,
    val since: Long = 0,
) {
    val isEmpty get() = text.isBlank() && from.isBlank() && subject.isBlank() && body.isBlank() && !unread && !attachment && since == 0L

    /** Was sich immer am Gerät prüfen lässt. */
    fun accepts(m: Mail) = (!unread || m.unread) && (!attachment || m.hasAttachment) && m.date >= since

    /** Sofort-Treffer aus den schon geladenen Mails, bevor der Server antwortet. */
    fun matchesLocally(m: Mail): Boolean {
        fun has(value: String, vararg where: String) = value.isBlank() || where.any { it.contains(value.trim(), true) }
        return accepts(m) && has(text, m.from, m.fromAddress, m.subject, m.preview) &&
            has(from, m.from, m.fromAddress) && has(subject, m.subject) && has(body, m.preview)
    }
}

/** Breite, für die eine Mail gebaut ist, damit sie verkleinert statt abgeschnitten wird. */
object Layout {
    private val tag = Regex("(?i)<(table|td|div|img)\\b[^>]*>")
    private val width = Regex("(?i)(?<![\\w-])(?:min-)?width\\s*[:=]\\s*[\"']?\\s*(\\d{3,4})(?![\\d%.])")

    fun fixedWidth(html: String): Int? =
        tag.findAll(html).flatMap { width.findAll(it.value) }.mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in 361..1000 }.maxOrNull()
}

/** Zu welchem Anbieter ein Konto gehört (für das Logo). */
fun providerDomain(email: String): String {
    val domain = email.substringAfter('@').lowercase()
    return when {
        domain == "gmail.com" || domain == "googlemail.com" -> "google.com"
        domain.startsWith("gmx.") -> "gmx.net"
        domain.startsWith("hotmail.") || domain.startsWith("outlook.") || domain.startsWith("live.") -> "outlook.com"
        else -> domain
    }
}

/** Schutz beim Laden fremder Bilder. */
object Safety {
    /**
     * SVG-Symbole werden nur zu einem Bild gerechnet, nie ausgeführt. Trotzdem abgelehnt: eigene
     * Entitäten, eingebettete Bilder und massenhaft wiederholte Teile, die das Handy lahmlegen könnten.
     */
    fun isSvg(b: ByteArray): Boolean {
        if (b.isEmpty() || b.size > 200_000 || b.any { it == 0.toByte() }) return false
        val text = String(b).removePrefix("\uFEFF").trimStart()
        if (!(text.startsWith("<svg") || text.startsWith("<?xml") || text.startsWith("<!--") || text.startsWith("<!DOCTYPE svg"))) return false
        return "<svg" in text && "<!ENTITY" !in text && "<image" !in text && text.split("<use").size <= 20
    }

    /** Nur echte Rasterbilder (PNG, ICO, JPEG, GIF, WEBP, BMP); nie SVG oder HTML. */
    fun isRaster(b: ByteArray): Boolean {
        fun starts(vararg magic: Int) = b.size > magic.size && magic.indices.all { b[it] == magic[it].toByte() }
        return starts(0x89, 0x50, 0x4E, 0x47) || starts(0, 0, 1, 0) || starts(0xFF, 0xD8, 0xFF) || starts(0x47, 0x49, 0x46, 0x38) ||
            starts(0x42, 0x4D) || (starts(0x52, 0x49, 0x46, 0x46) && b.size > 12 && String(b, 8, 4) == "WEBP")
    }

    /** Keine Adressen im eigenen Netz: ein Link darf nicht den Router oder das Handy selbst ansprechen. */
    fun isPublic(a: java.net.InetAddress): Boolean {
        val b = a.address
        val uniqueLocal = b.size == 16 && (b[0].toInt() and 0xFE) == 0xFC
        val carrier = b.size == 4 && b[0].toInt() == 100 && (b[1].toInt() and 0xC0) == 64
        return !(a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress || a.isAnyLocalAddress || a.isMulticastAddress || uniqueLocal || carrier)
    }
}

enum class SortMode(val label: String) {
    NEWEST("Neueste zuerst"), OLDEST("Älteste zuerst"), LARGEST("Größte zuerst"), SENDER("Nach Absender");

    fun apply(list: List<Mail>) = when (this) {
        NEWEST -> list
        OLDEST -> list.asReversed()
        LARGEST -> list.sortedByDescending { it.size }
        SENDER -> list.sortedBy { Letters.key(it.from) }
    }
}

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

    /** Erste Stelle in der sortierten Liste mit diesen Anfangsbuchstaben. */
    fun find(keys: List<String>, first: Char, second: Char?): Int =
        keys.indexOfFirst { bucket(it.getOrNull(0)) == first && (second == null || bucket(it.getOrNull(1)) == second) }
}

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(java.util.Locale.GERMANY, "%.1f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(java.util.Locale.GERMANY, "%.1f MB", bytes / (1L shl 20).toDouble())
    else -> "${bytes / 1024} KB"
}

/** Technische Verbindungsfehler in verständliches Deutsch. */
fun friendly(text: String?): String {
    if (text.isNullOrBlank()) return "Unbekannter Fehler"
    val host = Regex("connect to host, port: ([^,;\\s]+)").find(text)?.groupValues?.get(1)
    if (host != null) return text.substringBefore("Couldn't connect") + "Keine Verbindung zu $host"
    return text
}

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
