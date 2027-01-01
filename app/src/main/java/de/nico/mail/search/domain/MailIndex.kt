package de.nico.mail.search.domain

import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.SearchQuery

/** Worte einer Mail, getrennt nach Feldern. Liegt nur im Arbeitsspeicher, nie im Klartext auf dem Gerät. */
class IndexedMail(val key: String, val sender: Set<String>, val subject: Set<String>, val body: Set<String>, val full: Boolean) {
    companion object {
        /** Mehr Text je Mail bringt beim Suchen nichts, kostet aber Speicher. */
        private const val MAX_TEXT = 20_000

        /** [text] ist der offline gespeicherte Mailtext, falls vorhanden. */
        fun of(m: Mail, text: String?) = IndexedMail(
            m.key,
            MailIndex.words("${m.from} ${m.fromAddress}"),
            MailIndex.words(m.subject),
            MailIndex.words("${m.preview} ${m.attachments.joinToString(" ")} ${text.orEmpty().take(MAX_TEXT)}"),
            text != null,
        )

        /** Lesbarer Text einer HTML-Mail, ohne Stile, Skripte und Tags. */
        fun plain(html: String) = html.take(MAX_TEXT * 10)
            .replace(Regex("(?is)<(style|script)\\b.*?</\\1>"), " ")
            .replace(Regex("<[^>]*>"), " ")
            .replace("&nbsp;", " ").replace("&auml;", "ä").replace("&ouml;", "ö").replace("&uuml;", "ü").replace("&szlig;", "ß")
    }
}

/**
 * Umgekehrter Index: jedes Wort kennt seine Mails. Gesucht wird in den verschiedenen Worten statt in jedem
 * Text, das bleibt auch mit vielen Mails schnell. Findet ein Wort nichts, werden Tippfehler verziehen.
 */
class MailIndex(mails: List<IndexedMail>) {
    private val keys = mails.map { it.key }
    private val words = HashMap<String, MutableList<Int>>()

    init {
        mails.forEachIndexed { i, m ->
            fun add(set: Set<String>, field: Int) = set.forEach { words.getOrPut(it) { mutableListOf() }.add(i * FIELDS + field) }
            add(m.sender, SENDER)
            add(m.subject, SUBJECT)
            add(m.body, BODY)
        }
    }

    /** Schlüssel der Mails, die zu allen eingegebenen Worten passen; null, wenn nichts Wörtliches eingegeben ist. */
    fun search(q: SearchQuery): Set<String>? {
        var result: Set<Int>? = null
        listOf(q.text to -1, q.from to SENDER, q.subject to SUBJECT, q.body to BODY).forEach { (input, field) ->
            words(input).forEach { wanted ->
                val found = find(wanted, field)
                result = result?.intersect(found) ?: found
            }
        }
        return result?.mapTo(HashSet()) { keys[it] }
    }

    private fun find(wanted: String, field: Int): Set<Int> {
        fun collect(matches: (String) -> Boolean): Set<Int> {
            val hits = HashSet<Int>()
            words.forEach { (word, places) ->
                if (matches(word)) places.forEach { if (field < 0 || it % FIELDS == field) hits.add(it / FIELDS) }
            }
            return hits
        }
        val exact = collect { wanted in it }
        // Zahlen (Rechnungs-, Bestellnummern) müssen stimmen, kurze Worte auch
        if (exact.isNotEmpty() || wanted.length < 4 || wanted.any { it.isDigit() }) return exact
        val allowed = if (wanted.length >= 8) 2 else 1
        return collect { close(wanted, it, allowed) }
    }

    /** Warum ein Wort eine Mail trifft. [found] ist null, wenn auf dem Gerät nichts davon zu sehen ist. */
    data class Match(val typed: String, val found: String?, val field: String, val fuzzy: Boolean)

    companion object {
        fun explain(q: SearchQuery, m: IndexedMail): List<Match> = listOf(q.text to -1, q.from to SENDER, q.subject to SUBJECT, q.body to BODY)
            .flatMap { (input, only) ->
                val places = listOf(Triple(SENDER, "Absender", m.sender), Triple(SUBJECT, "Betreff", m.subject), Triple(BODY, "Text", m.body))
                    .filter { only < 0 || it.first == only }
                words(input).map { wanted ->
                    fun first(test: (String) -> Boolean) = places.firstNotNullOfOrNull { (_, name, set) -> set.firstOrNull(test)?.let { it to name } }
                    first { wanted in it }?.let { Match(wanted, it.first, it.second, false) }
                        ?: (if (wanted.length < 4 || wanted.any { it.isDigit() }) null else first { close(wanted, it, if (wanted.length >= 8) 2 else 1) })
                            ?.let { Match(wanted, it.first, it.second, true) }
                        ?: Match(wanted, null, "", false)
                }
            }

        private const val FIELDS = 3
        private const val SENDER = 0
        private const val SUBJECT = 1
        private const val BODY = 2

        private val marks = Regex("\\p{Mn}+")
        private val separators = Regex("[^\\p{L}\\p{N}]+")

        /** Kleingeschrieben, Umlaute ausgeschrieben, sonstige Akzente entfernt. */
        fun words(text: String): Set<String> {
            val folded = text.lowercase().replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
            return java.text.Normalizer.normalize(folded, java.text.Normalizer.Form.NFD).replace(marks, "")
                .split(separators).filterTo(HashSet()) { it.isNotEmpty() && it.length <= 40 }
        }

        /**
         * Passt [typed] mit höchstens [allowed] Fehlern zu [word] oder zu dessen Anfang (noch nicht fertig getippt)?
         * Ein Fehler ist ein falsches, fehlendes, zusätzliches oder vertauschtes Zeichen.
         */
        fun close(typed: String, word: String, allowed: Int): Boolean {
            if (word.length < typed.length - allowed) return false
            val width = minOf(word.length, typed.length + allowed)
            var before = IntArray(width + 1)
            var last = IntArray(width + 1) { it }
            var row = IntArray(width + 1)
            for (i in 1..typed.length) {
                row[0] = i
                var best = i
                for (j in 1..width) {
                    val cost = if (typed[i - 1] == word[j - 1]) 0 else 1
                    var d = minOf(row[j - 1] + 1, last[j] + 1, last[j - 1] + cost)
                    if (i > 1 && j > 1 && typed[i - 1] == word[j - 2] && typed[i - 2] == word[j - 1]) d = minOf(d, before[j - 2] + 1)
                    row[j] = d
                    best = minOf(best, d)
                }
                if (best > allowed) return false
                val free = before
                before = last
                last = row
                row = free
            }
            return (maxOf(0, typed.length - allowed)..width).any { last[it] <= allowed }
        }
    }
}
