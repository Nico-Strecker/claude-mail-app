package de.nico.mail.ai

import de.nico.mail.ai.domain.Agent
import de.nico.mail.ai.domain.Recorder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class RecorderTest {
    @Test
    fun recordsModelAndSearch() = runBlocking {
        var now = 0L
        val log = Recorder { now }
        now = 500
        assertEquals("ja", log.model { "ja" }("Frage?"))
        val data = Agent.Data(emptyList(), { "" }, { "" }, 0L, search = { _, _, _, _ -> emptyList() })
        log.data(data).search(Agent.FROM + "beispiel", 0L, null, 5)
        assertEquals(listOf("An die KI", "Antwort der KI", "Werkzeug: Postfach durchsuchen", "Ergebnis der Suche"), log.entries.map { it.kind })
        assertEquals("Absender: beispiel", log.entries[2].text)
        assertEquals(500L, log.entries[0].ms)
    }

    @Test
    fun recordsErrors() {
        val log = Recorder { 0L }
        runCatching { runBlocking { log.model { error("abgelehnt") }("x") } }
        assertEquals("Fehler", log.entries.last().kind)
    }
}
