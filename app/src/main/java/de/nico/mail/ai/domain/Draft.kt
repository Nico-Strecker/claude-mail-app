package de.nico.mail.ai.domain

import de.nico.mail.core.model.Mail
/**
 * Mails vorschreiben: Vorlagen mit Rückfragen. Der Text entsteht auch ohne Modell; das Modell formuliert
 * nur schöner, und sein Ergebnis zählt nur, wenn es vollständig ist und keine Lücken enthält.
 */
object Draft {
    /** [keep]: Die Antwort darf für das nächste Mal gemerkt werden. */
    data class Question(val key: String, val label: String, val hint: String = "", val keep: Boolean = false)

    data class Kind(val name: String, val subject: String, val questions: List<Question>)

    data class Written(val subject: String, val body: String)

    /** Eine selbst gespeicherte Vorlage: der Wunsch und die Rückfragen dazu. */
    data class Own(val name: String, val wish: String, val questions: List<String> = emptyList()) {
        fun asked() = questions.mapIndexed { i, q -> Question("frage$i", q) }
    }

    private const val MAX_OWN = 20

    /** Gleicher Name ersetzt die alte Vorlage. */
    fun keep(list: List<Own>, new: Own): List<Own> = (list.filterNot { it.name.equals(new.name, true) } + new).takeLast(MAX_OWN)

    private val name = Question("name", "Wie heißt du?", "Vor- und Nachname", true)
    private val phone = Question("telefon", "Telefonnummer für Rückfragen?", "freiwillig", true)

    val kinds = listOf(
        Kind("Reservierung", "Reservierungsanfrage", listOf(
            Question("datum", "Für welchen Tag?", "z. B. Freitag, 15.01."), Question("zeit", "Um wie viel Uhr?", "z. B. 19 Uhr"),
            Question("personen", "Für wie viele Personen?"), Question("extra", "Noch ein Wunsch?", "freiwillig"), name, phone,
        )),
        Kind("Termin", "Terminanfrage", listOf(
            Question("anlass", "Worum geht es?"), Question("zeit", "Wann passt es dir?", "z. B. nächste Woche vormittags"), name, phone,
        )),
        Kind("Absage", "Absage", listOf(
            Question("anlass", "Was sagst du ab?", "z. B. den Termin am Montag"), Question("extra", "Grund oder Ersatzvorschlag?", "freiwillig"), name,
        )),
        Kind("Nachfrage", "Nachfrage", listOf(
            Question("anlass", "Worauf wartest du?", "z. B. meine Bestellung"), Question("datum", "Seit wann?", "freiwillig"), name,
        )),
        Kind("Kündigung", "Kündigung", listOf(
            Question("anlass", "Was kündigst du?", "Vertrag oder Abo"), Question("nummer", "Kunden- oder Vertragsnummer?", "freiwillig"),
            Question("datum", "Zu wann?", "leer = nächstmöglich"), name,
        )),
        Kind("Freie Mail", "", listOf(name)),
    )

