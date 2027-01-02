package de.nico.mail.accounts.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Input
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.LoadingBar
import de.nico.mail.core.designsystem.MailSwitch
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.core.designsystem.White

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
fun WelcomeScreen(start: () -> Unit) = Box(Modifier.fillMaxSize()) {
    Glow()
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
        Spacer(Modifier.weight(1f))
        Text("Willkommen.", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = White)
        Text("Deine Mail, so wie du sie willst.", fontSize = 17.sp, color = Grey)
        Spacer(Modifier.weight(1f))
        Button(start, Modifier.fillMaxWidth().height(58.dp)) { Text("Los geht’s") }
        Text(
            "Passwörter werden mit dem Android-Keystore verschlüsselt.",
            Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp), fontSize = 12.sp, color = Grey,
        )
    }
}

@Composable
private fun ProviderCard(p: Provider, selected: Boolean, onClick: () -> Unit) {
    val background by animateColorAsState(if (selected) GreenDark else Panel, label = "card")
    val border by animateColorAsState(if (selected) Green else Line, label = "border")
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(background).border(1.dp, border, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Black), contentAlignment = Alignment.Center) {
            Text(p.badge, color = Green, fontWeight = FontWeight.ExtraBold)
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(p.name, fontWeight = FontWeight.Bold)
            Text(p.sub, color = if (selected) Green else Grey, fontSize = 12.sp)
        }
    }
}

@Composable
fun SetupScreen(
    state: SetupUiState, edit: ((SetupUiState) -> SetupUiState) -> Unit,
    contacts: (Boolean) -> Unit, connect: () -> Unit, back: () -> Unit,
) {
    val p = state.provider

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Konto verbinden", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        providers.forEach { ProviderCard(it, it == p) { edit { s -> s.copy(provider = it) } } }
        AnimatedContent(p.hint, label = "hint") { Text(it, color = Grey, fontSize = 13.sp) }
        Input("E-Mail-Adresse", state.email, type = KeyboardType.Email) { v -> edit { it.copy(email = v) } }
        OutlinedTextField(
            state.password, { v -> edit { it.copy(password = v) } }, Modifier.fillMaxWidth(), label = { Text("Passwort") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        AnimatedVisibility(p.custom) { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Input("IMAP-Server", state.imap, type = KeyboardType.Uri) { v -> edit { it.copy(imap = v) } }
            Input("IMAP-Port", state.imapPort, type = KeyboardType.Number) { v -> edit { it.copy(imapPort = v) } }
            Input("SMTP-Server", state.smtp, type = KeyboardType.Uri) { v -> edit { it.copy(smtp = v) } }
            Input("SMTP-Port", state.smtpPort, type = KeyboardType.Number) { v -> edit { it.copy(smtpPort = v) } }
        } }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Kontaktfotos verwenden")
                Text("Fragt nach Zugriff auf deine Kontakte. Alles bleibt auf dem Handy.", color = Grey, fontSize = 12.sp)
            }
            MailSwitch(state.contactPhotos, contacts)
        }
        if (state.busy) LoadingBar()
        Button(
            connect, Modifier.fillMaxWidth().height(54.dp), enabled = state.ready,
        ) { Text("Verbinden") }
        TextButton(back) { Text("Zurück") }
    }
}
