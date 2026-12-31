package de.nico.mail.ai.domain

import de.nico.mail.core.model.Mail
/** Gemerkte Aufträge zum Vorschreiben und andere Fassungen eines Texts. Geschrieben wird immer von der KI. */
object Draft {
    data class Written(val subject: String, val body: String)

    /** Eine selbst gemerkte Vorlage: der Auftrag an die KI. */
    data class Own(val name: String, val wish: String, val questions: List<String> = emptyList())

    private const val MAX_OWN = 20

    /** Gleicher Name ersetzt die alte Vorlage. */
    fun keep(list: List<Own>, new: Own): List<Own> = (list.filterNot { it.name.equals(new.name, true) } + new).takeLast(MAX_OWN)

    val styles = listOf("Andere Version", "Kürzer", "Herzlicher", "Förmlicher")

    fun rewritePrompt(style: String, subject: String, body: String) =
        "Formuliere diese E-Mail neu. Vorgabe: $style. Erfinde nichts dazu, keine Platzhalter. " +
            "Erste Zeile: Betreff: und der Betreff. Danach die E-Mail.\nBetreff: ${subject.take(200)}\n${body.take(2000)}"

    /** Nur übernehmen, was vollständig ist und keine Lücken enthält. */
    fun read(reply: String): Written? {
        val lines = reply.replace("**", "").trim().lines()
        val at = lines.indexOfFirst { it.trim().startsWith("Betreff:", true) }
        if (at < 0) return null
        val subject = lines[at].substringAfter(':').trim()
        val body = lines.drop(at + 1).joinToString("\n").trim()
        if (subject.isEmpty() || body.length < 20 || Regex("\\[[^\\]]*\\]|\\{[^}]*\\}|<[^>]*>|XXX").containsMatchIn(body)) return null
        return Written(subject, body)
    }
}
