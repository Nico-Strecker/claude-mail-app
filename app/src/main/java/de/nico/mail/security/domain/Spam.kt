package de.nico.mail.security.domain

import de.nico.mail.email.domain.Mail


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

    private val bareIp = Regex("(?:href\\s*=|src\\s*=|url\\()\\s*[\"']?\\s*https?://(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\w.-])", RegexOption.IGNORE_CASE)

    /** Zeigt ein Link, Bild oder Zählpixel direkt auf eine IP-Adresse statt auf eine Domain? */
    fun linksToBareIp(html: String) = bareIp.containsMatchIn(html.take(300_000))

    /** Die Punkte-Prüfungen einzeln, damit man nachsehen kann, was angeschlagen hat. [html] erst nach dem Laden. */
    fun signals(m: Mail, html: String? = null): List<Step> {
        val labels = m.fromAddress.substringAfter('@', "").lowercase().split('.')
        return listOf(
            Step("Dein Anbieter hält die Mail für Spam", m.serverSpam, 3),
            Step("Der Server durfte nicht für diese Domain senden (SPF)", m.spfFail, 2),
            Step("Ungewöhnliche Domain-Endung .${labels.last()}", labels.last() in cheapEndings, 2),
            Step("Die Domain sieht zufällig erzeugt aus", labels.dropLast(1).any(::looksRandom), 2),
            Step("Absender nicht nachweisbar (kein SPF, kein DMARC, keine gültige Signatur)", m.unverified, 2),
            Step("Die digitale Signatur (DKIM) ist kaputt", m.brokenSignature, 1),
            Step("Ein Link oder Zählpixel zeigt auf eine nackte IP-Adresse", html != null && linksToBareIp(html), 2),
        )
    }

    const val LIMIT = 3

    fun check(m: Mail, trusted: Boolean, html: String? = null, listed: (String) -> Boolean): Verdict {
        val forged = "Der Absender ist vermutlich gefälscht (DMARC-Prüfung fehlgeschlagen)"
        if (m.dmarcFail) return Verdict(Risk.DANGER, listOf(forged))
        if (trusted) return Verdict(Risk.NONE)
        if (candidates(m.fromAddress).any(listed)) return Verdict(Risk.DANGER, listOf("Die Absender-Domain steht auf einer Phishing-Liste"))

        val hits = signals(m, html).filter { it.hit }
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
