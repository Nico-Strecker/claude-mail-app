package de.nico.mail

import de.nico.mail.core.data.Logos
import de.nico.mail.core.domain.decodeEntities
import de.nico.mail.core.model.Account
import de.nico.mail.ai.domain.Agent
import de.nico.mail.ai.domain.Digest
import de.nico.mail.ai.domain.Prompts
import de.nico.mail.core.storage.Updater
import de.nico.mail.core.storage.Release
import de.nico.mail.core.model.notifyMode
import de.nico.mail.core.model.NotifyMode

import de.nico.mail.core.storage.Storage
import de.nico.mail.core.model.SelectionAction
import de.nico.mail.core.model.RuleAction
import de.nico.mail.core.storage.FileSync
import de.nico.mail.core.network.MailClient
import de.nico.mail.search.domain.IndexedMail
import de.nico.mail.search.domain.MailIndex
import de.nico.mail.folders.domain.AutoRead
import de.nico.mail.core.domain.Headers
import java.time.LocalTime
import java.time.LocalDate
import de.nico.mail.calendar.domain.EventTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import de.nico.mail.core.designsystem.Layout
import de.nico.mail.calendar.domain.Agenda
import de.nico.mail.core.domain.Categorize
import de.nico.mail.core.domain.Detect
import de.nico.mail.core.domain.Events
import de.nico.mail.core.domain.Html
import de.nico.mail.core.domain.Letters
import de.nico.mail.core.domain.LogoSources
import de.nico.mail.calendar.domain.Places
import de.nico.mail.core.domain.Risk
import de.nico.mail.folders.domain.Rules
import de.nico.mail.core.domain.Safety
import de.nico.mail.core.domain.Spam
import de.nico.mail.inbox.domain.Tick
import de.nico.mail.inbox.domain.Ticker
import de.nico.mail.core.domain.Unsubscribe
import de.nico.mail.core.domain.When
import de.nico.mail.core.domain.friendly
import de.nico.mail.core.domain.providerDomain
import de.nico.mail.core.domain.safeName
import de.nico.mail.core.model.Condition
import de.nico.mail.core.model.Field
import de.nico.mail.core.model.Folder
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Rule
import de.nico.mail.core.model.SearchQuery
import de.nico.mail.core.model.Settings
import de.nico.mail.core.model.TickerMode
import de.nico.mail.core.storage.Config
import de.nico.mail.thread.data.Export
import de.nico.mail.core.domain.Recipients
import de.nico.mail.core.domain.accountTag

class LogicTest {
    @org.junit.Test
    fun paymentMethodIsNoBill() {
        val ad = mail("info@mobilzahlen.de", "Dein Cashback aus dem Adventskalender").copy(
            preview = "Kaufe etwas und bezahle per Handyrechnung. Du bekommst dein Geld zurück, als Gutschrift auf deiner Telekom Rechnung.",
        )
        org.junit.Assert.assertTrue(Detect.of(ad).none { it.kind == "rechnung" })
        org.junit.Assert.assertTrue(Detect.of(mail("a@b.de", "Zahle jetzt per Handyrechnung")).isEmpty())
        listOf("Deine Rechnung ist da", "Ihre Stromrechnung", "Mobilfunk-Rechnung Dezember", "Your invoice").forEach {
            org.junit.Assert.assertTrue(it, Detect.of(mail("a@b.de", it)).any { i -> i.kind == "rechnung" })
        }
        val text = mail("a@b.de", "Neues von uns").copy(preview = "Hallo, deine Rechnung vom 01.12. liegt bereit.")
        org.junit.Assert.assertEquals("01.12.", Detect.of(text).single().value)
    }

    @org.junit.Test
    fun findsPostalAddresses() {
        fun only(text: String) = Places.find(text).singleOrNull()
        org.junit.Assert.assertEquals("Hauptstraße 5, 12345 Musterstadt", only("Besuchen Sie uns in der Hauptstraße 5, 12345 Musterstadt und staunen."))
        org.junit.Assert.assertEquals("Berliner Allee 12a, 40212 Düsseldorf", only("Büro:\n Berliner Allee 12a\n40212 D&uuml;sseldorf"))
        org.junit.Assert.assertEquals("Am Anger 3, 85072 Eichstätt", only("Treffpunkt Am Anger 3 · 85072 Eichstätt"))
        org.junit.Assert.assertEquals("Münchner Str. 7-9, 80331 München", only("Münchner Str. 7-9, D-80331 München"))
        org.junit.Assert.assertTrue(Places.find("Ihre Bestellung 12345 ist unterwegs, Rechnung 5 Euro.").isEmpty())
    }

