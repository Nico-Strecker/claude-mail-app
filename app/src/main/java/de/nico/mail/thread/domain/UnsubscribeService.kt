package de.nico.mail.thread.domain

import de.nico.mail.core.domain.Unsubscribe
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Outgoing
import de.nico.mail.core.network.MailClient
import de.nico.mail.core.network.oneClickUnsubscribe


/** Wie die Abmeldung ausging. */
sealed interface Unsubscribed {
    data object Done : Unsubscribed
    data object MailSent : Unsubscribed
    /** Nur im Browser möglich; die Oberfläche öffnet die Adresse. */
    data class Browser(val url: String) : Unsubscribed
    data object Unavailable : Unsubscribed
}

/** Abmelden über den sichersten angebotenen Weg: One-Click, dann Mail, dann Browser. */
class UnsubscribeService(
    private val post: (String) -> Unit = ::oneClickUnsubscribe,
    private val send: (Account, Outgoing) -> Unit = { account, mail -> MailClient.send(account, mail) },
) {
    /** Blockiert; nicht im Oberflächen-Thread aufrufen. */
    fun run(account: Account, header: String, oneClick: Boolean): Unsubscribed {
        val url = Unsubscribe.https(header)
        val address = Unsubscribe.mailto(header)
        return when {
            url != null && oneClick -> Unsubscribed.Done.also { post(url) }
            address != null -> Unsubscribed.MailSent.also { send(account, Outgoing(address, "", "", "unsubscribe", "unsubscribe", emptyList())) }
            url != null -> Unsubscribed.Browser(url)
            else -> Unsubscribed.Unavailable
        }
    }
}
