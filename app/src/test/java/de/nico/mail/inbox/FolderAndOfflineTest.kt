package de.nico.mail.inbox

import de.nico.mail.core.domain.Spam
import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetupTest
import de.nico.mail.core.domain.OfflineStore
import de.nico.mail.core.domain.Risk
import de.nico.mail.core.domain.Verdict
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Body
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.model.Outgoing
import de.nico.mail.core.model.Settings
import de.nico.mail.core.network.MailClient
import de.nico.mail.inbox.data.OfflineKeeper
import de.nico.mail.inbox.ui.BoxController
import javax.mail.internet.MimeMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Ordner-Nachladen und Offline-Vorrat gegen einen lokalen Testserver. */
class FolderAndOfflineTest {
    private lateinit var server: GreenMail
    private lateinit var account: Account
    private val problems = mutableListOf<String?>()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var last: Job? = null

    private class FakeStore : OfflineStore {
        val saved = mutableMapOf<String, Body>()
        var writes = 0
        override fun hasBody(m: Mail) = m.key in saved
        override fun saveBody(m: Mail, b: Body) {
            saved[m.key] = b
            writes++
        }
        override fun pruneBodies(cutoff: Long, accounts: List<String>, keep: List<Mail>) {}
    }

    @Before fun start() {
        server = GreenMail(arrayOf(ServerSetupTest.IMAPS, ServerSetupTest.SMTPS))
        server.start()
        server.setUser("me@test.de", "me@test.de", "geheim")
        val store = server.imaps.createStore()
        store.connect("me@test.de", "geheim")
        val junk = store.getFolder("Junk")
        junk.create(javax.mail.Folder.HOLDS_MESSAGES)
        junk.appendMessages(Array(60) { n ->
            MimeMessage(javax.mail.Session.getInstance(java.util.Properties())).apply {
                setFrom("werbung@example.org")
                subject = "Spam $n"
                setText("Text $n")
            }
        })
        store.close()
        MailClient.testProps = mapOf(
            "mail.imaps.ssl.trust" to "*", "mail.smtp.ssl.trust" to "*",
            "mail.imaps.ssl.checkserveridentity" to "false", "mail.smtp.ssl.checkserveridentity" to "false",
            "mail.smtp.ssl.enable" to "true",
        )
        account = Account("me@test.de", "geheim", "127.0.0.1", server.imaps.port, "127.0.0.1", server.smtps.port)
    }

    @After fun stop() {
        MailClient.disconnect()
        MailClient.testProps = emptyMap()
        server.stop()
    }

    private fun run(block: suspend () -> Unit): Job = scope.launch { block() }.also { last = it }

    private fun done() = runBlocking { last?.join() }

    @Test fun folderLoadsInPagesUntilTheEnd() {
        val box = BoxController({ _, block -> run(block) }, { listOf(account) }, { false }, { problems.add(it) }, { problems.add(it) })
        box.load(Mailbox.SPAM)
        done()
        assertEquals(25, box.mails.size)
        box.loadOlder(Mailbox.SPAM)
        done()
        assertEquals(50, box.mails.size)
        box.loadOlder(Mailbox.SPAM)
        done()
        assertEquals(60, box.mails.size)
        assertEquals(60, box.mails.map { it.uid }.distinct().size)
        // Am Ende angekommen: nichts wird doppelt, nichts meldet einen Fehler
        box.loadOlder(Mailbox.SPAM)
        done()
        box.loadOlder(Mailbox.SPAM)
        done()
        assertEquals(60, box.mails.size)
        assertEquals(false, box.loadingOlder)
        assertEquals(emptyList<String?>(), problems)
    }

    @Test fun movedMailsStayHidden() {
        val box = BoxController({ _, block -> run(block) }, { listOf(account) }, { it.subject == "Spam 59" }, { problems.add(it) }, { problems.add(it) })
        box.load(Mailbox.SPAM)
        done()
        assertEquals(24, box.mails.size)
    }

    @Test fun offlineFetchesMissingTextsOnce() {
        repeat(30) { MailClient.send(account, Outgoing("me@test.de", "", "", "n$it", "Inhalt $it", emptyList())) }
        val mails = MailClient.load(account, limit = 100)
        val store = FakeStore()
        val keeper = OfflineKeeper(store)
        val settings = Settings(offlineDays = 7, offlineMin = 0)
        fun keep() {
            keeper.keep(mails, settings, listOf(account), ::run, { m, _ -> m.key to Verdict(Risk.NONE) }, {})
            done()
        }
        keep()
        assertEquals(30, store.saved.size)
        assertEquals(0, keeper.left)
        keep()
        assertEquals(30, store.writes)
    }
}
