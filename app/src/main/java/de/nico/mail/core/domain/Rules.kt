package de.nico.mail.core.domain

import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.model.Rule



/** Regeln: eine Mail passt, wenn in irgendeiner Gruppe (ODER) alle Bedingungen (UND) zutreffen. */
object Rules {
    fun hits(rules: List<Rule>, mails: List<Mail>, done: Set<String>): List<Mail> =
        if (rules.isEmpty()) emptyList()
        else mails.filter { m -> m.unread && m.box == Mailbox.INBOX && m.key !in done && rules.any { it.matches(m) } }
}
