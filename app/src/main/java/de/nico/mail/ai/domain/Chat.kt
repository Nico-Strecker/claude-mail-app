package de.nico.mail.ai.domain

import de.nico.mail.email.domain.Mail

/** Eine Frage an die KI mit ihrer Antwort. [step] sagt, was gerade passiert. */
data class Exchange(val question: String, val answer: String = "", val step: String = "", val used: String = "", val sources: List<Mail> = emptyList(), val trace: List<Trace> = emptyList(),
    /** Die fertige Mail zu dieser Antwort, zum Ansehen und Weiterschreiben. */
    val draft: Prepared? = null,
    /** Antworten zum Antippen, wenn die KI etwas wissen muss. */
    val choices: List<String> = emptyList(),
)

/** Eine von der KI vorbereitete Mail. Gesendet wird nur, was die Person selbst abschickt. */
data class Prepared(
    val id: String, val wish: String, val to: String, val subject: String, val body: String,
    /** Gefüllt, wenn sie auf eine erhaltene Mail antwortet: dann auch als Antwort mit Zitat möglich. */
    val account: String = "", val quote: String = "", val replySubject: String = "",
    /** Der ganze Text, sobald die Person ihn geändert hat. */
    val edited: String? = null, val cc: String = "", val bcc: String = "", val sent: Boolean = false,
)

/** Ein Gespräch; Rückfragen beziehen sich nur auf das, was darin steht. */
data class Chat(val id: Long, val exchanges: List<Exchange> = emptyList()) {
    val title get() = exchanges.firstOrNull()?.question?.take(28) ?: "Neuer Chat"
}
