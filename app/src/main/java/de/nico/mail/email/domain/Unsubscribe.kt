package de.nico.mail.email.domain

object Unsubscribe {
    fun https(header: String?) = header?.let { Regex("<(https://[^>\\s]+)>").find(it)?.groupValues?.get(1) }
    fun mailto(header: String?) = header?.let { Regex("<mailto:([^>?\\s]+)").find(it)?.groupValues?.get(1) }

    private val anchor = Regex("<a\\b[^>]*?href\\s*=\\s*[\"'](https://[^\"'\\s<>]+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val word = Regex("abmeld|abbestell|unsubscribe|austragen", RegexOption.IGNORE_CASE)
    private val vague = Regex("^(hier|hier klicken|klicken|here|click here)[ .]*$", RegexOption.IGNORE_CASE)
    private fun plain(html: String) = html.replace(Regex("<[^>]*>"), " ").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()

    /**
     * Abmelde-Link aus dem Mailtext, für Mails ohne Kopfzeile. Nur https; entweder nennt der Link das
     * Abmelden selbst, oder er heißt "hier" und der Satz davor tut es.
     */
    fun link(html: String?): String? {
        if (html == null) return null
        val text = html.takeLast(60_000)
        return anchor.findAll(text).lastOrNull { m ->
            val name = plain(m.groupValues[2])
            word.containsMatchIn(name) || vague.matches(name) &&
                word.containsMatchIn(plain(text.substring(maxOf(0, m.range.first - 300), m.range.first)).takeLast(90).substringAfterLast(". "))
        }?.groupValues?.get(1)?.replace("&amp;", "&")
    }
}
