package de.nico.mail

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import de.nico.mail.email.domain.Account
import de.nico.mail.email.domain.Mail
import de.nico.mail.folder.domain.Condition
import de.nico.mail.folder.domain.Field
import de.nico.mail.folder.domain.Folder
import de.nico.mail.settings.domain.Settings
import de.nico.mail.settings.infrastructure.Store

class DemoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val me = "demo@example.org"
        val now = System.currentTimeMillis()
        var uid = 0L
        fun mail(from: String, address: String, subject: String, preview: String, hours: Int, unread: Boolean, bulk: Boolean = false, file: Boolean = false) =
            Mail(
                me, ++uid, from, address, subject, now - hours * 3_600_000L, unread, bulk,
                if (file) listOf("rechnung-dezember.pdf", "agb.pdf") else emptyList(), preview,
            )
        Store(this).apply {
            saveAccounts(listOf(Account(me, "demo", "imap.invalid", 993, "smtp.invalid", 465)))
            cacheMails(
                listOf(
                    mail("Beispielbank", "service@bank.example", "Dein Bestätigungscode", "Dein Code lautet 482 913.", 1, true),
                    mail("Lena Muster", "lena@example.org", "Morgen um 18 Uhr?", "Passt dir das beim Italiener?", 2, true),
                    mail("Stadtwerke", "rechnung@stadtwerke.example", "Deine Rechnung ist da", "Fällig am 05.01. Die Rechnung hängt an.", 5, true, file = true),
                    mail("Paketdienst", "info@paket.example", "Dein Paket kommt", "Zustellung voraussichtlich 28.12.", 9, false),
                    mail("Verein Muster", "vorstand@verein.example", "Einladung zur Versammlung", "Termin am 12.01. um 19 Uhr.", 26, false, file = true),
                    mail("casey@xvhuiuiqequyfe.site", "casey@xvhuiuiqequyfe.site", "Die Kapsel, über die alle reden", "Jetzt sichern.", 4, true),
                    mail("Modekontor", "angebote@mode.example", "Nur heute: 20 %", "Sichere dir den Rabatt.", 3, true, bulk = true),
                    mail("Netzwerk", "news@linkedin.com", "3 neue Profilbesuche", "Sieh nach, wer da war.", 30, true, bulk = true),
                ),
            )
            saveFolders(
                listOf("Rechnungen" to "rechnung", "Verein" to "verein", "Bestellungen" to "paket")
                    .map { Folder(it.first, listOf(Condition(Field.SUBJECT, it.second), Condition(Field.FROM, it.second))) },
            )
            saveSettings(Settings(logos = false, notifications = false))
        }
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
