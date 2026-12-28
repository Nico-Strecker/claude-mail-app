package de.nico.mail.folder.domain

import de.nico.mail.email.domain.Mailbox
import de.nico.mail.App
import de.nico.mail.email.domain.Mail


enum class Field(val label: String) { FROM("Absender"), SUBJECT("Betreff"), ATTACHMENT("Anhang"), AGE("Älter als") }

data class Condition(val field: Field, val value: String) {
    fun matches(m: Mail) = when (field) {
        Field.FROM -> m.from.contains(value, true) || m.fromAddress.contains(value, true)
        Field.SUBJECT -> m.subject.contains(value, true)
        Field.ATTACHMENT -> m.hasAttachment
        Field.AGE -> value.toLongOrNull()?.let { m.date < System.currentTimeMillis() - it * 86_400_000L } == true
    }
}

enum class TickerMode(val label: String) { BOTH("Neu und ungelesen"), NEW("Nur neu"), UNREAD("Nur ungelesen"), NONE("Nichts") }

/** Virtueller Ordner: die Mail bleibt im Postfach, die Zuordnung gibt es nur in der App. */
data class Folder(
    val name: String,
    val conditions: List<Condition> = emptyList(),
    val hide: Boolean = false,
    val ticker: TickerMode = TickerMode.BOTH,
    /** Von Hand zugeordnete Mails (Mail.key). */
    val manual: Set<String> = emptySet(),
    /** true: alle Bedingungen müssen zutreffen (UND), sonst reicht eine (ODER). */
    val all: Boolean = false,
) {
    fun matches(m: Mail) = m.key in manual ||
        conditions.isNotEmpty() && if (all) conditions.all { it.matches(m) } else conditions.any { it.matches(m) }
}

/** Markiert passende neue Mails als gelesen. [since] = 0 gilt auch für vorhandene. */
/** Was eine Regel mit passenden Mails tut; [move] ist das Ziel auf dem Server. */
enum class RuleAction(val label: String, val move: Mailbox? = null) {
    READ("Als gelesen markieren"), ARCHIVE("Archivieren", Mailbox.ARCHIVE),
    TRASH("In den Papierkorb", Mailbox.TRASH), SPAM("Als Spam ablegen", Mailbox.SPAM), RELEVANT("Immer in Relevant"), SILENT("Nicht benachrichtigen");

    /** Diese Aktion markiert gelesen (und verschiebt ggf.); die anderen beiden ordnen nur ein. */
    val marks get() = this != RELEVANT && this != SILENT
}

data class Rule(val name: String, val groups: List<List<Condition>>, val since: Long = 0, val action: RuleAction = RuleAction.READ) {
    // "Älter als" meint immer auch vorhandene Mails
    fun matches(m: Mail) = groups.any { g ->
        g.isNotEmpty() && (m.date >= since || g.any { it.field == Field.AGE }) && g.all { it.matches(m) }
    }
}
