package de.nico.mail.email.domain

/** Eine von Hand als Spam eingestufte Mail, zum späteren Verbessern der Filter. Ohne Inhalt. */
data class SpamMark(
    val account: String,
    val address: String,
    val subject: String,
    val date: Long,
    /** "Spam", "Vermutlich Spam" oder "Blockiert". */
    val kind: String,
    /** Was die Prüfung zu dem Zeitpunkt selbst gefunden hatte. */
    val seen: List<String>,
)
