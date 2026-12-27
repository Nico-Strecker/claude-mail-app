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

    /** Oft nachgeahmte Marken: Wort im Absendernamen -> eines davon muss in der Domain stehen. */
    private val brands = mapOf(
        "huk" to listOf("huk"), "sparkasse" to listOf("sparkasse", "s-"), "volksbank" to listOf("volksbank", "vr"),
        "raiffeisenbank" to listOf("raiffeisen", "vr"), "postbank" to listOf("postbank"), "commerzbank" to listOf("commerzbank"),
        "deutsche bank" to listOf("deutsche-bank", "db.com"), "comdirect" to listOf("comdirect"), "dkb" to listOf("dkb"),
        "paypal" to listOf("paypal"), "klarna" to listOf("klarna"), "amazon" to listOf("amazon"), "ebay" to listOf("ebay"),
        "dhl" to listOf("dhl", "deutschepost"), "dpd" to listOf("dpd"), "telekom" to listOf("telekom", "t-online", "t-mobile"),
        "vodafone" to listOf("vodafone"), "netflix" to listOf("netflix"), "apple" to listOf("apple", "icloud"),
        "microsoft" to listOf("microsoft"), "adac" to listOf("adac"), "allianz" to listOf("allianz"),
        "check24" to listOf("check24"), "payback" to listOf("payback"), "lidl" to listOf("lidl"), "elster" to listOf("elster"),
    )

    /** Die Marke, als die sich der Name ausgibt, obwohl die Domain nicht dazu passt. */
    fun impersonated(name: String, address: String): String? {
        if ('@' in name || '@' !in address) return null
        val domain = address.substringAfter('@').lowercase()
        return brands.entries.firstOrNull { (brand, own) ->
            Regex("(?<![\\p{L}\\d])$brand(?![\\p{L}\\d])", RegexOption.IGNORE_CASE).containsMatchIn(name) &&
                own.none { if (it == "s-" || it == "vr") domain.startsWith(it) || ".$it" in domain else it in domain }
        }?.key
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
        val brand = impersonated(m.from, m.fromAddress)
        return listOf(
            Step("Gibt sich als ${brand?.uppercase() ?: "bekannte Firma"} aus, kommt aber von ${labels.joinToString(".")}", brand != null, 3),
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
