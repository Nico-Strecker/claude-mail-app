package de.nico.mail

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun Glow() {
    val move by rememberInfiniteTransition(label = "glow").animateFloat(
        0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "move",
    )
    Canvas(Modifier.fillMaxSize()) {
        fun blob(x: Float, y: Float, r: Float, color: Color) {
            val center = Offset(size.width * x, size.height * y)
            drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center, r), r, center)
        }
        blob(0.05f + 0.5f * move, 0.22f + 0.1f * move, size.width * 0.8f, Green.copy(alpha = 0.35f))
        blob(1f - 0.4f * move, 0.6f - 0.1f * move, size.width * 0.7f, Color(0xFF2E4A22).copy(alpha = 0.8f))
    }
}

@Composable
fun WelcomeScreen(model: AppModel) = Box(Modifier.fillMaxSize()) {
    Glow()
    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Spacer(Modifier.weight(1f))
        Text("Willkommen.", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = White)
        Text("Deine Mail, so wie du sie willst.", fontSize = 17.sp, color = Grey)
        Spacer(Modifier.weight(1f))
        Button({ model.screen = Screen.Setup }, Modifier.fillMaxWidth().height(58.dp)) { Text("Los geht’s") }
        Text(
            "Passwörter werden mit dem Android-Keystore verschlüsselt.",
            Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp), fontSize = 12.sp, color = Grey,
        )
    }
}

private data class Provider(val name: String, val imap: String, val smtp: String, val smtpPort: Int, val hint: String)

private val providers = listOf(
    Provider("Gmail", "imap.gmail.com", "smtp.gmail.com", 465,
        "Gmail braucht ein App-Passwort (Google-Konto > Sicherheit, 2-Faktor nötig). Die Google-Anmeldung kommt später."),
    Provider("GMX", "imap.gmx.net", "mail.gmx.net", 587, "IMAP zuerst in den GMX-Einstellungen im Browser aktivieren."),
    Provider("Web.de", "imap.web.de", "smtp.web.de", 587, "IMAP zuerst in den Web.de-Einstellungen im Browser aktivieren."),
    Provider("Eigener Server", "", "", 465, "Nur verschlüsselt: IMAP über SSL, SMTP über SSL (465) oder STARTTLS (587)."),
)

@Composable
fun SetupScreen(model: AppModel) {
    var index by rememberSaveable { mutableStateOf(0) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var imap by rememberSaveable { mutableStateOf("") }
    var imapPort by rememberSaveable { mutableStateOf("993") }
    var smtp by rememberSaveable { mutableStateOf("") }
    var smtpPort by rememberSaveable { mutableStateOf("465") }
    val p = providers[index]
    val custom = p.imap.isEmpty()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Konto verbinden", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        providers.chunked(2).forEach { row ->
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach {
                    FilterChip(it == p, { index = providers.indexOf(it) }, { Text(it.name) })
                }
            }
        }
        Text(p.hint, color = Grey, fontSize = 13.sp)
        Field("E-Mail-Adresse", email, KeyboardType.Email) { email = it }
        OutlinedTextField(
            password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Passwort") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        if (custom) {
            Field("IMAP-Server", imap, KeyboardType.Uri) { imap = it }
            Field("IMAP-Port", imapPort, KeyboardType.Number) { imapPort = it }
            Field("SMTP-Server", smtp, KeyboardType.Uri) { smtp = it }
            Field("SMTP-Port", smtpPort, KeyboardType.Number) { smtpPort = it }
        }
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val ready = email.contains('@') && password.isNotEmpty() && (!custom || (imap.isNotBlank() && smtp.isNotBlank()))
        Button(
            {
                model.addAccount(
                    Account(
                        email.trim(),
                        if (p.name == "Gmail") password.replace(" ", "") else password,
                        if (custom) imap.trim() else p.imap,
                        if (custom) imapPort.toIntOrNull() ?: 993 else 993,
                        if (custom) smtp.trim() else p.smtp,
                        if (custom) smtpPort.toIntOrNull() ?: 465 else p.smtpPort,
                    )
                )
            },
            Modifier.fillMaxWidth().height(54.dp), enabled = ready && !model.busy,
        ) { Text("Verbinden") }
        TextButton({ model.screen = if (model.accounts.isEmpty()) Screen.Welcome else Screen.Inbox }) { Text("Zurück") }
    }
}

@Composable
fun Field(label: String, value: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) =
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
    )