    private val wish = Regex(
        "\\b(schreib|schreibe|verfass|verfasse|formulier|formuliere|entwirf|erstell|erstelle)\\b.*\\b(e-?mail|mail|nachricht|anfrage|reservierung|absage|kündigung|nachfrage)" +
            "|\\b(e-?mail|mail|nachricht|anfrage|absage|kündigung)\\b.*\\b(schreiben|verfassen|formulieren|aufsetzen|vorschreiben)\\b" +
            "|\\b(ich (möchte|will|würde gern)|kannst du)\\b.*\\b(reservieren|kündigen|absagen)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** Will die Person, dass eine Mail verfasst wird? Fragen nach vorhandenen Mails gehören nicht dazu. */
    fun wanted(text: String) = wish.containsMatchIn(text)

    fun kind(text: String): Kind {
        val t = text.lowercase()
        val key = when {
            "reservier" in t || "tisch" in t -> "Reservierung"
            "kündig" in t -> "Kündigung"
            "absag" in t || "abzusagen" in t -> "Absage"
            "termin" in t -> "Termin"
            "nachfrag" in t || "nachhaken" in t -> "Nachfrage"
            else -> "Freie Mail"
        }
        return kinds.first { it.name == key }
    }

    /** Was schon im Wunsch steht, muss nicht gefragt werden. */
    fun known(text: String): Map<String, String> = buildMap {
        Regex("\\b(\\d{1,2}([:.]\\d{2})?) ?uhr\\b", RegexOption.IGNORE_CASE).find(text)?.let { put("zeit", "${it.groupValues[1]} Uhr") }
        Regex("\\b(\\d{1,2}) (personen|leute)\\b", RegexOption.IGNORE_CASE).find(text)?.let { put("personen", it.groupValues[1]) }
        Regex("\\b(heute|morgen|übermorgen|montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag|\\d{1,2}\\.\\d{1,2}\\.(\\d{4})?)(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)
            .find(text)?.let { put("datum", it.value) }
    }

    /** Der genannte Empfänger („an Müller“, „bei der Trattoria“), sonst leer. */
    fun recipient(text: String): String =
        Regex("\\b(?:an|bei)\\s+(?:(?:den|die|das|der|dem|meinen|meine|meinem|meiner)\\s+)?([\\p{Lu}][\\p{L}\\d&.-]+(?:\\s+[\\p{Lu}][\\p{L}&.-]+)?)")
            .find(text)?.groupValues?.get(1)?.trimEnd('.').orEmpty()

    /** Private Mails: locker formulieren statt Behördendeutsch. */
    fun casual(text: String) = Regex("\\b(lieb|liebe|vermiss\\w*|kuss|küsse|schatz|mama|papa|oma|opa|du|dir|dich)\\b|\\bne (mail|nachricht)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)

    /** "… dass ich sie ganz doll lieb habe" wird zu dem, was in der Mail stehen soll: "ich dich ganz doll lieb habe". */
    fun message(text: String): String {
        val said = Regex("\\b(?:dass|das)\\s+((?:ich|wir)\\b.*)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1) ?: return ""
        return said.replace(Regex("\\b(sie|ihn|ihr|ihm)\\b")) { if (it.value == "sie" || it.value == "ihn") "dich" else "dir" }.trim().trimEnd('.', '!')
    }

    private val told = Regex("\\b(sag|sage|schreib|meld|melde|antworte|gratuliere?|lade|richte|informier|informiere|teil|teile|frag|frage|bitte)\\b", RegexOption.IGNORE_CASE)
    private val asking = Regex("^\\s*(wer|was|wann|wo|wie|welche\\w*|warum|hat|habe|gibt|zeig|such|find)\\b", RegexOption.IGNORE_CASE)

    /** Könnte ein Auftrag sein, etwas zu verschicken ("sag Erika, dass …"); ob wirklich, entscheidet das Modell. */
    fun maybe(text: String) = told.containsMatchIn(text) && !asking.containsMatchIn(text)

    fun intentPrompt(text: String) =
        "Ein Mail-Programm bekommt diesen Satz: \"${text.take(300)}\"\n" +
            "Soll eine neue Nachricht an jemanden geschickt werden, dann antworte SENDEN. " +
            "Soll in vorhandenen E-Mails etwas nachgeschaut werden, dann antworte SUCHEN. Nur dieses eine Wort."

    fun sends(reply: String) = reply.uppercase().let { "SENDEN" in it && "SUCHEN" !in it }

    /** Ohne diese Angaben lohnt sich eine Vorlage nicht; alles andere darf fehlen. */
    fun missing(kind: Kind, answers: Map<String, String>) =
        kind.questions.filter { it.key !in setOf("name", "telefon", "extra", "nummer") && answers[it.key].isNullOrBlank() && !(it.key == "datum" && kind.name != "Reservierung") }

    fun extractPrompt(text: String, open: List<Question>) =
        "Wunsch: \"${text.take(300)}\"\nWas davon steht schon im Wunsch? Antworte je Zeile mit Schlüssel: Wert. Lass weg, was nicht im Wunsch steht.\n" +
            open.joinToString("\n") { "${it.key}: ${it.label}" }

    /** Nur Werte, deren Wörter wirklich im Wunsch stehen; erfundene fallen weg. */
    fun extract(reply: String, text: String, open: List<Question>): Map<String, String> = reply.lines().mapNotNull { line ->
        val key = line.substringBefore(':').trim().trimStart('-', '*', ' ').lowercase()
        val value = line.substringAfter(':', "").trim().trim('"', '.')
        val words = value.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 }
        if (open.none { it.key == key } || words.isEmpty() || !words.all { text.contains(it, true) }) null else key to value
    }.toMap()

    val styles = listOf("Andere Version", "Kürzer", "Herzlicher", "Förmlicher")

    fun rewritePrompt(style: String, subject: String, body: String) =
        "Formuliere diese E-Mail neu. Vorgabe: $style. Erfinde nichts dazu, keine Platzhalter. " +
            "Erste Zeile: Betreff: und der Betreff. Danach die E-Mail.\nBetreff: ${subject.take(200)}\n${body.take(2000)}"

    fun questionsPrompt(text: String) =
        "Jemand möchte eine E-Mail schreiben. Wunsch: \"${text.take(300)}\"\n" +
            "Welche Angaben fehlen noch, um die E-Mail zu schreiben? Stelle höchstens drei kurze Fragen, eine je Zeile. " +
            "Frage nicht nach Namen oder Adresse. Wenn nichts fehlt, antworte nur mit -."

    fun questions(reply: String): List<Question> = reply.lines()
        .map { it.trim().trimStart('-', '*', '•', ' ').replace(Regex("^\\d+[.)]\\s*"), "").replace("**", "") }
        .filter { it.endsWith("?") && it.length in 8..100 && !Regex("\\b(name|heißt|adresse)", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        .distinct().take(3).mapIndexed { i, q -> Question("frage$i", q) }

    fun writePrompt(kind: Kind, text: String, facts: List<Pair<String, String>>) =
        "Schreibe eine kurze E-Mail auf Deutsch. " +
            (if (casual(text)) "Herzlich und locker, in der Du-Form." else "Höflich, in der Sie-Form.") + "\nWunsch: \"${text.take(300)}\"\nArt: ${kind.name}\n" +
            facts.joinToString("") { (q, a) -> "$q ${a.take(200)}\n" } +
            "Nutze nur diese Angaben und erfinde nichts dazu. Keine Platzhalter. Erste Zeile: Betreff: und der Betreff. Danach die E-Mail."

    /** Nur übernehmen, was vollständig ist: mit allen knappen Angaben und ohne Lückenfüller. */
    fun read(reply: String, facts: Collection<String>): Written? {
        val lines = reply.replace("**", "").trim().lines()
        val at = lines.indexOfFirst { it.trim().startsWith("Betreff:", true) }
        if (at < 0) return null
        val subject = lines[at].substringAfter(':').trim()
        val body = lines.drop(at + 1).joinToString("\n").trim()
        if (subject.isEmpty() || body.length < 20 || Regex("\\[[^\\]]*\\]|\\{[^}]*\\}|<[^>]*>|XXX").containsMatchIn(body)) return null
        if (facts.any { it.isNotBlank() && it.length <= 25 && !body.contains(it.trim(), true) }) return null
        return Written(subject, body)
    }

    /** Der Text ohne Modell. */
    fun plain(kind: Kind, text: String, answers: Map<String, String>, questions: List<Question>): Written {
        fun a(key: String) = answers[key].orEmpty().trim()
        fun line(prefix: String, key: String, suffix: String = "") = if (a(key).isEmpty()) "" else "$prefix${a(key)}$suffix"
        val body = when (kind.name) {
            "Reservierung" -> "ich möchte gern reservieren" + line(" für ", "personen", if (a("personen") == "1") " Person" else " Personen") +
                line(", Termin: ", "datum") + line(if (a("datum").isEmpty()) ", Uhrzeit: " else " um ", "zeit") + "." + line("\n\n", "extra") +
                "\n\nBitte bestätigen Sie mir kurz, ob das möglich ist."
            "Termin" -> "ich hätte gern einen Termin" + line(". Es geht um: ", "anlass") + "." + line("\nZeitlich passt mir: ", "zeit", ".") +
                "\n\nWelchen Termin können Sie mir anbieten?"
            "Absage" -> "leider muss ich absagen" + line(": ", "anlass") + "." + line("\n\n", "extra") + "\n\nVielen Dank für Ihr Verständnis."
            "Nachfrage" -> "ich wollte nachfragen, wie der Stand ist" + line(" bei: ", "anlass") + "." + line("\nIch warte seit: ", "datum", ".") +
                "\n\nÜber eine kurze Rückmeldung freue ich mich."
            "Kündigung" -> "hiermit kündige ich" + line(": ", "anlass") + (if (a("datum").isEmpty()) " zum nächstmöglichen Zeitpunkt" else " zum ${a("datum")}") + "." +
                line("\nKunden- oder Vertragsnummer: ", "nummer") + "\n\nBitte bestätigen Sie mir die Kündigung und das Vertragsende."
            else -> (listOf(text.trim()) + questions.filter { it.key.startsWith("frage") && a(it.key).isNotEmpty() }.map { "${it.label} ${a(it.key)}" })
                .filter { it.isNotEmpty() }.joinToString("\n")
        }
        val said = message(text)
        if (kind.name == "Freie Mail" && casual(text)) {
            val line = if (said.isEmpty()) body else "ich wollte dir nur sagen, dass $said."
            return Written("Hallo", "Hallo,\n\n$line\n\nLiebe Grüße" + line("\n", "name"))
        }
        val greeting = "Viele Grüße" + line("\n", "name") + line("\nTelefon: ", "telefon")
        val subject = kind.subject.ifEmpty { "Anfrage" } + line(" am ", "datum").takeIf { kind.name == "Reservierung" }.orEmpty()
        return Written(subject, "Guten Tag,\n\n$body\n\n$greeting")
    }
}
