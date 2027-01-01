package de.nico.mail.folders.domain

import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox

/** Ungelesenes einer Kategorie, das nach einigen Tagen von selbst als gelesen gelten soll. */
object AutoRead {
    /** Schlüssel wie [Mail.category] (leer = Relevant) und wie er angezeigt wird. */
    val categories = listOf("Werbung" to "Werbung", "Newsletter" to "Newsletter", "Social" to "Social", "Updates" to "Updates", "" to "Relevant")

    /** [except] enthält Adressen oder Domains, die ungelesen bleiben. */
    fun excepted(address: String, except: Set<String>): Boolean {
        val a = address.lowercase()
        val domain = a.substringAfter('@')
        return except.any { e -> val x = e.lowercase().removePrefix("@"); a == x || domain == x || domain.endsWith(".$x") }
    }

    fun due(days: Map<String, Int>, except: Set<String>, mails: List<Mail>, now: Long): List<Mail> =
        if (days.isEmpty()) emptyList()
        else mails.filter { m ->
            val after = days[m.category] ?: return@filter false
            m.unread && m.box == Mailbox.INBOX && after > 0 && now - m.date > after * 86_400_000L && !excepted(m.fromAddress, except)
        }
}
