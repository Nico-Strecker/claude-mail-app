package de.nico.mail.insights

import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Settings
import de.nico.mail.insights.ui.CleanupViewModel
import de.nico.mail.insights.ui.SenderActions
import de.nico.mail.insights.ui.StatsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SenderViewModelsTest {
    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()

    private fun mail(uid: Long, from: String) = Mail("ich@test.de", uid, from, "$from@beispiel.de", "Hallo", 1000 + uid, true, false)
    private val mails = MutableStateFlow(listOf(mail(1, "anna"), mail(2, "bert"), mail(3, "bert")))

    @Test fun statisticsCountPerAccountAndSender() {
        val accounts = MutableStateFlow(listOf(Account("ich@test.de", "geheim", "imap.test.de", 993, "smtp.test.de", 465)))
        val model = StatsViewModel(accounts, MutableStateFlow(null), mails, MutableStateFlow(false), MutableStateFlow(Settings())) { 10L to 100L }
        assertEquals(3, model.state.value.accounts.single().count)
        assertEquals(10L to 100L, model.state.value.accounts.single().quota)
        assertEquals(listOf("bert@beispiel.de", "anna@beispiel.de"), model.state.value.senders.map { it.address })
    }

    @Test fun cleanupListsTheNoisiestFirst() {
        val model = CleanupViewModel(mails, MutableStateFlow(false), MutableStateFlow(setOf("anna@beispiel.de")), MutableStateFlow(Settings()), SenderActions({}, { _, _ -> }, {}))
        val senders = model.state.value.senders
        assertEquals(listOf(2, 1), senders.map { it.count })
        assertEquals(listOf(false, true), senders.map { it.canUnsubscribe })
    }
}
