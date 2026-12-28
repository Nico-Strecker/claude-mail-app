package de.nico.mail.core.domain

import de.nico.mail.core.model.Mail

data class Info(val kind: String, val title: String, val value: String, val mail: Mail, val reason: String = "")

object Detect {
    private val codeHint = Regex("(?i)(code|passcode|\\bTAN\\b|\\bPIN\\b|verifizier|bestätigungs|einmal|verification|\\bOTP\\b)")
    private val codeValue = Regex("(?<![\\w.,/-])(\\d{3}[ -]\\d{3}|\\d{4,8})(?![\\w/-]|[.,]\\d)")
    private val announced = Regex("(?i)(?:code|passcode|\\bTAN\\b|\\bPIN\\b|\\bOTP\\b)[^:]{0,140}:\\s*(\\d{3}[ -]\\d{3}|\\d{4,8})(?![\\w/-]|[.,]\\d)")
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

    // "482913 – Anmelden bei …": die Zahl steht vorn im Betreff, das Wort "Code" nur im HTML der Mail
    private val loginSubject = Regex("(?i)anmeld|log[ -]?in|sign[ -]?in|verifi")
    private val leading = Regex("^\\W{0,3}(\\d{4,8})(?![\\w/-]|[.,]\\d)")
    private val year = Regex("20[2-4]\\d")

    fun code(subject: String, text: String): String? {
        if (loginSubject.containsMatchIn(subject)) {
            leading.find(subject)?.groupValues?.get(1)?.takeIf { !it.matches(year) }?.let { return it }
        }
        val all = "$subject\n$text"
        // "one-time code to log in to your account: 069173": Wort, Satz, Doppelpunkt, Zahl
        announced.findAll(all).map { it.groupValues[1] }.firstOrNull { !it.matches(year) }?.let { return it }
        val hint = codeHint.find(all) ?: return null
        val window = all.substring(maxOf(0, hint.range.first - 80), minOf(all.length, hint.range.last + 160))
        return codeValue.findAll(window).map { it.value }.firstOrNull { !it.matches(year) }
    }

    private fun why(subject: Regex, text: Regex, m: Mail): String? =
        subject.find(m.subject)?.let { "„${it.value.trim()}“ steht im Betreff" }
            ?: text.find(m.preview)?.let { "„${it.value.trim()}“ steht im Text" }

    /** Welche Hinweise diese Mail auslösen könnte, jeweils mit Begründung. Ohne Altersgrenze. */
    fun of(m: Mail): List<Info> = buildList {
        val all = m.subject + " " + m.preview
        code(m.subject, m.preview)?.let {
            add(Info("code", "Code · ${m.from}", it, m, "„${(codeHint.find(all) ?: loginSubject.find(all))?.value}“ und daneben die Zahl $it"))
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
            // Einen Anmeldecode braucht man sofort, egal wo die Mail einsortiert ist
            val sorted = m.relevant || m.category == "Updates"
            of(m).forEach { if ((sorted || it.kind == "code") && age < maxAge.getValue(it.kind) * 3_600_000L && "${it.kind}:${m.key}" !in hidden) result.getOrPut(it.kind) { it } }
        }
        return result.values.toList()
    }
}

object Events {
    private val word = Regex("(?i)zugestellt|zustellung|termin|einladung|veranstaltung|meeting|besprechung|appointment|reservierung|buchung|webinar|konzert|invitation")
    private val whenever = Regex(
        "(?i)(?<!\\d)[0-3]?\\d\\.\\s?[01]?\\d\\.|\\d{1,2}([:.]\\d\\d)?\\s?uhr|\\d{1,2}\\.?\\s(januar|februar|märz|april|mai|juni|juli|august|september|oktober|november|dezember)",
    )

    /** Kalender nur anbieten, wenn die Mail nach einem Termin aussieht. */
    /** Warum die Mail nach einem Termin aussieht; null, wenn nicht. */
    fun why(subject: String, text: String): String? {
        val all = subject + "\n" + text.take(5000)
        val what = word.find(all)?.value ?: return null
        val time = whenever.find(all)?.value ?: return null
        return "„$what“ und dazu „${time.trim()}“"
    }

    fun looksLikeEvent(subject: String, text: String): Boolean {
        val all = subject + "\n" + text.take(5000)
        return word.containsMatchIn(all) && whenever.containsMatchIn(all)
    }
}
