package de.nico.mail

import de.nico.mail.data.*
import de.nico.mail.domain.*
import de.nico.mail.ui.*

import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetupTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Echte IMAP/SMTP-Abläufe gegen einen lokalen Testserver. */
class MailClientTest {
    private lateinit var server: GreenMail
    private lateinit var account: Account

    @Before fun start() {
        server = GreenMail(arrayOf(ServerSetupTest.IMAPS, ServerSetupTest.SMTPS))
        server.start()
        server.setUser("me@test.de", "me@test.de", "geheim")
        val imap = server.imaps
        listOf("Trash", "Archive", "Sent", "Drafts", "Junk").forEach {
            val store = imap.createStore()
            store.connect("me@test.de", "geheim")
            store.getFolder(it).create(javax.mail.Folder.HOLDS_MESSAGES)
            store.close()
        }
        // Nur im Test: dem selbstsignierten Zertifikat vertrauen
        MailClient.testProps = mapOf(
            "mail.imaps.ssl.trust" to "*", "mail.smtp.ssl.trust" to "*",
            "mail.imaps.ssl.checkserveridentity" to "false", "mail.smtp.ssl.checkserveridentity" to "false",
            "mail.smtp.ssl.enable" to "true",
        )
        account = Account("me@test.de", "geheim", "127.0.0.1", imap.port, "127.0.0.1", server.smtps.port)
    }

    @After fun stop() {
        MailClient.disconnect()
        MailClient.testProps = emptyMap()
        server.stop()
    }

    @Test fun sendReadMoveDelete() {
        val files = listOf(
            OutFile("notiz.txt", "text/plain", "hallo".toByteArray(), false),
            OutFile("bild.png", "image/png", byteArrayOf(1, 2, 3), true),
        )
        MailClient.send(account, Outgoing("me@test.de", "", "", "Grüße", "Hallo **du**\n[Bild: bild.png]", true, files))

        val mail = MailClient.load(account).single()
        assertEquals("Grüße", mail.subject)
        assertTrue(mail.unread)
        assertTrue(mail.hasAttachment)

        val body = MailClient.body(account, Mailbox.INBOX, mail.uid)
        assertTrue(body.text.contains("Hallo"))
        assertTrue(body.html!!.contains("<b>du</b>"))
        assertTrue(body.html!!.contains("data:image/png;base64,"))
        val a = body.attachments.single()
        assertEquals("notiz.txt", a.name)
        assertEquals("hallo", String(MailClient.attachmentBytes(account, Mailbox.INBOX, mail.uid, a.index)))
        assertTrue(!MailClient.load(account).single().unread)

        assertEquals(1, MailClient.search(account, "Grüße".take(2)).count { it.box == Mailbox.INBOX })

        MailClient.move(account, Mailbox.INBOX, listOf(mail.uid), Mailbox.ARCHIVE)
        assertTrue(MailClient.load(account).isEmpty())
        assertEquals(1, MailClient.load(account, Mailbox.ARCHIVE).size)
        assertEquals(1, MailClient.load(account, Mailbox.SENT).size)
    }

    @Test fun olderMailsInPages() {
        repeat(5) { MailClient.send(account, Outgoing("me@test.de", "", "", "n$it", "x", false, emptyList())) }
        val newest = MailClient.load(account, limit = 2)
        assertEquals(listOf("n3", "n4"), newest.map { it.subject })
        val older = MailClient.loadOlder(account, newest.minOf { it.uid }, 2)
        assertEquals(listOf("n1", "n2"), older.map { it.subject })
        assertEquals(listOf("n0"), MailClient.loadOlder(account, older.minOf { it.uid }, 2).map { it.subject })
    }

    @Test fun draftsAndTrashBySender() {
        MailClient.saveDraft(account, Outgoing("unfertig", "", "", "Entwurf", "…", false, emptyList()))
        assertEquals("Entwurf", MailClient.load(account, Mailbox.DRAFTS).single().subject)
        repeat(2) { MailClient.send(account, Outgoing("me@test.de", "", "", "n$it", "x", false, emptyList())) }
        MailClient.trashFrom(account, "me@test.de")
        assertTrue(MailClient.load(account).isEmpty())
        assertEquals(2, MailClient.load(account, Mailbox.TRASH).size)
    }
}
