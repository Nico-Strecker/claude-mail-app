package de.nico.mail

import de.nico.mail.data.*
import de.nico.mail.domain.*
import de.nico.mail.ui.*

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private fun mail(from: String, subject: String, unread: Boolean = true, date: Long = 1000) =
        Mail("me@x.de", 1, from, from, subject, date, unread, false)

    @Test fun categories() {
        assertEquals("", Categorize.of("lena@example.de", false))
        assertEquals("Social", Categorize.of("info@mail.linkedin.com", true))
        assertEquals("Werbung", Categorize.of("angebote@shop.de", true))
        assertEquals("Updates", Categorize.of("noreply@bahn.de", true))
        assertEquals("", Categorize.of("hallo@max.de", false))
    }

    @Test fun codes() {
        assertEquals("482 913", Detect.code("Dein Code", "Dein Bestätigungscode lautet 482 913."))
        assertEquals("55012", Detect.code("Login", "Einmalpasswort: 55012"))
        assertNull(Detect.code("Hallo", "Wir sehen uns 2026, ruf 12345 an"))
    }

    @Test fun folderRulesAndTicker() {
        val f = Folder("Rechnungen", listOf(Condition(Field.SUBJECT, "rechnung")))
        assertTrue(f.matches(mail("a@b.de", "Deine Rechnung")))
        assertFalse(f.matches(mail("a@b.de", "Hallo")))
        val counts = Ticker.counts(listOf(f), listOf(mail("a@b.de", "Rechnung", unread = false, date = 5000)), 2000)
        assertEquals(listOf(Tick("Rechnungen", "1 neu")), Ticker.ticks(counts))
    }

    @Test fun configRoundTrip() {
        val folders = listOf(Folder("A", listOf(Condition(Field.FROM, "x")), true, TickerMode.NEW, setOf("k")))
        assertEquals(folders, Config.folders(Config.json(folders)))
        val s = Settings(days = 3, blocked = setOf("a@b.de"), footer = "Gruß", trusted = setOf("c@d.de"))
        assertEquals(s, Config.settings(Config.json(s)))
    }

    @Test fun outgoingHtmlIsEscaped() {
        val html = Html.of("<script>\n[Bild: a.png]", mapOf("a.png" to "id1"))
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("cid:id1"))
    }

    @Test fun fileNamesCannotEscape() {
        assertEquals("passwd", safeName("../../etc/passwd"))
        assertEquals("anhang", safeName(".."))
    }

    @Test fun dateGroups() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        fun at(s: String) = java.time.LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
        val now = at("2026-12-24T12:00")
        assertEquals("Heute", When.group(at("2026-12-24T00:10"), now, zone))
        assertEquals("Gestern", When.group(at("2026-12-23T23:50"), now, zone))
        assertEquals("Letzte 7 Tage", When.group(at("2026-12-19T08:00"), now, zone))
        assertEquals("Diesen Monat", When.group(at("2026-12-02T08:00"), now, zone))
        assertEquals("November 2026", When.group(at("2026-11-02T08:00"), now, zone))
        assertEquals("00:10", When.short(at("2026-12-24T00:10"), now, zone))
    }

    @Test fun spamLevels() {
        val junk = mail("casey.nelson@xvhuiuiqequyfe.site", "Die Kapsel")
        assertEquals(Risk.SUSPECT, Spam.check(junk, false) { false }.risk)
        assertEquals(Risk.DANGER, Spam.check(junk, false) { it == "xvhuiuiqequyfe.site" }.risk)
        assertEquals(Risk.NONE, Spam.check(junk, true) { true }.risk)
        assertEquals(Risk.DANGER, Spam.check(mail("a@bank.de", "x").copy(dmarcFail = true), true) { false }.risk)
        listOf("lena@gmail.com", "info@deutschlandfunk.de", "news@mediamarkt.de", "x@stadtwerke-muenchen.de", "a@sparkasse.de").forEach {
            assertEquals(it, Risk.NONE, Spam.check(mail(it, "Hallo"), false) { false }.risk)
        }
    }

    @Test fun calendarOnlyForEvents() {
        assertTrue(Events.looksLikeEvent("Einladung", "Versammlung am 14.01. um 19 Uhr"))
        assertFalse(Events.looksLikeEvent("Die Kapsel, über die viele sprechen", "Jetzt bestellen"))
        assertFalse(Events.looksLikeEvent("Angebot", "Nur bis 31.12."))
    }

    @Test fun logoSources() {
        assertEquals(listOf("support.check24.de", "check24.de"), Icons.domains("a@support.check24.de"))
        assertEquals(listOf("news.shop.co.uk", "shop.co.uk"), Icons.domains("a@news.shop.co.uk"))
        assertEquals(emptyList<String>(), Icons.domains("a@gmail.com"))
        val html = "<link rel='icon' href='/a.png' sizes='32x32'><link rel=\"apple-touch-icon\" href=\"https://cdn.x.de/t.png\">" +
            "<link rel='icon' href='/v.svg'><link rel='stylesheet' href='/s.css'><link rel=icon href=http://x.de/i.png>"
        assertEquals(listOf("https://cdn.x.de/t.png", "https://www.x.de/a.png"), Icons.links(html, "https://www.x.de/"))
    }

    @Test fun unsubscribeOnlyHttps() {
        assertNull(Unsubscribe.https("<http://a.de/u>"))
        assertEquals("https://a.de/u", Unsubscribe.https("<mailto:u@a.de>, <https://a.de/u>"))
        assertEquals("u@a.de", Unsubscribe.mailto("<mailto:u@a.de?subject=x>"))
    }
}
