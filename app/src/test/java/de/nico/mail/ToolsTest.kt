package de.nico.mail

import de.nico.mail.ai.domain.Tools
import de.nico.mail.email.domain.Contact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ToolsTest {
    @Test
    fun routesCalls() {
        assertEquals(Tools.Call.Mail, Tools.route("MAIL"))
        assertEquals(Tools.Call.Address("Paul"), Tools.route("Aufruf: ADRESSE: Paul"))
        assertEquals(Tools.Call.Search, Tools.route("SUCHE"))
        assertEquals(Tools.Call.Search, Tools.route(null))
    }

    @Test
    fun readsWrittenMail() {
        val reply = "AN: Erika\nBETREFF: Später\nTEXT:\nHallo Erika,\n\nich komme später.\n\nLiebe Grüße\n[Dein Name]"
        assertEquals(Tools.Written.Mail("Erika", "Später", "Hallo Erika,\n\nich komme später.\n\nLiebe Grüße"), Tools.written(reply))
        assertEquals(Tools.Written.Question("Für welchen Tag?"), Tools.written("FRAGE: Für welchen Tag?"))
        assertNull(Tools.written("BETREFF: Termin\nTEXT: Ich komme am [Datum] vorbei."))
    }

    @Test
    fun neverTakesInventedAddresses() {
        val contacts = listOf(Contact("Erika Muster", "erika@example.org"))
        assertEquals("erika@example.org", Tools.recipients("Erika", "sag Erika hallo", contacts).second.single().address)
        assertEquals(emptyList<Contact>(), Tools.recipients("x@example.com", "schreib eine Absage", contacts).second)
    }
}
