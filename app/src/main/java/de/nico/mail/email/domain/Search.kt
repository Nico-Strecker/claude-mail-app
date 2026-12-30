package de.nico.mail.email.domain

/** Such-Filter; leere Felder zählen nicht. */
data class SearchQuery(
    val text: String = "",
    val from: String = "",
    val subject: String = "",
    val body: String = "",
    val unread: Boolean = false,
    val attachment: Boolean = false,
    val since: Long = 0,
    val until: Long = 0,
) {
    val isEmpty get() = text.isBlank() && from.isBlank() && subject.isBlank() && body.isBlank() && !unread && !attachment && since == 0L && until == 0L

    /** Was sich immer am Gerät prüfen lässt. */
    fun accepts(m: Mail) = (!unread || m.unread) && (!attachment || m.hasAttachment) && m.date >= since && (until == 0L || m.date < until)

    /** Sofort-Treffer aus den schon geladenen Mails, bevor der Server antwortet. */
    fun matchesLocally(m: Mail): Boolean {
        fun has(value: String, vararg where: String) = value.isBlank() || where.any { it.contains(value.trim(), true) }
        return accepts(m) && has(text, m.from, m.fromAddress, m.subject, m.preview) &&
            has(from, m.from, m.fromAddress) && has(subject, m.subject) && has(body, m.preview)
    }
}
