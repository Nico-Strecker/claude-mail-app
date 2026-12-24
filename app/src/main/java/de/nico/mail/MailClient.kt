package de.nico.mail

import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import java.util.Date
import java.util.Properties
import javax.mail.Authenticator
import javax.mail.FetchProfile
import javax.mail.Flags
import javax.mail.Folder as ImapBox
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.UIDFolder
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeUtility

data class Mail(
    val account: String,
    val uid: Long,
    val from: String,
    val fromAddress: String,
    val subject: String,
    val date: Long,
    val unread: Boolean,
    val bulk: Boolean,
) {
    val category: String
        get() {
            val a = fromAddress.lowercase()
            val social = listOf("facebook", "instagram", "linkedin", "twitter", "x.com", "tiktok", "reddit", "discord", "xing")
            val domain = a.substringAfter('@')
            return when {
                social.any { domain == it || domain.startsWith("$it.") || domain.contains(".$it.") } -> "Social"
                a.startsWith("newsletter") || a.startsWith("news@") -> "Newsletter"
                bulk -> "Werbung"
                a.startsWith("noreply") || a.startsWith("no-reply") || a.startsWith("notification") -> "Updates"
                else -> ""
            }
        }
    val relevant get() = category.isEmpty()
}

data class Body(val text: String, val html: String?, val attachments: List<String>)

/** IMAP/SMTP, immer verschlüsselt und mit Prüfung des Servernamens. */
object MailClient {
    private fun imapProps() = Properties().apply {
        put("mail.store.protocol", "imaps")
        put("mail.imaps.ssl.enable", "true")
        put("mail.imaps.ssl.checkserveridentity", "true")
        put("mail.imaps.connectiontimeout", "15000")
        put("mail.imaps.timeout", "30000")
        put("mail.imaps.peek", "true")
    }

    private fun <T> withStore(a: Account, block: (IMAPStore) -> T): T {
        val store = Session.getInstance(imapProps()).getStore("imaps") as IMAPStore
        store.connect(a.imapHost, a.imapPort, a.email, a.password)
        try {
            return block(store)
        } finally {
            runCatching { store.close() }
        }
    }

    private fun <T> withInbox(a: Account, block: (IMAPStore, IMAPFolder) -> T): T = withStore(a) { store ->
        val inbox = store.getFolder("INBOX") as IMAPFolder
        inbox.open(ImapBox.READ_WRITE)
        try {
            block(store, inbox)
        } finally {
            // false: nie nebenbei als gelöscht markierte Mails endgültig entfernen
            runCatching { inbox.close(false) }
        }
    }

    fun check(a: Account) = withInbox(a) { _, _ -> }

    fun load(a: Account, limit: Int = 200): List<Mail> = withInbox(a) { _, inbox ->
        val count = inbox.messageCount
        if (count == 0) return@withInbox emptyList()
        val messages = inbox.getMessages(maxOf(1, count - limit + 1), count)
        inbox.fetch(messages, FetchProfile().apply {
            add(FetchProfile.Item.ENVELOPE)
            add(FetchProfile.Item.FLAGS)
            add(UIDFolder.FetchProfileItem.UID)
            add("List-Unsubscribe")
            add("Precedence")
        })
        messages.filterNot { it.isSet(Flags.Flag.DELETED) }.map { m ->
            val sender = m.from?.firstOrNull() as? InternetAddress
            Mail(
                account = a.email,
                uid = inbox.getUID(m),
                from = sender?.personal ?: sender?.address ?: "Unbekannt",
                fromAddress = sender?.address ?: "",
                subject = m.subject ?: "(kein Betreff)",
                date = (m.receivedDate ?: m.sentDate ?: Date(0)).time,
                unread = !m.isSet(Flags.Flag.SEEN),
                bulk = m.getHeader("List-Unsubscribe") != null ||
                    m.getHeader("Precedence")?.any { it.equals("bulk", true) } == true,
            )
        }
    }

    fun body(a: Account, uid: Long): Body = withInbox(a) { _, inbox ->
        val m = inbox.getMessageByUID(uid) ?: error("Mail nicht mehr vorhanden")
        var text = ""
        var html: String? = null
        val files = mutableListOf<String>()
        fun walk(p: Part, depth: Int) {
            if (depth > 8) return
            val name = p.fileName
            if (Part.ATTACHMENT.equals(p.disposition, true) || (name != null && !p.isMimeType("text/*"))) {
                files += name?.let { MimeUtility.decodeText(it) } ?: "Anhang"
            } else if (p.isMimeType("text/plain")) {
                text += p.content.toString()
            } else if (p.isMimeType("text/html")) {
                html = (html ?: "") + p.content.toString()
            } else if (p.isMimeType("multipart/*")) {
                val mp = p.content as Multipart
                for (i in 0 until mp.count) walk(mp.getBodyPart(i), depth + 1)
            }
        }
        walk(m, 0)
        inbox.setFlags(arrayOf(m), Flags(Flags.Flag.SEEN), true)
        Body(text, html, files)
    }

    fun setRead(a: Account, uid: Long, read: Boolean) = withInbox(a) { _, inbox ->
        inbox.getMessageByUID(uid)?.setFlag(Flags.Flag.SEEN, read)
    }

    /** Verschiebt in den Papierkorb oder ins Archiv des Anbieters. */
    fun move(a: Account, uid: Long, action: SwipeAction) = withInbox(a) { store, inbox ->
        val m = inbox.getMessageByUID(uid) ?: return@withInbox
        val (attribute, names) = if (action == SwipeAction.TRASH) {
            "\\Trash" to listOf("trash", "papierkorb", "gelöscht", "deleted", "deleted items")
        } else {
            "\\Archive" to listOf("archive", "archiv", "all mail", "alle nachrichten")
        }
        val all = store.defaultFolder.list("*").map { it as IMAPFolder }
        val target = all.firstOrNull { f -> f.attributes.any { it.equals(attribute, true) } }
            ?: all.firstOrNull { f -> action == SwipeAction.ARCHIVE && f.attributes.any { it.equals("\\All", true) } }
            ?: all.firstOrNull { it.name.lowercase() in names }
            ?: error("Kein Ordner für ${action.label} auf dem Server gefunden")
        val messages: Array<Message> = arrayOf(m)
        if (store.hasCapability("MOVE")) {
            inbox.moveMessages(messages, target)
        } else {
            inbox.copyMessages(messages, target)
            m.setFlag(Flags.Flag.DELETED, true)
            if (store.hasCapability("UIDPLUS")) inbox.expunge(messages)
        }
    }

    fun send(a: Account, to: String, subject: String, text: String) {
        val props = Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.ssl.checkserveridentity", "true")
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "30000")
            if (a.smtpPort == 465) {
                put("mail.smtp.ssl.enable", "true")
            } else {
                put("mail.smtp.starttls.enable", "true")
                put("mail.smtp.starttls.required", "true")
            }
        }
        val session = Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication() = PasswordAuthentication(a.email, a.password)
        })
        val message = MimeMessage(session).apply {
            setFrom(InternetAddress(a.email))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(to, true))
            setSubject(subject, "UTF-8")
            setText(text, "UTF-8")
            sentDate = Date()
        }
        session.getTransport("smtp").use { t ->
            t.connect(a.smtpHost, a.smtpPort, a.email, a.password)
            t.sendMessage(message, message.allRecipients)
        }
    }
}
