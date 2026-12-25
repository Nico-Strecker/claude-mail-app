package de.nico.mail

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.nico.mail.ui.*

class DemoMailActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val html = "<div style='background:#ffffff;color:#222;font-family:sans-serif;padding:16px'>" +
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
