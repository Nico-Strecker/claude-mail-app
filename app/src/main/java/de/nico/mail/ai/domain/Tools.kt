package de.nico.mail.ai.domain

import de.nico.mail.email.domain.Addresses
import de.nico.mail.email.domain.Contact

/**
 * Die Werkzeuge der KI. Sie entscheidet selbst, welches sie aufruft, und schreibt Mails selbst. Sie bekommt
 * dafür nur die Worte der Person, keine Mailinhalte; verschickt wird nie etwas von allein.
 */
object Tools {
    sealed interface Call {
        data object Mail : Call
        data class Address(val name: String) : Call
        data object Search : Call
        data object Reply : Call
    }

    /** Was das Schreiben ergeben hat: eine fertige Mail oder eine Rückfrage. */
    sealed interface Written {
        data class Mail(val who: String, val subject: String, val body: String) : Written
        data class Question(val text: String) : Written
    }

    /** [open]: die Rückfrage, auf die der Satz vielleicht antwortet. */
    fun routePrompt(text: String, open: String = "") =
        "Du bist der Assistent in einem Mail-Programm und kannst Werkzeuge aufrufen. Wähle für den Satz genau ein " +
            "Werkzeug und antworte nur mit dem Aufruf.\n" +
            "MAIL = jemandem etwas schreiben oder schicken\n" +
            "ANTWORT = auf eine E-Mail antworten, die jemand geschickt hat, auch nur unter einer Bedingung\n" +
            "ADRESSE: Name = die E-Mail-Adresse einer Person nachschlagen\n" +
            "SUCHE = etwas in vorhandenen E-Mails nachsehen oder zählen\n" +
            "Satz: sag Erika, dass ich später komme\nAufruf: MAIL\n" +
            "Satz: wenn der Termin vom Zahnarzt nachmittags ist, sag zu\nAufruf: ANTWORT\n" +
            "Satz: antworte Paul, dass ich komme\nAufruf: ANTWORT\n" +
            "Satz: ich brauche eine Absage für den Termin am Montag\nAufruf: MAIL\n" +
            "Satz: unter welcher Mail erreiche ich Paul\nAufruf: ADRESSE: Paul\n" +
            "Satz: hat Paul mir geschrieben\nAufruf: SUCHE\n" +
            "Satz: kommt ein Paket\nAufruf: SUCHE\n" +
            (if (open.isEmpty()) "" else "Du schreibst gerade eine Mail und hast gefragt: \"${open.take(200)}\". Ist der Satz die Antwort, dann MAIL.\n") +
            "Satz: ${text.take(300)}\nAufruf:"

    /** Im Zweifel nur suchen: das liest bloß. */
    fun route(reply: String?): Call {
        val line = reply.orEmpty().replace("*", "").lineSequence().map { it.trim().removePrefix("Aufruf:").trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        val upper = line.uppercase()
        return when {
            upper.startsWith("ADRESSE") -> line.substringAfter(':', "").trim().trim('.', '"')
                .let { if (it.length < 2 || it == "-") Call.Search else Call.Address(it) }
            upper.startsWith("ANTWORT") -> Call.Reply
            upper.startsWith("MAIL") || upper.startsWith("E-MAIL") -> Call.Mail
            else -> Call.Search
        }
    }

    fun mailPrompt(wish: String, name: String) =
        "Du rufst das Werkzeug MAIL auf und schreibst die E-Mail selbst, vollständig und auf Deutsch.\n" +
            "Auftrag: \"${wish.take(600)}\"\n" +
            "Antworte genau so:\nAN: Empfänger aus dem Auftrag, sonst -\nBETREFF: kurzer Betreff\nTEXT:\ndie fertige E-Mail\n" +
            "Schreibe aus Sicht der Person direkt an den Empfänger: Anrede, ganze Sätze, Gruß. An Freunde und Familie " +
            "locker in der Du-Form, sonst höflich in der Sie-Form. Erfinde keine Daten, Namen oder Zahlen. Keine " +
            "Platzhalter. " + (if (name.isBlank()) "Unterschreibe ohne Namen.\n" else "Unterschreibe mit ${name.take(60)}.\n") +
            "Nur wenn ohne eine Angabe keine sinnvolle E-Mail möglich ist, antworte stattdessen nur: FRAGE: deine kurze Frage"

    private val gap = Regex("\\[[^\\]\n]*\\]|\\{[^}\n]*\\}|<[^>\n]*>|XXX")

    /** null, wenn nichts Brauchbares dabei ist. */
    fun written(reply: String?): Written? {
        val lines = reply.orEmpty().replace("**", "").trim().lines()
        fun find(label: String) = lines.indexOfFirst { it.trim().startsWith("$label:", true) }
        fun value(at: Int) = if (at < 0) "" else lines[at].substringAfter(':').trim()
        val subjectAt = find("BETREFF")
        if (subjectAt < 0) return value(find("FRAGE")).takeIf { it.length > 5 }?.let { Written.Question(it) }
        val textAt = find("TEXT")
        val rest = if (textAt >= 0) listOf(value(textAt)) + lines.drop(textAt + 1) else lines.drop(subjectAt + 1)
        // Eine Zeile, die nur eine Lücke ist („[Dein Name]“), fällt weg; Lücken im Satz machen den Text unbrauchbar
        val body = rest.filterNot { it.isNotBlank() && gap.replace(it, "").isBlank() }.joinToString("\n").trim()
        val subject = value(subjectAt)
        if (subject.isEmpty() || body.length < 10 || gap.containsMatchIn(body) || gap.containsMatchIn(subject)) return null
        return Written.Mail(value(find("AN")).trim('.', '"').takeIf { it != "-" }.orEmpty(), subject, body)
    }

    /**
     * Passende Empfänger zu dem, was die KI genannt hat. Eine Adresse gilt nur, wenn sie im Auftrag steht oder
     * bekannt ist: erfundene werden nie eingetragen.
     */
    fun recipients(who: String, wish: String, contacts: List<Contact>): Pair<String, List<Contact>> {
        if ('@' in who && wish.contains(who, true)) return who to listOf(Contact("", who))
        val named = who.takeIf { it.isNotBlank() && Agent.said(it, wish) } ?: Addresses.named(contacts, wish)
        if (named.isEmpty()) return "" to emptyList()
        return named to Addresses.find(contacts, named, 3)
    }
}
