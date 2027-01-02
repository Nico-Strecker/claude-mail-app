package de.nico.mail.maillist.ui

import de.nico.mail.core.domain.Risk
import de.nico.mail.core.model.Attachment
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.model.Settings
import de.nico.mail.core.model.SwipeAction
import de.nico.mail.maillist.domain.SortMode

/** Alles, was Mail-Liste und Auswahlleiste von außen brauchen; mehr sehen sie nicht. */
interface MailListHost {
    var selected: Set<String>
    /** Mails, für die gerade ein virtueller Ordner gewählt wird. */
    var assigning: List<Mail>
    val settings: Settings
    val sort: SortMode
    val busy: Boolean
    val loadingOlder: Boolean
    val starting: Boolean

    fun risk(mail: Mail): Risk
    fun trustedSender(mail: Mail): Boolean
    fun open(mail: Mail)
    fun swipe(mail: Mail, action: SwipeAction)
    fun attachment(mail: Mail, name: String, use: (Attachment, ByteArray) -> Unit)
    fun fail(text: String?)
    fun filteredBy(address: String): Boolean
    fun moreFrom(address: String)
    fun markRead(list: List<Mail>, read: Boolean)
    fun move(list: List<Mail>, to: Mailbox)
    fun saveSettings(s: Settings)
}
