package de.nico.mail.sender.domain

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

/**
 * Kürzel für Konten beim selben Anbieter: ein Buchstabe, bei gleichem Anfang zusätzlich der erste, der abweicht.
 * null, wenn es beim Anbieter nur dieses eine Konto gibt.
 */
fun accountTag(email: String, all: List<String>): String? {
    val others = all.filter { !it.equals(email, true) && providerDomain(it) == providerDomain(email) }
    if (others.isEmpty()) return null
    val own = email.substringBefore('@').lowercase()
    val close = others.map { it.substringBefore('@').lowercase() }.filter { it.firstOrNull() == own.firstOrNull() }
    if (close.isEmpty()) return own.take(1).uppercase()
    val differs = own.indices.firstOrNull { i -> close.all { it.getOrNull(i) != own[i] } }
    return (own.take(1) + (differs?.let { own[it].toString() } ?: "")).uppercase()
}
