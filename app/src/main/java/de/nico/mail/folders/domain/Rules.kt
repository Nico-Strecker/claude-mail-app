package de.nico.mail.folders.domain

import de.nico.mail.core.model.RuleAction
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.model.Rule



/** Regeln: eine Mail passt, wenn in irgendeiner Gruppe (ODER) alle Bedingungen (UND) zutreffen. */
object Rules {
    fun hits(rules: List<Rule>, mails: List<Mail>, done: Set<String>): List<Mail> =
        if (rules.isEmpty()) emptyList()
        else mails.filter { m -> m.unread && m.box == Mailbox.INBOX && m.key !in done && rules.any { it.action.marks && it.matches(m) } }

    /** Gehört die Mail nach Relevant, weil eine Regel das sagt? Gilt auch für ältere und gelesene. */
    fun pinned(rules: List<Rule>, m: Mail): Boolean =
        rules.any { it.action == RuleAction.RELEVANT && it.copy(since = 0).matches(m) }

    /** Für diese Mail soll nichts aufpoppen. */
    fun muted(rules: List<Rule>, m: Mail): Boolean =
        rules.any { it.action == RuleAction.SILENT && it.copy(since = 0).matches(m) }

    fun relevant(rules: List<Rule>, m: Mail): Boolean = m.relevant || pinned(rules, m)

    /** Passen mehrere Regeln, entscheidet die erste, die verschiebt; sonst bleibt es bei „gelesen“. */
    fun target(rules: List<Rule>, m: Mail): Mailbox? = rules.firstOrNull { it.action.move != null && it.matches(m) }?.action?.move
}
