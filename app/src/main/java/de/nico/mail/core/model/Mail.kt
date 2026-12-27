package de.nico.mail.core.model

import de.nico.mail.core.domain.Categorize
import de.nico.mail.core.domain.Spam



data class Account(
    val email: String,
    val password: String,
    val imapHost: String,
    val imapPort: Int,
    val smtpHost: String,
    val smtpPort: Int,
)

data class Mail(
    val account: String,
    val uid: Long,
    val from: String,
    val fromAddress: String,
    val subject: String,
    val date: Long,
    val unread: Boolean,
    val bulk: Boolean,
    val attachments: List<String> = emptyList(),
    val preview: String = "",
    val box: Mailbox = Mailbox.INBOX,
    /** Prüfergebnisse des Mailservers aus den Kopfzeilen. */
    val dmarcFail: Boolean = false,
    val spfFail: Boolean = false,
    val serverSpam: Boolean = false,
    /** Weder SPF noch DMARC eingerichtet und keine gültige DKIM-Signatur: der Absender ist nicht nachweisbar. */
    val unverified: Boolean = false,
    /** Die Mail trägt eine DKIM-Signatur, die nicht aufgeht. */
    val brokenSignature: Boolean = false,
    /** Größe auf dem Server in Bytes. */
    val size: Long = 0,
) {
    val hasAttachment get() = attachments.isNotEmpty()
    val key get() = "$account/$box/$uid"
    // Nur einmal je Mail berechnen: bei vollen Postfächern zählt das
    val category: String by lazy { Categorize.of(fromAddress, bulk) }
    val relevant get() = category.isEmpty()
}

enum class Mailbox(val label: String) {
    INBOX("Posteingang"), DRAFTS("Entwürfe"), SENT("Gesendet"), ARCHIVE("Archiv"), TRASH("Papierkorb"), SPAM("Spam")
}

/** Vorgemerktes Verschieben; [key] entspricht [Mail.key]. */
data class PendingMove(val account: String, val box: Mailbox, val uid: Long, val to: Mailbox, val tries: Int = 0) {
    val key get() = "$account/$box/$uid"
}
