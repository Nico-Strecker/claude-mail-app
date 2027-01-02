package de.nico.mail.accounts

import de.nico.mail.accounts.ui.SetupViewModel
import de.nico.mail.accounts.ui.providers
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SetupViewModelTest {
    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()

    private val busy = MutableStateFlow(false)
    private val added = mutableListOf<Account>()
    private val model by lazy { SetupViewModel(busy, MutableStateFlow(Settings())) { added += it } }

    @Test fun gmailPasswordLosesItsSpaces() {
        model.connect()
        assertTrue(added.isEmpty())
        model.edit { it.copy(email = " ich@test.de ", password = "abcd efgh") }
        model.connect()
        assertEquals("ich@test.de", added.single().email)
        assertEquals("abcdefgh", added.single().password)
    }

    @Test fun ownServerNeedsBothHostsAndNothingRunsTwice() {
        model.edit { it.copy(provider = providers.last(), email = "ich@test.de", password = "x y", imap = "imap.test.de") }
        assertFalse(model.state.value.ready)
        model.edit { it.copy(smtp = "smtp.test.de", smtpPort = "587") }
        assertTrue(model.state.value.ready)
        busy.value = true
        assertFalse(model.state.value.ready)
        assertEquals(587, model.state.value.account().smtpPort)
        assertEquals("x y", model.state.value.account().password)
    }
}
