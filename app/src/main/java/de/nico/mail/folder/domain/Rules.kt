package de.nico.mail.folder.domain

import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.Mailbox


/** Regeln: eine Mail passt, wenn in irgendeiner Gruppe (ODER) alle Bedingungen (UND) zutreffen. */
object Rules {
    fun hits(rules: List<Rule>, mails: List<Mail>, done: Set<String>): List<Mail> =
        if (rules.isEmpty()) emptyList()
        else mails.filter { m -> m.unread && m.box == Mailbox.INBOX && m.key !in done && rules.any { it.matches(m) } }

    /** Passen mehrere Regeln, entscheidet die erste, die verschiebt; sonst bleibt es bei „gelesen“. */
    fun target(rules: List<Rule>, m: Mail): Mailbox? = rules.firstOrNull { it.action.move != null && it.matches(m) }?.action?.move
}
