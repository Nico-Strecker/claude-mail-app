package de.nico.mail

import de.nico.mail.ai.domain.Replies
import de.nico.mail.ai.domain.Tools
import de.nico.mail.email.domain.Contact
import de.nico.mail.email.domain.Mail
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

    @Test
    fun findsAndJudgesMailsToAnswer() {
        fun mail(uid: Long, from: String, subject: String) =
            Mail("me@example.org", uid, from, "${from.lowercase().replace(" ", "")}@example.org", subject, uid, false, false, emptyList(), "")
        val wish = "wenn die Reservierung bei Sonnenhof passt, sag zu"
        assertEquals(Tools.Call.Reply, Tools.route("ANTWORT"))
        val wanted = Replies.wanted("ABSENDER: Sonnenhof\nTHEMA: Reservierung", wish)
        val mails = listOf(mail(1, "Sonnenhof", "Ihre Reservierung"), mail(2, "Andere", "Reservierung"), mail(3, "Sonnenhof", "Newsletter"))
        assertEquals(1L, Replies.rank(mails, wanted, { "" }).first().uid)
        val judged = Replies.judgement("PASST: JA\nFAKTEN: 3. Mai, 19 Uhr\nBEDINGUNG: NICHT ERFÜLLT")
        assertEquals(Replies.Judgement(true, "3. Mai, 19 Uhr", Replies.Condition.NOT_MET), judged)
        assertEquals(false, Replies.judgement("keine Ahnung").fits)
    }
}
