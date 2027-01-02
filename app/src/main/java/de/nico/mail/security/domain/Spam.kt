package de.nico.mail.security.domain

import de.nico.mail.email.domain.Body
import de.nico.mail.email.domain.Mail


enum class Risk { NONE, SUSPECT, DANGER }

/** [confirmed]: der Nutzer hat selbst "Ist Spam" gesagt. */
data class Verdict(val risk: Risk, val reasons: List<String> = emptyList(), val confirmed: Boolean = false)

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

    private val bingRedirect = Regex("(?i)href\\s*=\\s*[\"']https?://(www\\.)?bing\\.com/ck/a\\?")
    private val googleRedirect = Regex("(?i)href\\s*=\\s*[\"']https?://(www\\.)?google\\.[a-z.]{2,6}/(url\\?|amp/s/)")

    private val letters = Regex("\\p{L}{4,}")

    /** Ein Wort aus lateinischen und kyrillischen oder griechischen Buchstaben sieht nur aus wie das echte. */
    fun lookalike(s: String): Boolean = letters.findAll(s).any { found ->
        val scripts = found.value.map { Character.UnicodeScript.of(it.code) }.toSet()
        Character.UnicodeScript.LATIN in scripts &&
            (Character.UnicodeScript.CYRILLIC in scripts || Character.UnicodeScript.GREEK in scripts)
    }

    private val googleShare = Regex("(?i)href\\s*=\\s*[\"']https?://(www\\.)?google\\.[a-z.]{2,6}/share\\.google\\?")

    /** Punkte für Links, deren wahres Ziel hinter einer Suchmaschine versteckt ist; 0 = keiner. */
    fun redirect(html: String, sender: String): Int {
        val head = html.take(300_000)
        val domain = sender.substringAfter('@').lowercase()
        fun from(name: String) = domain.split('.').dropLast(1).lastOrNull() == name
        return when {
            !from("bing") && !from("microsoft") && bingRedirect.containsMatchIn(head) -> 3
            !from("google") && googleShare.containsMatchIn(head) -> 3
            !from("google") && googleRedirect.containsMatchIn(head) -> 2
            else -> 0
        }
    }

    private val hidden = Regex("(?is)<(style|script|head|title)\\b.*?</\\1>|<!--.*?-->")
    private val tag = Regex("<[^>]+>")
    private val word = Regex("\\p{L}{4,}")
    private val linkedImage = Regex("(?i)<a\\b[^>]*>\\s*(?:<(?!a\\b|/)[^>]*>\\s*)*<img\\b")
    private val image = Regex("(?i)<img\\b")

    /**
     * Tarnmail über einen missbrauchten, an sich echten Server: angezeigt wird praktisch nur ein verlinktes Bild,
     * der unsichtbare Textteil ist beliebiger Fülltext. Absichtlich eng: kein Link im Textteil, keine gemeinsamen Wörter.
     */
    fun decoy(text: String, html: String): Boolean {
        if (text.contains("http", ignoreCase = true) || html.length > 300_000) return false
        fun words(s: String) = word.findAll(s).map { it.value.lowercase() }.toSet()
        val plain = words(text)
        if (plain.size < 20) return false
        val shown = words(html.replace(hidden, " ").replace(tag, " ").replace(Regex("&[#a-zA-Z0-9]+;"), " "))
        if (plain.count { it in shown } * 20 >= plain.size) return false
        return shown.size <= 30 && image.findAll(html).count() <= 2 && linkedImage.containsMatchIn(html)
    }

    private val cloudPage = Regex(
        "(?i)href\\s*=\\s*[\"']https?://(?:(?:[a-z0-9.-]+\\.)?s3[a-z0-9.-]*\\.amazonaws\\.com|storage\\.googleapis\\.com|storage\\.cloud\\.google\\.com|" +
            "[a-z0-9-]+\\.(?:blob|z\\d+\\.web)\\.core\\.windows\\.net|[a-z0-9-]+\\.r2\\.dev)/[^\"'?#]*\\.html?(?![a-z0-9])",
    )

    /** Ein Link führt auf eine Webseite, die einfach als Datei in einem Cloud-Speicher liegt. */
    fun linksToCloudPage(html: String) = cloudPage.containsMatchIn(html.take(300_000))

    private val styled = Regex("(?i)<(?:div|span|td|table|p|font)\\b[^>]*?\\sstyle\\s*=\\s*\"([^\"]*)\"[^>]*>")
    private val textColor = Regex("(?i)(?:^|;)\\s*color\\s*:\\s*(#[0-9a-f]{3,6}|white|black)")
    private val backColor = Regex("(?i)(?:^|;)\\s*background(?:-color)?\\s*:\\s*(#[0-9a-f]{3,6}|white|black)")

    private fun color(value: String) = when (val c = value.lowercase()) {
        "white", "#fff" -> "#ffffff"
        "black", "#000" -> "#000000"
        else -> c
    }

    /** Viel Text in derselben Farbe wie der Hintergrund: für Menschen unsichtbar, gedacht für den Spamfilter. */
    fun invisibleText(html: String): Boolean {
        val head = html.take(300_000)
        return styled.findAll(head).any { found ->
            val style = found.groupValues[1]
            val front = textColor.find(style)?.groupValues?.get(1) ?: return@any false
            val back = backColor.find(style)?.groupValues?.get(1) ?: return@any false
            if (color(front) != color(back)) return@any false
            val after = head.substring(found.range.last + 1).take(3000).replace(hidden, " ").replace(tag, " ")
            word.findAll(after).count() >= 40
        }
    }

    private val pressure = Regex("(?i)letzte (erinnerung|mahnung|aufforderung|warnung)|sofort handeln|dringend|(konto|account).{0,30}(gesperrt|eingeschr[aä]nkt|verifizier|best[aä]tig)|verifizierung|final (notice|warning)|urgent|suspended")

    private val robot = Regex("(?i)^(no-?reply|do-?not-?reply|bounce|reply|notification|news|info|service|mailer)")

    /** Punkte für den Teil vor dem @, getrennt von der Domain: höchstens 2, allein reicht das nie. */
    fun oddName(address: String): Int {
        val name = address.substringBefore('@').lowercase()
        if (name.length < 8 || robot.containsMatchIn(name)) return 0
        val digits = name.count { it.isDigit() }
        return when {
            digits >= 8 && digits * 10 >= name.length * 6 -> 2
            looksRandom(name.filter { it != '.' && it != '_' }) && digits >= 3 -> 1
            else -> 0
        }
    }

    /** Name und Adresse haben nichts miteinander zu tun. */
    fun unrelated(name: String, address: String): Boolean {
        val words = Regex("\\p{L}{3,}").findAll(name.lowercase()).map { it.value }.toList()
        return words.isNotEmpty() && '@' !in name && words.none { it in address.lowercase() }
    }

    private val entity = Regex("&#(x[0-9a-fA-F]{2}|\\d{2,3});")

    /** Gewöhnliche Buchstaben als Zahlencodes geschrieben: damit Filter die Wörter nicht lesen. */
    fun disguisedLetters(html: String) = entity.findAll(html.take(300_000)).count { found ->
        val value = found.groupValues[1]
        val code = if (value.startsWith("x")) value.drop(1).toInt(16) else value.toInt()
        code in 65..90 || code in 97..122
    } >= 15

    /** Die Punkte-Prüfungen einzeln, damit man nachsehen kann, was angeschlagen hat. [html] erst nach dem Laden. */
    fun signals(m: Mail, html: String? = null, text: String? = null, body: Body? = null): List<Step> {
        // Megabyteweise reiner Text ohne Anhang: so etwas soll Filter überfordern
        val huge = body != null && body.textBytes > HUGE_TEXT && body.attachments.isEmpty()
        val unnamed = huge && m.account.isNotBlank() && "@" in m.account &&
            !"${body!!.to}, ${body.cc}".contains(m.account, ignoreCase = true)
        val labels = m.fromAddress.substringAfter('@', "").lowercase().split('.')
        return listOf(
            Step("Name oder Betreff tarnen sich mit fremden Buchstaben (z. B. kyrillisch statt lateinisch)", lookalike(m.from) || lookalike(m.subject), 4),
            Step("Dein Anbieter hält die Mail für Spam", m.serverSpam, 4),
            Step("Der Server durfte nicht für diese Domain senden (SPF)", m.spfFail, 2, soft = true),
            Step("Ungewöhnliche Domain-Endung .${labels.last()}", labels.last() in cheapEndings, 2, soft = true),
            Step("Die Domain ahmt mit .com.de eine .com-Adresse nach", labels.size >= 3 && labels.takeLast(2) == listOf("com", "de"), 2, soft = true),
            Step("Der Betreff macht Druck (z. B. letzte Erinnerung, Konto bestätigen)", pressure.containsMatchIn(m.subject), 1, soft = true),
            Step("Ein Link führt auf eine Seite, die nur als Datei in einem Cloud-Speicher liegt", html != null && linksToCloudPage(html), 3),
            Step("Langer unsichtbarer Text (Schrift in Hintergrundfarbe)", html != null && invisibleText(html), 2),
            Step("Riesiger Text ohne Anhang", huge, 2, soft = true),
            Step("Nicht an dich adressiert", unnamed, 1, soft = true),
            Step("Die Domain sieht zufällig erzeugt aus", labels.dropLast(1).any(::looksRandom), 2, soft = true),
            Step("Absender nicht nachweisbar (kein SPF, kein DMARC, keine gültige Signatur)", m.unverified, 2),
            Step("Die digitale Signatur (DKIM) ist kaputt", m.brokenSignature, 1),
            (html?.let { redirect(it, m.fromAddress) } ?: 0).let {
                Step("Ein Link versteckt sein Ziel hinter der Weiterleitung einer Suchmaschine", it > 0, it)
            },
            Step("Der Name passt in keinem Teil zu dieser Zahlenadresse", oddName(m.fromAddress) > 0 && unrelated(m.from, m.fromAddress), 1, soft = true),
            oddName(m.fromAddress).let { Step("Der Teil vor dem @ sieht maschinell erzeugt aus", it > 0, it, soft = true) },
            Step("Normale Buchstaben sind als Zahlencodes versteckt", html != null && disguisedLetters(html), 3),
            Step("Nur ein verlinktes Bild, dazu ein unsichtbarer Fülltext ohne Bezug", html != null && text != null && decoy(text, html), 3),
            Step("Ein Link oder Zählpixel zeigt auf eine nackte IP-Adresse", html != null && linksToBareIp(html), 2),
        )
    }

    const val LIMIT = 3
    private const val HUGE_TEXT = 2_000_000

    fun check(m: Mail, trusted: Boolean, html: String? = null, text: String? = null, written: Boolean = false, body: Body? = null, listed: (String) -> Boolean): Verdict {
        val forged = "Der Absender ist vermutlich gefälscht (DMARC-Prüfung fehlgeschlagen)"
        if (m.dmarcFail) return Verdict(Risk.DANGER, listOf(forged))
        if (trusted) return Verdict(Risk.NONE)
        if (candidates(m.fromAddress).any(listed)) return Verdict(Risk.DANGER, listOf("Die Absender-Domain steht auf einer Phishing-Liste"))

        // Wem man selbst geschrieben hat und wessen Server-Prüfungen sauber sind, den verdächtigt kein weicher Hinweis
        val known = written && !m.unverified && !m.brokenSignature && !m.spfFail
        // Nur der Anfang langer Texte: die Merkmale stehen vorn, und die Prüfung bleibt schnell
        val hits = signals(m, html?.take(400_000), text?.take(60_000), body).filter { it.hit && !(known && it.soft) }
        var score = hits.sumOf { it.points }
        val reasons = hits.map { it.title }.toMutableList()
        // Der fehlende Name zählt nicht, wenn nur die Adresse selbst auffällt
        if (!known && m.from.equals(m.fromAddress, true) && score > oddName(m.fromAddress)) {
            score += 1
            reasons += "Kein Absendername"
        }
        // Markiert schon der Anbieter, ist es keine Vermutung mehr (wie bei der Phishing-Liste oben)
        if (m.serverSpam) return Verdict(Risk.DANGER, reasons)
        return if (score >= LIMIT) Verdict(Risk.SUSPECT, reasons) else Verdict(Risk.NONE)
    }
}

/** [soft]: nur ein Verdacht aus Äußerlichkeiten, der bei bekannten, echten Absendern nicht zählt. */
data class Step(val title: String, val hit: Boolean, val points: Int = 0, val soft: Boolean = false)
