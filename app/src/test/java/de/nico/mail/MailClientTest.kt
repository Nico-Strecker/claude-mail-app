package de.nico.mail


import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetupTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import de.nico.mail.email.domain.Account
import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.Mailbox
import de.nico.mail.email.domain.OutFile
import de.nico.mail.email.domain.Outgoing
import de.nico.mail.email.domain.SearchQuery
import de.nico.mail.email.infrastructure.MailClient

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

    /** Treffer im Posteingang, so wie die App sie zusammensetzt. */
    private fun find(q: SearchQuery): List<Mail> {
        val ids = mutableMapOf<Mailbox, List<Long>>()
        MailClient.searchIds(account, q) { box, list -> ids[box] = list }
        return MailClient.byUids(account, Mailbox.INBOX, ids[Mailbox.INBOX].orEmpty()).filter(q::accepts)
    }

    @Test fun sendReadMoveDelete() {
        val files = listOf(
            OutFile("notiz.txt", "text/plain", "hallo".toByteArray(), false),
            OutFile("bild.png", "image/png", byteArrayOf(1, 2, 3), true),
        )
        MailClient.send(account, Outgoing("me@test.de", "", "", "Grüße", "Hallo du\n[Bild: bild.png]", files))

        val mail = MailClient.load(account).single()
        assertEquals("Grüße", mail.subject)
        assertTrue(mail.unread)
        assertEquals(listOf("notiz.txt"), mail.attachments)

        val body = MailClient.body(account, Mailbox.INBOX, mail.uid)
        // Der Sammelabruf fürs Offline-Lesen liefert dasselbe
        val bulk = mutableMapOf<Long, String>()
        MailClient.bodies(account, Mailbox.INBOX, listOf(mail.uid, 999_999L)) { uid, b -> bulk[uid] = b.text }
        assertEquals(mapOf(mail.uid to body.text), bulk)
        assertTrue(body.text.contains("Hallo"))
        assertTrue(body.html!!.contains("Hallo du<br>"))
        assertTrue(body.html!!.contains("data:image/png;base64,"))
        val a = body.attachments.single()
        assertEquals("notiz.txt", a.name)
        assertEquals("hallo", String(MailClient.attachmentBytes(account, Mailbox.INBOX, mail.uid, a.index)))
        assertTrue(!MailClient.load(account).single().unread)

        assertEquals(1, find(SearchQuery(text = "Gr")).size)
        assertEquals(1, find(SearchQuery(subject = "Gr", from = "me@test.de")).size)
        assertTrue(find(SearchQuery(subject = "gibtsnicht")).isEmpty())
        // Schon gelesen
        assertTrue(find(SearchQuery(unread = true)).isEmpty())
        assertEquals(1, find(SearchQuery(attachment = true, since = System.currentTimeMillis() - 3_600_000)).size)
        assertTrue(find(SearchQuery(until = System.currentTimeMillis() - 86_400_000)).isEmpty())

        MailClient.move(account, Mailbox.INBOX, listOf(mail.uid), Mailbox.ARCHIVE)
        assertTrue(MailClient.load(account).isEmpty())
        assertEquals(1, MailClient.load(account, Mailbox.ARCHIVE).size)
        assertEquals(1, MailClient.load(account, Mailbox.SENT).size)
    }

    @Test fun olderMailsInPages() {
        repeat(5) { MailClient.send(account, Outgoing("me@test.de", "", "", "n$it", "x", emptyList())) }
        val newest = MailClient.load(account, limit = 2)
        assertEquals(listOf("n3", "n4"), newest.map { it.subject })
        val older = MailClient.loadOlder(account, newest.minOf { it.uid }, 2)
        assertEquals(listOf("n1", "n2"), older.map { it.subject })
        assertEquals(listOf("n0"), MailClient.loadOlder(account, older.minOf { it.uid }, 2).map { it.subject })
    }

    @Test fun syncOnlyFetchesChanges() {
        repeat(3) { MailClient.send(account, Outgoing("me@test.de", "", "", "n$it", "x", emptyList())) }
        val first = MailClient.load(account)
        assertTrue(first.all { it.size > 0 })
        MailClient.setRead(account, Mailbox.INBOX, listOf(first[0].uid), true)
        MailClient.move(account, Mailbox.INBOX, listOf(first[1].uid), Mailbox.TRASH)
        MailClient.send(account, Outgoing("me@test.de", "", "", "neu", "x", emptyList()))
        // Bekanntes behält seine Daten, nur der Status kommt vom Server
        val second = MailClient.load(account, limit = 1, known = first.associate { it.uid to it.copy(from = "alt") })
        assertEquals(listOf("n0", "n2", "neu"), second.map { it.subject })
        assertTrue(!second[0].unread)
        assertEquals("alt", second[1].from)
    }

    @Test fun draftsAndTrashBySender() {
        MailClient.saveDraft(account, Outgoing("unfertig", "", "", "Entwurf", "…", emptyList()))
        assertEquals("Entwurf", MailClient.load(account, Mailbox.DRAFTS).single().subject)
        repeat(2) { MailClient.send(account, Outgoing("me@test.de", "", "", "n$it", "x", emptyList())) }
        MailClient.trashFrom(account, "me@test.de")
        assertTrue(MailClient.load(account).isEmpty())
        assertEquals(2, MailClient.load(account, Mailbox.TRASH).size)
    }

    @Test fun draftIsReplacedNotDuplicated() {
        fun subjects() = MailClient.load(account, Mailbox.DRAFTS).map { it.subject }
        MailClient.saveDraft(account, Outgoing("", "", "", "erster Stand", "a", emptyList()), "kennung")
        MailClient.saveDraft(account, Outgoing("", "", "", "zweiter Stand", "ab", emptyList()), "kennung")
        assertEquals(listOf("zweiter Stand"), subjects())
        MailClient.dropDraft(account, "kennung")
        assertEquals(emptyList<String>(), subjects())
    }

    @Test fun spamOpensWhileBackgroundWorkHoldsTheConnection() {
        MailClient.send(account, Outgoing("me@test.de", "", "", "lang", "x", emptyList()))
        val uid = MailClient.load(account).single().uid
        val busy = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        // Wie ein langer Offline-Download: hält die Hintergrund-Verbindung fest
        val background = kotlin.concurrent.thread {
            MailClient.bodies(account, Mailbox.INBOX, listOf(uid)) { _, _ ->
                busy.countDown()
                release.await(30, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
        assertTrue(busy.await(10, java.util.concurrent.TimeUnit.SECONDS))
        assertTrue(MailClient.load(account, Mailbox.SPAM).isEmpty())
        // Fertig, obwohl die lange Aufgabe noch läuft
        assertTrue(background.isAlive)
        release.countDown()
        background.join()
    }

    @Test fun hugeMailIsCutInsteadOfFillingTheMemory() {
        MailClient.send(account, Outgoing("me@test.de", "", "", "riesig", "Zufallstext äöü ".repeat(400_000), emptyList()))
        val uid = MailClient.load(account).single().uid
        val text = MailClient.body(account, Mailbox.INBOX, uid).text
        assertEquals(MailClient.MAX_TEXT, text.length)
        assertTrue(text.startsWith("Zufallstext äöü"))
        var bulk = 0
        MailClient.bodies(account, Mailbox.INBOX, listOf(uid)) { _, body -> bulk = body.text.length }
        assertEquals(MailClient.MAX_TEXT, bulk)
        // Gekürzt wird gemeldet, und gespeichert kommt trotzdem alles an
        val body = MailClient.body(account, Mailbox.INBOX, uid)
        assertTrue(body.cut)
        assertTrue(body.textBytes > MailClient.HUGE_TEXT)
        val full = java.io.ByteArrayOutputStream().also { MailClient.writeText(account, Mailbox.INBOX, uid, it) }
        assertEquals("Zufallstext äöü ".repeat(400_000).trimEnd(), full.toString("UTF-8").trimEnd())
    }

    @Test fun shortMailIsNotMarkedAsCut() {
        MailClient.send(account, Outgoing("me@test.de", "", "", "kurz", "x".repeat(100), emptyList()))
        assertEquals(false, MailClient.body(account, Mailbox.INBOX, MailClient.load(account).single().uid).cut)
    }
}