    @org.junit.Test
    fun connectionErrorsAreReadable() {
        org.junit.Assert.assertEquals(
            "a@gmx.de: Keine Verbindung zu imap.gmx.net",
            friendly("a@gmx.de: Couldn't connect to host, port: imap.gmx.net, 993; timeout 15000"),
        )
        org.junit.Assert.assertEquals("Anderes", friendly("Anderes"))
    }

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
        assertEquals("048213", Detect.code("048213 – Anmelden bei Beispielshop", "diese E-Mail gibt es nur als HTML"))
        assertNull(Detect.code("2027 Anmeldung zum Lauf", ""))
        assertNull(Detect.code("Bestellung 4711555 bestätigt", ""))
        assertTrue(MailClient.onlyHtml("Hallo, diese E-Mail wird ausschließlich in einer HTML-Version versendet."))
        assertFalse(MailClient.onlyHtml("Hallo, dein Paket ist da."))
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
        assertEquals(listOf("support.check24.de", "check24.de"), LogoSources.domains("a@support.check24.de"))
        assertEquals(listOf("news.shop.co.uk", "shop.co.uk"), LogoSources.domains("a@news.shop.co.uk"))
        assertEquals(emptyList<String>(), LogoSources.domains("a@gmail.com"))
        val html = "<link rel='icon' href='/a.png' sizes='32x32'><link rel=\"apple-touch-icon\" href=\"https://cdn.x.de/t.png\">" +
            "<link rel='icon' href='/v.svg'><link rel='stylesheet' href='/s.css'><link rel=icon href=http://x.de/i.png>"
        assertEquals(listOf("https://cdn.x.de/t.png", "https://www.x.de/v.svg", "https://www.x.de/a.png"), LogoSources.links(html, "https://www.x.de/"))
    }

    @Test fun svgOnlyWithoutTricks() {
        assertTrue(Safety.isSvg("<svg xmlns='http://www.w3.org/2000/svg'><path d='M0 0'/></svg>".toByteArray()))
        assertTrue(Safety.isSvg("<?xml version='1.0'?><svg></svg>".toByteArray()))
        assertFalse(Safety.isSvg("<!DOCTYPE html><html><svg></svg></html>".toByteArray()))
        assertFalse(Safety.isSvg("<?xml version='1.0'?><!DOCTYPE svg [<!ENTITY a 'x'>]><svg>&a;</svg>".toByteArray()))
        assertFalse(Safety.isSvg("<svg><image href='data:image/png;base64,AAAA'/></svg>".toByteArray()))
    }

    @Test fun onlyTodaysOpenEvents() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        fun at(text: String) = java.time.LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        fun day(text: String) = java.time.LocalDate.parse(text).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val now = at("2026-12-26T12:00")
        assertTrue(Agenda.pending(at("2026-12-26T11:00"), at("2026-12-26T13:00"), false, now, zone))
        assertFalse(Agenda.pending(at("2026-12-26T09:00"), at("2026-12-26T10:00"), false, now, zone))
        assertFalse(Agenda.pending(at("2026-12-27T09:00"), at("2026-12-27T10:00"), false, now, zone))
        assertTrue(Agenda.pending(day("2026-12-26"), day("2026-12-27"), true, now, zone))
        // Kurz nach Mitternacht endet der gestrige Ganztagstermin in UTC noch nicht
        assertFalse(Agenda.pending(day("2026-12-25"), day("2026-12-26"), true, at("2026-12-26T00:30"), zone))
    }

    @Test fun exportedHtmlLoadsNothing() {
        val html = Export.html("<b>Hi</b>", "A", "a@b.de", "heute", "<META http-equiv=refresh content='0;url=https://x.de'><base href=x><p>ok</p>", "")
        assertTrue("default-src 'none'" in html)
        assertFalse("<META http-equiv=refresh" in html)
        assertFalse("<base" in html)
        assertFalse("<b>Hi</b>" in html)
        assertTrue(Export.fileName("Re: a/b\\c?", 0L, "eml").endsWith("Re a b c.eml"))
    }

    @Test fun senderLettersMatchSorting() {
        val keys = listOf("1&1", "Amazon", "\"Ärzte\"", "Aral", "Bahn").map(Letters::key).sorted()
        assertEquals(listOf('#', 'A', 'B'), Letters.at(keys, ""))
        assertEquals(listOf('M', 'R'), Letters.at(keys, "A"))
        assertEquals(1, Letters.find(keys, 'A', null))
        assertEquals(2, Letters.find(keys, 'A', 'R'))
    }

    @Test fun unsubscribePrefersOneClickThenMail() {
        val posted = mutableListOf<String>()
        val sent = mutableListOf<String>()
        val service = de.nico.mail.thread.domain.UnsubscribeService({ posted += it }, { _, mail -> sent += mail.to })
        val account = de.nico.mail.core.model.Account("a@b.de", "x", "imap.b.de", 993, "smtp.b.de", 465)
        val header = "<mailto:u@a.de>, <https://a.de/u>"
        service.run(account, header, true)
        service.run(account, header, false)
        assertEquals(listOf("https://a.de/u"), posted)
        assertEquals(listOf("u@a.de"), sent)
    }

    @Test fun unsubscribeOnlyHttps() {
        assertNull(Unsubscribe.https("<http://a.de/u>"))
        assertEquals("https://a.de/u", Unsubscribe.https("<mailto:u@a.de>, <https://a.de/u>"))
        assertEquals("u@a.de", Unsubscribe.mailto("<mailto:u@a.de?subject=x>"))
    }

    @Test fun rulesWithAndOr() {
        val rule = Rule("still", listOf(
            listOf(Condition(Field.FROM, "shop"), Condition(Field.SUBJECT, "rabatt")),
            listOf(Condition(Field.FROM, "linkedin")),
        ))
        val hit = mail("a@shop.de", "Rabatt heute").copy(unread = true)
        val half = mail("a@shop.de", "Rechnung").copy(unread = true, uid = 2)
        val other = mail("x@linkedin.com", "Hallo").copy(unread = true, uid = 3)
        assertEquals(listOf(hit, other), Rules.hits(listOf(rule), listOf(hit, half, other), emptySet()))
        // Schon behandelt: wieder ungelesen gesetzte Mails bleiben ungelesen
        assertEquals(listOf(other), Rules.hits(listOf(rule), listOf(hit, other), setOf(hit.key)))
        assertFalse(rule.copy(since = hit.date + 1).matches(hit))
        assertFalse(Rule("leer", listOf(emptyList())).matches(hit))
        val settings = Settings(rules = listOf(rule.copy(since = 5)))
        assertEquals(settings.rules, Config.settings(Config.json(settings)).rules)
        val folder = Folder("f", rule.groups.first(), all = true)
        assertTrue(folder.matches(hit))
        assertFalse(folder.matches(half))
        assertEquals(listOf(folder), Config.folders(Config.json(listOf(folder))))
    }

    @Test fun fixedMailWidth() {
        assertEquals(600, Layout.fixedWidth("<table width=\"600\"><tr><td>x</td></tr></table>"))
        assertEquals(640, Layout.fixedWidth("<div style='width:640px'>x</div>"))
        assertNull(Layout.fixedWidth("<div style='max-width:600px; width:100%'>x</div>"))
        assertNull(Layout.fixedWidth("<style>@media (min-width: 800px){}</style><table width='100%'></table>"))
    }

    @Test fun mobileMailKeepsScreenWidth() {
        val html = "<meta name=\"viewport\" content=\"user-scalable=no\"><style>@media (max-width:480px){}</style>" +
            "<!--[if mso]><table width=\"600\"><![endif]--><table width=\"600\" style=\"width:600px\"></table><td width=\"40\">"
        val page = Layout.prepare(html, 388)
        assertEquals("device-width", page.viewport)
        assertFalse(page.html.contains("user-scalable"))
        assertTrue(page.html.contains("<table width=\"100%\" style=\"width:100%\">"))
        assertTrue(page.html.contains("<td width=\"40\">"))
        assertEquals("724", Layout.prepare("<table width=\"700\"></table>", 388).viewport)
    }

    @Test fun declaredColorSchemeDoesNotBlockDarkening() {
        val html = "<meta name=\"color-scheme\" content=\"light dark\"><meta name='supported-color-schemes' content='light dark'>" +
            "<style>:root{color-scheme: light dark; supported-color-schemes: light dark;} @media (prefers-color-scheme: dark){p{color:#fff}}</style><p>x</p>"
        val out = Layout.darkable(html)
        assertFalse(out.contains("color-scheme:"))
        assertFalse(out.contains("<meta"))
        assertFalse(out.contains("prefers-color-scheme: dark"))
        assertTrue(out.contains("<p>x</p>"))
    }

    @Test fun lightOnlyIsRecognised() {
        assertTrue(Layout.lightOnly("<meta name=\"color-scheme\" content=\"light only\">"))
        assertTrue(Layout.lightOnly("<style>:root{color-scheme: only light;}</style>"))
        assertFalse(Layout.lightOnly("<meta name=\"color-scheme\" content=\"light dark\">"))
        assertFalse(Layout.lightOnly("<p>light only</p>"))
    }

    @Test fun recentRecipientsOvertakeOldOnes() {
        val day = 86_400_000L
        var history = emptyMap<String, Recipients.Use>()
        repeat(10) { history = Recipients.add(history, "ab@example.org", it * day) }
        repeat(3) { history = Recipients.add(history, "Ac <ac@example.org>,", (400 + it) * day) }
        assertEquals(listOf("ac@example.org", "ab@example.org"), Recipients.suggest(history, emptyList(), "a", 403 * day))
        assertEquals("x@example.org, ab@example.org, ", Recipients.complete("x@example.org, a", "ab@example.org"))
        assertTrue(Recipients.suggest(history, emptyList(), "x@example.org, ", 403 * day).isEmpty())
    }

    @Test fun addressesWithoutPostcode() {
        val text = "Beispielweg 3, 12345 Musterstadt\nAm Anger 6A, Beispieldorf\nMuster Str. 1, Musterstadt"
        assertEquals(
            listOf("Beispielweg 3, 12345 Musterstadt", "Am Anger 6A, Beispieldorf", "Muster Str. 1, Musterstadt"),
            Places.find(text),
        )
        assertTrue(Places.find("Am Montag 5, Dienstag geht auch").isEmpty())
        assertEquals(5, Places.find((1..9).joinToString("\n") { "Hauptstraße $it, Beispieldorf" }).size)
    }

    @Test fun accountsOfOneProviderGetTags() {
        val all = listOf("anna@gmx.de", "bert@gmx.net", "anke@gmx.de", "c@example.org")
        assertEquals("B", accountTag("bert@gmx.net", all))
        assertEquals("AN", accountTag("anna@gmx.de", all))
        assertEquals("AK", accountTag("anke@gmx.de", all))
        assertEquals(null, accountTag("c@example.org", all))
    }

    @Test fun unprovenSenderWithBrokenSignatureIsSuspicious() {
        val m = mail("info@example.org", "Umfrage").copy(from = "Umfrage-Team", unverified = true)
        assertEquals(Risk.NONE, Spam.check(m, false) { false }.risk)
        assertEquals(Risk.SUSPECT, Spam.check(m.copy(brokenSignature = true), false) { false }.risk)
        assertEquals(Risk.SUSPECT, Spam.check(m, false, "<div style=\"background:url(http://192.0.2.7/t)\"></div>") { false }.risk)
        assertEquals(Risk.NONE, Spam.check(m.copy(brokenSignature = true), true) { false }.risk)
        assertTrue(!Spam.linksToBareIp("<a href=\"https://192.example.org/1.2.3.4\">x</a>"))
    }

    @Test fun storageIsGroupedByPath() {
        assertEquals("Mail-Index (Zwischenspeicher)", Storage.group("files/mails2.bin"))
        assertEquals("Absender-Logos", Storage.group("cache/logos4/example.org"))
        assertEquals("Mail-Anzeige (WebView)", Storage.group("cache/WebView/Default/x"))
        assertEquals("Sonstiges", Storage.group("code_cache/x"))
    }

    @Test fun unsubscribeLinkFromBody() {
        assertEquals("https://example.org/a?x=1&y=2", Unsubscribe.link("<p>Eine Abmeldung ist jederzeit <a href=\"https://example.org/a?x=1&amp;y=2\">hier</a> möglich.</p>"))
        assertEquals("https://example.org/u", Unsubscribe.link("<a href='https://example.org/u'>Newsletter abbestellen</a>"))
        assertEquals(null, Unsubscribe.link("<p>Die Rechnung finden Sie <a href=\"https://example.org/r\">hier</a>.</p>"))
        assertEquals(null, Unsubscribe.link("<a href=\"http://example.org/u\">abmelden</a>"))
    }

    @Test fun selectionOrderKeepsEveryButton() {
        assertEquals(SelectionAction.DELETE, SelectionAction.ordered(listOf("DELETE", "WEG")).first())
        assertEquals(SelectionAction.entries.size, SelectionAction.ordered(listOf("DELETE", "DELETE")).size)
    }

    @Test fun searchFilters() {
        val m = mail("lena@example.org", "Essen").copy(unread = true)
        assertTrue(SearchQuery().isEmpty)
        assertTrue(SearchQuery(text = "lena", unread = true).matchesLocally(m))
        assertFalse(SearchQuery(attachment = true).matchesLocally(m))
        assertFalse(SearchQuery(subject = "lena").matchesLocally(m))
        assertTrue(SearchQuery(since = 10, until = 30).accepts(m.copy(date = 20)))
        assertFalse(SearchQuery(since = 10, until = 30).accepts(m.copy(date = 30)))
        assertEquals("gmx.net", providerDomain("a@gmx.de"))
        assertEquals("google.com", providerDomain("a@gmail.com"))
    }

    @Test fun explanationsMatchSorting() {
        assertEquals("Newsletter", Categorize.decide("news@shop.de", false).first)
        assertEquals("Werbung", Categorize.decide("a@shop.de", true).first)
        assertEquals("", Categorize.decide("lena@example.org", false).first)
        val junk = mail("casey@xvhuiuiqequyfe.site", "x")
        assertEquals(4, Spam.signals(junk).filter { it.hit }.sumOf { it.points })
        assertEquals(Risk.SUSPECT, Spam.check(junk, false) { false }.risk)
    }

    @Test fun safeImagesAndPrivateSenders() {
        assertTrue(Safety.isRaster(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 13, 10)))
        assertFalse(Safety.isRaster("<svg onload=alert(1)>".toByteArray()))
        listOf("127.0.0.1", "192.168.1.1", "10.0.0.2", "169.254.1.1", "::1", "fd00::1", "100.64.0.1").forEach {
            assertFalse(it, Safety.isPublic(java.net.InetAddress.getByName(it)))
        }
        assertTrue(Safety.isPublic(java.net.InetAddress.getByName("93.184.216.34")))
        assertEquals(emptyList<String>(), LogoSources.domains("max@gmx.at"))
        assertEquals(listOf("e.iqos.com", "iqos.com"), LogoSources.domains("a@e.iqos.com"))
    }

    @Test fun ageRules() {
        val old = mail("a@b.de", "x").copy(unread = true, date = System.currentTimeMillis() - 10 * 86_400_000L)
        val rule = Rule("alt", listOf(listOf(Condition(Field.AGE, "7"))), since = System.currentTimeMillis())
        assertTrue(rule.matches(old))
        assertFalse(rule.matches(old.copy(date = System.currentTimeMillis())))
    }

    @Test
    fun decoyMailNeedsUnrelatedTextAndOnlyOneLinkedImage() {
        val filler = "Gestern berichtete unsere Redaktion ausführlich über Gartenarbeit, Wetterlage, Fahrradwege, " +
            "Büchereien, Sportvereine, Konzerte, Museen, Wanderrouten, Kochrezepte sowie Blumenzucht, Vogelkunde, Handwerk, Theaterproben, Flohmärkte und Stadtführungen."
        val image = "<html><head><title>Ganz anderes</title></head><body><a href=\"https://ziel.example/x\"><img src=\"a.png\"></a>" +
            "<p>Jetzt Guthaben abholen</p></body></html>"
        assertTrue(Spam.decoy(filler, image))
        val m = mail("service@unbekannt.example", "Auszahlung")
        assertEquals(Risk.SUSPECT, Spam.check(m, false, image, filler) { false }.risk)
        // Echte Bild-Newsletter haben Links im Textteil oder dieselben Wörter
        assertTrue(!Spam.decoy("$filler https://laden.example/abmelden", image))
        assertTrue(!Spam.decoy(filler, "<p>$filler</p><a href=\"https://a.example\"><img src=\"a.png\"></a>"))
        assertTrue(!Spam.decoy(filler, "<p>Hallo</p><img src=\"a.png\">"))
    }

    @Test
    fun searchEngineRedirectsAndEntities() {
        val link = "<a href=\"https://www.bing.com/ck/a?!&amp;u=a1xyz\">Weiter</a>"
        val m = mail("jemand@anbieter.example", "Konto")
        assertEquals(Risk.SUSPECT, Spam.check(m, false, link) { false }.risk)
        assertEquals(0, Spam.redirect(link, "news@e.microsoft.com"))
        assertEquals(0, Spam.redirect("<a href=\"https://www.google.com/maps\">x</a>", "a@b.example"))
        assertEquals("Amtsgericht München", de.nico.mail.core.domain.decodeEntities("Amt&#115;g&#x65;richt M&uuml;nchen"))
        assertEquals("A &unbekannt; B", de.nico.mail.core.domain.decodeEntities("A &unbekannt; B"))
        assertTrue(de.nico.mail.core.domain.friendly("[abcdef]").startsWith("Der Mail-Server"))
    }

    @Test fun agendaDaysAndSoon() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        val today = java.time.LocalDate.of(2026, 3, 10)
        fun at(text: String) = java.time.Instant.parse(text).toEpochMilli()
        assertEquals(today, Agenda.day(at("2026-03-08T10:00:00Z"), false, today, zone))
        assertEquals(today.plusDays(1), Agenda.day(at("2026-03-10T23:30:00Z"), false, today, zone))
        assertEquals(today.plusDays(2), Agenda.day(at("2026-03-12T00:00:00Z"), true, today, zone))
        assertEquals("in 25 Min.", Agenda.soon(25 * 60_000L, 40 * 60_000L, 0))
        assertEquals("in 3 Std.", Agenda.soon(180 * 60_000L, 200 * 60_000L, 0))
        assertEquals("läuft", Agenda.soon(0, 10, 5))
        assertNull(Agenda.soon(48 * 3_600_000L, 49 * 3_600_000L, 0))
    }

    @Test fun lookalikeNamesAndShareRedirects() {
        assertTrue(Spam.lookalike("B\u0435ispiel Bank"))
        assertTrue(Spam.lookalike("\u0392eispiel"))
        assertFalse(Spam.lookalike("Beispiel Bank Müller"))
        assertFalse(Spam.lookalike("Пример Банк GmbH"))
        assertFalse(Spam.lookalike("Messung in \u03BCm"))
        assertEquals(3, Spam.redirect("<a href=\"https://www.google.xy/share.google?q=abc\">x</a>", "a@beispiel.de"))
        assertEquals(0, Spam.redirect("<a href=\"https://share.google/abc\">x</a>", "a@beispiel.de"))
    }

    @Test fun rulesCanMove() {
        val all = listOf(listOf(Condition(Field.SUBJECT, "angebot")))
        val read = Rule("a", all)
        val trash = Rule("b", all, action = RuleAction.TRASH)
        val m = mail("a@b.de", "Angebot")
        assertNull(Rules.target(listOf(read), m))
        assertEquals(de.nico.mail.core.model.Mailbox.TRASH, Rules.target(listOf(read, trash), m))
        assertNull(Rules.target(listOf(trash), mail("a@b.de", "Hallo")))
        val back = Config.settings(Config.json(Settings(rules = listOf(trash))))
        assertEquals(RuleAction.TRASH, back.rules.single().action)
    }

    @Test fun pinnedRulesKeepMailRelevant() {
        val rule = Rule("a", listOf(listOf(Condition(Field.SUBJECT, "angebot"))), since = Long.MAX_VALUE, action = RuleAction.RELEVANT)
        val m = mail("a@b.de", "Angebot")
        assertTrue(Rules.pinned(listOf(rule), m))
        assertFalse(Rules.pinned(listOf(rule), mail("a@b.de", "Hallo")))
        assertTrue(Rules.hits(listOf(rule), listOf(m), emptySet()).isEmpty())
    }

    @Test fun syncFileNeverOverwritesForeignContent() {
        val file = """{"changed":5,"folders":[],"settings":{}}"""
        assertEquals(FileSync.Step.WRITE, FileSync.decide("", 1, false).first)
        assertEquals(FileSync.Step.APPLY, FileSync.decide(file, 1, false).first)
        assertEquals(FileSync.Step.NOTHING, FileSync.decide(file, 5, false).first)
        assertEquals(FileSync.Step.WRITE, FileSync.decide(file, 9, false).first)
        assertEquals(FileSync.Step.APPLY, FileSync.decide(file, 9, true).first)
        assertTrue(runCatching { FileSync.decide("Einkaufsliste", 9, false) }.isFailure)
        assertTrue(runCatching { FileSync.decide("{}", 9, false) }.isFailure)
        assertTrue(runCatching { FileSync.decide("", 9, true) }.isFailure)
    }

    @Test fun localIndexForgivesTypos() {
        val offer = Mail("a@b.de", 1, "Lena Müller", "lena@example.com", "Angebot Gartenzaun", 0, false, false)
        val bill = Mail("a@b.de", 2, "Shop", "shop@example.com", "Rechnung 4711", 0, false, false)
        val index = MailIndex(listOf(IndexedMail.of(offer, "Der Termin ist am Montag"), IndexedMail.of(bill, null)))
        fun find(text: String) = index.search(SearchQuery(text = text))
        assertEquals(setOf(offer.key), find("zaun"))
        assertEquals(setOf(offer.key), find("Gartenzuan"))
        assertEquals(setOf(offer.key), find("mueller montag"))
        assertEquals(setOf(offer.key), find("Muller"))
        assertEquals(setOf(offer.key), find("Temrin"))
        assertEquals(setOf(bill.key), find("rechnnug"))
        assertEquals(setOf(bill.key), find("4711"))
        assertEquals(emptySet<String>(), find("4712"))
        assertEquals(emptySet<String>(), find("lena rechnung"))
        assertEquals(emptySet<String>(), index.search(SearchQuery(subject = "montag")))
        assertNull(index.search(SearchQuery(unread = true)))
    }

    @Test fun codeAfterLongSentence() {
        assertEquals("069173", Detect.code("Confirmation code to log in to your Example Account", "Hi, here is the one-time code to confirm your email address and log in to your Example Account:\n\n069173\n\nValid for 10 minutes."))
    }

    @Test fun eventTimes() {
        val day = LocalDate.of(2026, 11, 18)
        fun find(text: String) = EventTime.find(text, day)
        val parcel = find("Ihre Sendung kommt heute. Sie wird Ihnen heute zwischen 12:05 - 13:35 Uhr zugestellt.")!!
        assertEquals(day, parcel.date)
        assertEquals(LocalTime.of(12, 5), parcel.from)
        assertEquals(LocalTime.of(13, 35), parcel.to)
        val meeting = find("Bestellt am 01.11.2026. Dein Termin ist am 3. Dezember um 14:30 Uhr.")!!
        assertEquals(LocalDate.of(2026, 12, 3), meeting.date)
        assertEquals(LocalTime.of(14, 30), meeting.from)
        assertEquals(LocalDate.of(2027, 1, 5), find("Treffen am 05.01. von 10 bis 12 Uhr")!!.date)
        assertEquals(day.plusDays(1), find("Wir sehen uns morgen")!!.date)
        assertTrue(find("Konzert am 24.11.2026")!!.allDay)
        assertNull(find("Hallo, alles gut?"))
    }

    @Test fun plainTextLinks() {
        val html = Html.of("Siehe https://example.org/a?b=1&c=2. <b>", emptyMap(), links = true)
        assertTrue("href=\"https://example.org/a?b=1&amp;c=2\"" in html)
        assertTrue("</a>. &lt;b&gt;" in html)
        assertFalse("<a " in Html.of("https://example.org", emptyMap()))
    }

    @Test fun autoReadAndMute() {
        val day = 86_400_000L
        val ad = Mail("a@b.de", 1, "Shop", "newsletter@shop.example", "Angebote", 0, true, true)
        val kept = ad.copy(uid = 2, fromAddress = "newsletter@mail.wichtig.example")
        fun due(now: Long, except: Set<String> = emptySet()) = AutoRead.due(mapOf("Newsletter" to 3), except, listOf(ad, kept), now)
        assertTrue(due(2 * day).isEmpty())
        assertEquals(listOf(ad), due(4 * day, setOf("wichtig.example")))
        val quiet = Rule("still", listOf(listOf(Condition(Field.FROM, "shop"))), since = 5 * day, action = RuleAction.SILENT)
        assertTrue(Rules.muted(listOf(quiet), ad))
        assertTrue(Rules.hits(listOf(quiet), listOf(ad), emptySet()).isEmpty())
    }

    @Test fun headerFields() {
        val raw = "Authentication-Results: mx.example; spf=pass\n dkim=fail; dmarc=pass\nSubject: Hallo\nAuthentication-Results: faked; dkim=pass"
        val fields = Headers.parse(raw)
        assertEquals("Hallo", fields.first { it.first == "Subject" }.second)
        assertEquals(listOf("SPF" to "pass", "DKIM" to "fail", "DMARC" to "pass"), Headers.checks(fields))
    }

    @Test fun phishingTricks() {
        val link = "<a href=\"https://s3.amazonaws.com/abc/1/x.htm\">Start</a>"
        assertTrue(Spam.linksToCloudPage(link))
        assertTrue(Spam.linksToCloudPage("<a href='https://demo.blob.core.windows.net/a/login.html#x'>x</a>"))
        assertFalse(Spam.linksToCloudPage("<a href=\"https://s3.amazonaws.com/abc/rechnung.pdf\">PDF</a>"))
        val words = List(60) { "Fülltext" }.joinToString(" ")
        assertTrue(Spam.invisibleText("<div style=\"color:#fff !important;background:#fff !important\"><p>$words</p></div>"))
        assertFalse(Spam.invisibleText("<div style=\"color:#ffffff;background-color:#000\">$words</div>"))
        assertFalse(Spam.invisibleText("<div style=\"color:#fff;background:#fff\">kurz</div>"))
        val fake = mail("service@konto.beispiel.com.de", "LETZTE ERINNERUNG: Kontoverifizierung offen")
        assertEquals(Risk.SUSPECT, Spam.check(fake, false) { false }.risk)
        assertEquals(Risk.SUSPECT, Spam.check(mail("info@beispiel.de", "Hallo"), false, link) { false }.risk)
        assertEquals(Risk.NONE, Spam.check(mail("info@beispiel.de", "Letzte Erinnerung: Elternabend"), false) { false }.risk)
    }

    @Test fun notifyPerCategory() {
        val s = Settings()
        assertEquals(NotifyMode.NOW, s.notifyMode(""))
        assertEquals(NotifyMode.BUNDLE, s.notifyMode("Werbung"))
        assertEquals(NotifyMode.OFF, s.copy(notifyOther = false).notifyMode("Social"))
        assertEquals(NotifyMode.OFF, s.copy(notifyBy = mapOf("" to NotifyMode.OFF)).notifyMode(""))
    }

    @Test fun updateOnlyFromOwnProject() {
        val url = "https://github.com/Nico-Strecker/claude-mail-app/releases/download/build-7/mail.apk"
        fun json(u: String) = "{\"tag_name\":\"build-7\",\"assets\":[{\"name\":\"mail.apk\",\"browser_download_url\":\"$u\",\"size\":5}]}"
        assertEquals(Release(7, url, 5), Updater.parse(json(url)))
        assertEquals(null, Updater.parse(json("https://example.org/mail.apk")))
        assertEquals(null, Updater.parse("kaputt"))
    }

    @Test fun digestAndQuestions() {
        val day = 86_400_000L
        val code = mail("a@shop.de", "Dein Anmeldecode 482913", date = 10 * day)
        val old = mail("b@shop.de", "Alt", date = day)
        val bad = mail("c@boese.de", "Konto", date = 10 * day)
        val d = Digest.of(listOf(code, old, bad), 9 * day, { true }, { it == bad })
        assertEquals(2, d.total)
        assertEquals(1, d.suspicious)
        assertEquals(listOf(code), d.readable)
        assertEquals("482913", d.infos.first().value)
        assertEquals(listOf(code), Prompts.relevantFor("Wie ist mein Anmeldecode?", listOf(old, code), { "" }))
        assertTrue(Prompts.summary(List(500) { code }, "24 Stunden").length < 6200)
        assertEquals("• eins\n• zwei", Prompts.tidy("* **eins**\n- zwei"))
    }

    @Test fun agentPlansAndUsesTools() = kotlinx.coroutines.runBlocking {
        val day = 86_400_000L
        val ads = (1..6).map { mail("angebot$it@shop.de", "Nur heute $it", date = (100 - it) * day).copy(uid = it.toLong()) }
        val parcel = mail("info@post.de", "Deine Sendung ist unterwegs", date = 99 * day).copy(uid = 7)
        val data = Agent.Data(ads + parcel, { if (it == parcel) "Relevant" else "Werbung" }, { "Inhalt" }, 100 * day)
        // Zählen ohne Modell
        val count = Agent.run("Wie oft bekomme ich Werbung?", emptyList(), data, { error("nicht fragen") }) {}
        assertTrue(count.text, count.text.startsWith("Werbung: 6 in den letzten 6 Tagen"))
        // Sonst: verstehen, suchen, Mail prüfen
        val asked = mutableListOf<String>()
        val found = Agent.run("Wo bleibt meine Sendung?", emptyList(), data, {
            asked += it
            if ("ABSENDER:" in it) "ABSENDER: -\nSUCHE: Paket, Lieferung" else if ("Deine Sendung" in it) "JA: Sie ist unterwegs." else "NEIN"
        }) {}
        assertTrue(found.text, found.text.startsWith("Sie ist unterwegs."))
        assertEquals(parcel, found.sources.first())
        // Lehnt das Modell alles ab, bleiben die Treffer
        val refused = Agent.run("Sendung?", emptyList(), data, { error("abgelehnt") }) {}
        assertEquals(parcel, refused.sources.first())
    }

    @Test fun agentSearchesAgainAndAsksWhoIsMeant() = kotlinx.coroutines.runBlocking {
        val day = 86_400_000L
        val wrong = mail("info@werk.de", "Termin Werkstatt", date = 90 * day).copy(uid = 1)
        val right = mail("auto@pruefstelle.de", "Hauptuntersuchung", date = 80 * day).copy(uid = 2)
        val data = Agent.Data(
            listOf(wrong), { "Relevant" }, { "" }, 100 * day,
            search = { word, _, _, _ -> if (word == "hauptuntersuchung") listOf(right) else emptyList() },
        )
        val answer = Agent.run("Wann ist mein Termin?", emptyList(), data, {
            when {
                "ABSENDER:" in it -> "ABSENDER: -\nSUCHE: Werkstatt"
                "Hauptuntersuchung" in it -> "JA: Am 3. März."
                else -> "NEIN\nSUCHE: Hauptuntersuchung"
            }
        }) {}
        assertTrue(answer.text, "3. März" in answer.text)
        assertEquals(listOf(right), answer.sources)

        val people = listOf(mail("juergen1@gmail.com", "Hallo").copy(from = "Jürgen A"), mail("juergenb@gmx.de", "Hi").copy(from = "Jürgen B", uid = 2))
        assertEquals(2, Agent.ambiguous(people, "Jürgen").size)
        val company = listOf(mail("news@laden.de", "a").copy(from = "Laden"), mail("service@laden.de", "b").copy(from = "Laden", uid = 2))
        assertTrue(Agent.ambiguous(company, "Laden").isEmpty())
    }

    @Test fun agentTrustsOnlyWhatWasAsked() = kotlinx.coroutines.runBlocking {
        val day = 86_400_000L
        val club = mail("post@turnverein.de", "Kursprogramm", unread = false, date = 95 * day).copy(uid = 1, from = "Turnverein")
        val bank = mail("info@bank.de", "Ihr Kontoauszug", date = 99 * day).copy(uid = 2)
        val searched = mutableListOf<String>()
        val data = Agent.Data(listOf(bank, club), { "Relevant" }, { "" }, 100 * day, search = { q, _, _, _ -> searched += q; if (q == Agent.FROM + "turnverein") listOf(club) else emptyList() })
        // Ungelesen und Zählen ohne Modell
        assertEquals(listOf(bank), Agent.run("Was ist noch ungelesen?", emptyList(), data, { error("nicht fragen") }) {}.sources)
        assertTrue(Agent.run("Wie viele Mails von Turnverein?", emptyList(), data, { error("nicht fragen") }) {}.text.startsWith("Turnverein: 1 "))
        // Nur nach dem Absender suchen und zusammenfassen
        searched.clear()
        val news = Agent.run("gibt es was Neues von Turnverein", emptyList(), data, { if ("ART:" in it) "ART: ANTWORT\nABSENDER: Turnverein\nTHEMA: -" else "• Kurse" }) {}
        assertEquals(listOf(club), news.sources)
        assertEquals(listOf(Agent.FROM + "turnverein"), searched)
        // Ein erfundener Absender zählt nicht: es wird nach dem Inhalt gesucht
        searched.clear()
        Agent.run("Wo ist der Link zum Kontoauszug?", emptyList(), data, { if ("ART:" in it) "ART: ANTWORT\nABSENDER: Turnverein\nTHEMA: -" else "NEIN" }) {}
        assertTrue(searched.toString(), searched.isNotEmpty() && searched.none { it.startsWith(Agent.FROM) })
    }

    @Test fun agentSearchesSeveralNamesAtOnce() = kotlinx.coroutines.runBlocking {
        val news = mail("info@konzern.de", "Neue Bedingungen", date = 90).copy(uid = 1, from = "Konzern")
        var running = 0
        var most = 0
        val data = Agent.Data(
            emptyList(), { "Relevant" }, { "" }, 100,
            search = { word, _, _, _ ->
                most = maxOf(most, ++running)
                kotlinx.coroutines.delay(20)
                running--
                if (word == Agent.FROM + "konzern") listOf(news) else emptyList()
            },
        )
        val answer = Agent.run("Frage zum Dienst", emptyList(), data, { if ("Von wem" in it) "Dienst, Konzern" else if ("ART:" in it) "ART: ÜBERSICHT\nTHEMA: -" else "• Bedingungen" }) {}
        assertEquals(listOf(news), answer.sources)
        assertTrue("parallel: $most", most in 2..3)
    }

    @Test fun agentSplitsCompoundsAndQuotesTheAmount() = kotlinx.coroutines.runBlocking {
        val day = 86_400_000L
        val flight = mail("info@fluege.de", "Preis für deinen Flug", date = 99 * day).copy(uid = 1, preview = "Der Preis kostet jetzt weniger")
        val bill = mail("service@netz.de", "Glasfaser-Rechnung", date = 90 * day).copy(uid = 2, preview = "Ihr Vertrag")
        val data = Agent.Data(listOf(flight, bill), { "Relevant" }, { if (it == bill) "Zu zahlender Betrag\n31,50 €" else "Preis 99,00 €" }, 100 * day)
        val answer = Agent.run("was kostet mein Glasfaservertrag", emptyList(), data, { if ("ART:" in it) "ART: ANTWORT\nABSENDER: -\nTHEMA: Preis, Kosten" else "NEIN" }) {}
        assertEquals(bill, answer.sources.first())
        assertTrue(answer.text, "31,50" in answer.text)
        // „Neues auf X“: X ist ein Absender, keine allgemeine Übersicht
        val news = Agent.run("was gibts neues auf netz", emptyList(), data, { if ("ART:" in it) "ART: ÜBERSICHT\nABSENDER: -\nTHEMA: -" else "• Rechnung" }) {}
        assertEquals(listOf(bill), news.sources)
    }

    @Test fun agentFindsMultiPartNamesAndLinks() = kotlinx.coroutines.runBlocking {
        val day = 86_400_000L
        val fund = mail("app@meine.abkasse.de", "Ihre Unterlagen", date = 98 * day).copy(uid = 1, from = "app@meine.abkasse.de")
        val other = mail("info@wunderbar.de", "Neues von der Bar", date = 99 * day).copy(uid = 2)
        val rental = mail("info@waldsee-kanus.de", "Status der Bestellung", date = 97 * day).copy(uid = 3, from = "Waldsee-Kanus")
        val agb = mail("news@dienst.de", "Änderung der Bedingungen", date = 99 * day).copy(uid = 4, from = "Link")
        val data = Agent.Data(
            listOf(fund, other, rental, agb), { "Relevant" },
            { if (it == rental) "Alles über diesen Link:\nhttps://www.waldsee-kanus.de/bestellung?1234." else "Hallo" }, 100 * day,
        )
        assertEquals("abkasse", Agent.namedSender("was gibts neues von der ab kasse", data.mails))
        val news = Agent.run("was gibts neues von der ab kasse", emptyList(), data, { if ("ART:" in it) "ART: ÜBERSICHT" else "• Unterlagen" }) {}
        assertEquals(listOf(fund), news.sources)
        val link = Agent.run("findest du den link für meinen Kanufahrgutschein", emptyList(), data, { if ("ART:" in it) "ART: ANTWORT" else "NEIN" }) {}
        assertEquals(rental, link.sources.first())
        assertTrue(link.text, "https://www.waldsee-kanus.de/bestellung?1234" in link.text)
    }

    @Test fun agentLetsTheModelPickTheSender() = kotlinx.coroutines.runBlocking {
        val day = 86_400_000L
        val fund = mail("app@meine.abkasse.de", "Ihre Unterlagen", date = 98 * day).copy(uid = 1, from = "app@meine.abkasse.de")
        val other = mail("info@wunderbar.de", "Neues von der Bar", date = 99 * day).copy(uid = 2)
        val data = Agent.Data(listOf(fund, other), { "Relevant" }, { "" }, 100 * day)
        var asked = 0
        val answer = Agent.run("irgendwas neues zur ab kasse?", emptyList(), data, { asked++; if ("Von wem" in it) "ab kasse" else "• Unterlagen" }) {}
        assertEquals(listOf(fund), answer.sources)
        // Nur ein Name: eine Frage nach dem Absender und die Zusammenfassung, mehr nicht
        assertEquals(2, asked)
        assertEquals("", Agent.senderFrom("-", "wo ist die Rechnung"))
        assertNull(Agent.senderFrom("mir", "was wollte sie von mir"))
        assertNull(Agent.senderFrom("Facebook", "wie lautet der Link"))
        assertEquals("Lea", Agent.senderFrom("Name: Lea", "was wollte lea von mir"))
    }

    @Test fun calendarSearch() {
        val agenda = de.nico.mail.calendar.domain.Agenda
        assertTrue(agenda.found("zahnartz", "Zahnarzt Kontrolle Praxis"))
        assertTrue(agenda.found("kontrolle praxis", "Zahnarzt Kontrolle Praxis"))
        assertTrue(!agenda.found("friseur", "Zahnarzt Kontrolle Praxis"))
        assertTrue(!agenda.found("", "Zahnarzt"))
    }

    @Test fun agentNeverTakesAPronounAsSender() = kotlinx.coroutines.runBlocking {
        val day = 86_400_000L
        val friend = mail("lea.muster@gmail.com", "Kommst du Samstag?", date = 98 * day).copy(uid = 1, from = "Lea Muster")
        val shop = mail("info@mirabella.de", "Letzte Chance", date = 99 * day).copy(uid = 2, from = "Mirabella")
        val data = Agent.Data(listOf(friend, shop), { "Relevant" }, { "" }, 100 * day)
        assertEquals("", Agent.namedSender("was wollte sie von mir", data.mails))
        val answer = Agent.run("was wollte lea von mir letztens", emptyList(), data, { if ("ART:" in it) "keine Ahnung" else "• Samstag" }) {}
        assertEquals(listOf(friend), answer.sources)
    }

    @Test fun agentReadsThePassageThatAnswersTheQuestion() {
        val long = "Guten Tag.\n" + "Allgemeine Hinweise zu unserem Service.\n".repeat(60) + "Ihr Tarif kostet 42,95 € im Monat.\nViele Grüße"
        val part = Agent.passages(long, listOf("tarif", "kostet"), 300)
        assertTrue(part, "42,95" in part)
        assertTrue(part.length <= 320)
        assertEquals(listOf("rechnung", "monatlicher beitrag"), Agent.words("Rechnung, monatlicher Beitrag, das ist ein ganzer Satz ohne Sinn"))
        assertEquals(Agent.Task.ANSWER, Agent.plan("keine Zeilen").task)
        assertEquals(Agent.Plan(Agent.Task.OVERVIEW, words = listOf("miete")), Agent.plan("ART: ÜBERSICHT\nABSENDER: -\nTHEMA: Miete"))
    }

    @Test fun agentFindsTopSenderAcrossTheWholeCalendarMonth() = kotlinx.coroutines.runBlocking {
        val now = java.time.Instant.parse("2026-12-30T12:00:00Z").toEpochMilli()
        val zone = java.time.ZoneId.systemDefault()
        val monthStart = java.time.LocalDate.of(2026, 12, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val day = 86_400_000L
        val first = mail("A@example.de", "Erste", date = now - day).copy(uid = 1, from = "A")
        val second = mail("B@example.de", "Zweite", date = now - 2 * day).copy(uid = 2, from = "B")
        val third = mail("A@example.de", "Dritte", date = now - 3 * day).copy(uid = 3, from = "A")
        val data = Agent.Data(
            listOf(first, second),
            { "Relevant" },
            { "" },
            now,
            search = { query, since, until, limit ->
                assertEquals("", query)
                assertEquals(monthStart, since)
                assertNull(until)
                assertEquals(1000, limit)
                listOf(third)
            },
        )
        val answer = Agent.run(
            "Welcher Absender schickte mir diesen Monat am meisten Mails?",
            emptyList(), data, { error("deterministische Werkzeugwahl") },
        ) {}
        assertTrue(answer.text, "A (2)" in answer.text)
        assertEquals(listOf(first, third).map { it.key }.toSet(), answer.sources.map { it.key }.toSet())
        val lastMonth = Agent.period("Wer schrieb im letzten Monat am meisten?", now)
        assertEquals(java.time.LocalDate.of(2026, 11, 1).atStartOfDay(zone).toInstant().toEpochMilli(), lastMonth.since)
        assertEquals(monthStart, Agent.period("letzten Monat", now).until)
    }

    @Test fun agentSearchesServerAndGivesMailTextWhenModelRefuses() = kotlinx.coroutines.runBlocking {
        val day = 86_400_000L
        val now = 100 * day
        val remote = mail("service@anbieter.de", "Dein Paket", date = now - day).copy(preview = "Zustellung am Freitag")
        var searched = false
        val data = Agent.Data(
            emptyList(), { "Relevant" }, { "" }, now,
            load = { it.preview },
            search = { query, _, _, _ -> if (query == "paket") searched = true; listOf(remote) },
        )
        val answer = Agent.run(
            "Wo ist mein Paket?",
            emptyList(), data,
            { error("Modell lehnt ab") },
        ) {}
        assertTrue(searched)
                assertEquals(listOf(remote), answer.sources)
    }

    @Test fun agentResolvesNumberedMailFromPreviousAnswer() = kotlinx.coroutines.runBlocking {
        val mails = (1..20).map { mail("sender$it@example.de", "Betreff $it", date = it.toLong()) }
        val data = Agent.Data(
            mails, { "Relevant" }, { "" }, 100,
            references = mails,
        )
        val answer = Agent.run("Was bitte ist Mail 20?", emptyList(), data, { error("kein Modell nötig") }) {}
        assertTrue(answer.text, "Betreff 20" in answer.text)
        assertEquals(listOf(mails.last()), answer.sources)
    }

    @Test
    fun longHeaderLinesAreBroken() {
        val long = "a".repeat(1500) + " " + "wort ".repeat(400)
        val out = de.nico.mail.core.domain.Headers.limit(long)
        assert(out.lines().all { it.length <= 600 })
        check(long.filterNot { it == ' ' } == out.filterNot { it == ' ' || it == '\n' })
        check(de.nico.mail.core.domain.Headers.limit("kurz") == "kurz")
    }

    @Test
    fun retrievalWorksForAnyTopic() {
        val prompts = de.nico.mail.ai.domain.Prompts
        val dentist = mail("praxis@zahn.de", "Ihr Kontrolltermin")
        val heating = mail("service@waerme.de", "Wartung der Heizung")
        val other = (1..10).map { mail("x$it@laden.de", "Ihr Angebot $it") }
        val all = other + dentist + heating
        check(prompts.relevantFor("Wann wird die Heizung gewartet?", all, { "" }, 3).first() == heating)
        // Tippfehler und Nachfrage mit Thema aus der Frage davor
        check(prompts.relevantFor("Kontroltermin", all, { "" }, 3).first() == dentist)
        check(prompts.relevantFor("und wann genau?", all, { "" }, 3, "Ihr Kontrolltermin beim Zahnarzt").first() == dentist)
    }

    @Test
    fun searchExplainsItsHits() {
        val index = de.nico.mail.search.domain.IndexedMail("k", setOf("boote"), setOf("gutschein"), setOf("doeners"), false)
        val explain = { text: String -> de.nico.mail.search.domain.MailIndex.explain(de.nico.mail.core.model.SearchQuery(text = text), index).single() }
        check(explain("gutschein").let { !it.fuzzy && it.field == "Betreff" })
        check(explain("döner").let { !it.fuzzy && it.found == "doeners" })
        check(explain("gutschien").fuzzy)
        check(explain("festnetz").found == null)
    }

    @Test
    fun disguisedSender() {
        val spam = de.nico.mail.core.domain.Spam
        check(spam.oddName("4471902256@anbieter.com") == 2)
        check(spam.oddName("noreply-20261229@firma.de") == 0)
        check(spam.oddName("max.mustermann1990@firma.de") == 0)
        check(spam.check(mail("4471902256@anbieter.com", "Hallo").copy(from = "Stadtwerke Musterstadt"), false) { false }.risk == Risk.SUSPECT)
        check(spam.disguisedLetters("&#72;&#97;&#108;&#108;&#111; ".repeat(4)))
        check(!spam.disguisedLetters("Gr&#252;&#223;e &#38; mehr ".repeat(20)))
    }

    @Test fun trustedLinks() {
        val plain = de.nico.mail.core.domain.Links::plain
        assertTrue(plain("https://shop.example.org/bestellung?id=1"))
        listOf("http://shop.example.org", "https://192.168.0.1/a", "https://bank.example.org@boese.example/", "https://xn--bnk-qla.example/",
            "https://shop.example.org:8443/", "mailto:a@example.org").forEach { assertFalse(it, plain(it)) }
        assertTrue(de.nico.mail.core.domain.Links.shortName("sehr_langer_dateiname_einer_rechnung_2026.pdf").endsWith(".pdf"))
    }

    @Test fun recipientChips() {
        val r = de.nico.mail.core.domain.Recipients
        assertEquals(listOf("a@x.de") to "b@", r.parts("a@x.de, b@", true))
        assertEquals(listOf("a@x.de", "b@x.de") to "", r.parts("a@x.de, b@x.de", false))
        assertEquals("a@x.de, b@x.de, ", r.type(listOf("a@x.de"), "b@x.de "))
        assertEquals("Anna ", r.type(emptyList(), "Anna "))
    }

    @Test fun addressLookup() {
        val a = de.nico.mail.core.domain.Addresses
        assertEquals("Erika Muster", a.asked("Was ist die E-Mail Adresse von Erika Muster?"))
        assertEquals(null, a.asked("Was wollte Erika von mir?"))
        val list = listOf(de.nico.mail.core.domain.Contact("Muster Shop", "noreply@muster.example", true),
            de.nico.mail.core.domain.Contact("Erika Muster", "erika@example.org"))
        assertEquals("erika@example.org", a.find(list, "muster").first().address)
    }

    @Test fun knownSendersIgnoreSoftHints() {
        val m = mail("info@verein.xyz", "Letzte Erinnerung: Beitrag")
        assertEquals(Risk.SUSPECT, Spam.check(m, false) { false }.risk)
        assertEquals(Risk.NONE, Spam.check(m, false, written = true) { false }.risk)
        // Ohne saubere Server-Prüfung hilft Bekanntheit nicht, ebenso wenig gegen harte Hinweise
        assertEquals(Risk.SUSPECT, Spam.check(m.copy(unverified = true), false, written = true) { false }.risk)
        assertEquals(Risk.DANGER, Spam.check(m.copy(serverSpam = true), false, written = true) { false }.risk)
    }

    @Test fun ownTemplates() {
        val d = de.nico.mail.ai.domain.Draft
        val first = de.nico.mail.ai.domain.Draft.Own("Stammtisch", "Tisch reservieren")
        val list = d.keep(d.keep(emptyList(), first), first.copy(name = "stammtisch", wish = "neu"))
        assertEquals(listOf("neu"), list.map { it.wish })
        assertEquals(null, d.read("Betreff: Tisch\n\nGuten Tag, ich komme am [Datum] zu Ihnen. Viele Grüße"))
        val known = listOf(de.nico.mail.core.domain.Contact("Erika Muster", "erika@example.org"))
        assertEquals("Erika", de.nico.mail.core.domain.Addresses.named(known, "schreib erika ne mail"))
    }

    @Test fun hugeTextWithoutAttachmentCountsAsSpamSignal() {
        val m = mail("news@beispiel.info", "Angebot").copy(account = "ich@test.de", from = "News")
        val huge = de.nico.mail.core.model.Body("x", "<p>x</p>", emptyList(), null, false, "fremd@beispiel.de", textBytes = 50_000_000, cut = true)
        assertEquals(Risk.SUSPECT, Spam.check(m, false, body = huge) { false }.risk)
        // An mich gerichtet, normal groß, vertraut oder mit Anhang: kein Verdacht
        assertEquals(Risk.NONE, Spam.check(m, false, body = huge.copy(to = "ich@test.de")) { false }.risk)
        assertEquals(Risk.NONE, Spam.check(m, false, body = huge.copy(textBytes = 5_000)) { false }.risk)
        assertEquals(Risk.NONE, Spam.check(m, true, body = huge) { false }.risk)
        val file = de.nico.mail.core.model.Attachment(1, "log.zip", "application/zip", 10)
        assertEquals(Risk.NONE, Spam.check(m, false, body = huge.copy(attachments = listOf(file))) { false }.risk)
    }

<<<<<<< HEAD
    @Test fun fullTextPageIsHarmlessAndComplete() {
        val out = java.io.StringWriter()
        de.nico.mail.core.domain.FullText.page(("<script>a&b</script>" + "x".repeat(250_000)).reader(), out, false)
        val page = out.toString()
        assertTrue("&lt;script&gt;a&amp;b&lt;/script&gt;" in page)
        assertTrue("<script>" !in page)
        assertEquals(3, page.split("<div>").size - 1)
        assertEquals(250_000 + 1, page.substringAfter("</style>").count { it == 'x' } + 1)
=======
    @Test fun fullTextPagesAreHarmlessAndComplete() {
        val dir = java.nio.file.Files.createTempDirectory("seiten").toFile()
        val pages = de.nico.mail.email.domain.FullText.pages(("<script>a&b</script>" + "x".repeat(250_000)).reader(), dir, false)
        assertEquals(3, pages.size)
        val text = pages.joinToString("") { it.readText().substringAfter("<body>") }
        assertEquals("&lt;script&gt;a&amp;b&lt;/script&gt;" + "x".repeat(250_000), text)
        assertEquals(1, de.nico.mail.email.domain.FullText.pages("".reader(), dir, true).size)
        dir.deleteRecursively()
>>>>>>> main
    }
}
