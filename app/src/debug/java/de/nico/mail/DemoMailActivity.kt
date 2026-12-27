package de.nico.mail

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.HtmlView
import de.nico.mail.core.designsystem.MailTheme
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.model.Attachment
import de.nico.mail.core.model.Body
import de.nico.mail.core.model.Mail
import de.nico.mail.thread.ui.ReadScreen

class DemoMailActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    /** Die echte Leseansicht mit langer Beispielmail, um das Scrollen zu prüfen. */
    private fun read() {
        val mail = Mail("demo@example.org", 99, "Beispiel GmbH", "info@beispiel.example", "Ein ziemlich langer Betreff, der im eingeklappten Kopf durchlaufen soll", System.currentTimeMillis(), false, false)
        val text = (1..60).joinToString("") { "<p>Absatz $it: Dies ist eine lange Beispielmail zum Scrollen.</p>" }
        model.preload(
            mail,
            Body("", "<div style='background:#fff;color:#222'><p>Besuch uns: Hauptstraße 5, 12345 Musterstadt</p><p>Zweiter Ort: Beispielweg 3, 12345 Musterstadt</p>$text</div>", listOf(Attachment(0, "rechnung.pdf", "application/pdf", 120_000), Attachment(1, "bedingungen.pdf", "application/pdf", 80_000)), "<https://example.org/ab>", false, ""),
        )
        setContent { MailTheme { Surface(Modifier.fillMaxSize(), color = Black) { Box(Modifier.safeDrawingPadding()) { ReadScreen(model, mail) } } } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("read", false)) return read()
        val html = "<meta name='color-scheme' content='light only'><div style='background:#ffffff;color:#222;font-family:sans-serif;padding:16px'>" +
            "<h2 style='color:#0a3d91'>Deine Rechnung ist da</h2><p>Hallo Nico,<br>deine Abrechnung für Dezember liegt bereit.</p>" +
            "<table style='width:100%;background:#f2f2f2'><tr><td>Betrag</td><td align='right'><b>42,10 EUR</b></td></tr></table>" +
            "<p><a href='https://example.org'>Zum Kundenportal</a></p></div>"
        // Fest gebaute Mail wie von großen Anbietern: muss ganz sichtbar sein
        val wide = "<table width='600' cellpadding='0' style='background:#fff;color:#222'><tr><td style='background:#e20074;color:#fff;padding:24px' align='right'>LOGO RECHTS</td></tr>" +
            "<tr><td style='padding:40px'>Guten Tag, für die Adresse erhalten Sie mit dieser E-Mail die Benachrichtigung zu Ihrer aktuellen Rechnung.</td></tr>" +
            "<tr><td><table width='100%'><tr><th>Status</th><th>Job</th><th>Anmerkungen</th></tr><tr><td>x</td><td>APK bauen / build</td><td>2</td></tr></table></td></tr></table>"
        val shown = if (intent.getBooleanExtra("wide", false)) wide else html
        setContent {
            MailTheme {
                HtmlView(shown, false, true, {}, Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp).panel(20))
            }
        }
    }
}
