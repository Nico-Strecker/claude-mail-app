package de.nico.mail.messages

import de.nico.mail.messages.domain.Messages
import org.junit.Assert.assertEquals
import org.junit.Test

class MessagesTest {
    private val messages = Messages { 1L }

    @Test fun repeatedTextIsListedOnceAndNetworkHiccupsStayQuiet() {
        repeat(3) { messages.note("a@test.de: Keine Verbindung") }
        assertEquals(1, messages.problems.size)
        assertEquals(false, messages.unseen)
        messages.note("a@test.de: Keine Verbindung")
        assertEquals(true, messages.unseen)
        messages.forget("a@test.de")
        assertEquals(0, messages.problems.size)
        assertEquals(false, messages.unseen)
    }
}
