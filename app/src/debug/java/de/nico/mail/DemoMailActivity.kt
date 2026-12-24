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
        setContent {
            MailTheme {
                HtmlView(html, false, true, {}, Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp).panel(20))
            }
        }
    }
}
