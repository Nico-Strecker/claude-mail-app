package de.nico.mail.settings

import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Settings
import de.nico.mail.settings.ui.TrustedViewModel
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
class ScreenViewModelsTest {
    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun reset() = Dispatchers.resetMain()

    private val settings = MutableStateFlow(Settings(trusted = setOf("erika@beispiel.de", "paul@beispiel.de")))
    private val mails = MutableStateFlow(listOf(Mail("ich@test.de", 1, "Erika", "Erika@beispiel.de", "Hallo", 1000, true, false)))
    // Erst beim ersten Zugriff: dann ist der Test-Hauptthread schon gesetzt
    private val model by lazy { TrustedViewModel(settings, mails, { settings.value = it }, { settings.value = settings.value.copy(trusted = settings.value.trusted - it) }) }

    @Test fun trustedSendersAreSearchedAndNamed() {
        assertEquals(listOf("Erika", null), model.state.value.senders.map { it.name })
        model.search("paul")
        assertEquals(listOf("paul@beispiel.de"), model.state.value.senders.map { it.address })
    }

    @Test fun addingChangingAndRemoving() {
        model.put("", "kein-postfach")
        assertEquals(2, settings.value.trusted.size)
        model.put("paul@beispiel.de", " Neu@Beispiel.de ")
        assertEquals(setOf("erika@beispiel.de", "neu@beispiel.de"), settings.value.trusted)
        model.remove("neu@beispiel.de")
        assertEquals(listOf("erika@beispiel.de"), model.state.value.senders.map { it.address })
    }
}
