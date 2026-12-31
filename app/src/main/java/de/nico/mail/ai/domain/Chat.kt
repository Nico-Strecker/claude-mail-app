package de.nico.mail.ai.domain

import de.nico.mail.email.domain.Mail

/** Eine Frage an die KI mit ihrer Antwort. [step] sagt, was gerade passiert. */
data class Exchange(val question: String, val answer: String = "", val step: String = "", val used: String = "", val sources: List<Mail> = emptyList(), val trace: List<Trace> = emptyList())

/** Ein Gespräch; Rückfragen beziehen sich nur auf das, was darin steht. */
data class Chat(val id: Long, val exchanges: List<Exchange> = emptyList()) {
    val title get() = exchanges.firstOrNull()?.question?.take(28) ?: "Neuer Chat"
}
