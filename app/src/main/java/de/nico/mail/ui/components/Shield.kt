package de.nico.mail.ui.components

import androidx.compose.material.icons.outlined.VerifiedUser
import de.nico.mail.ui.Green
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import de.nico.mail.ui.White
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.security.domain.Risk
import de.nico.mail.security.domain.Spam
import de.nico.mail.security.domain.Verdict
import de.nico.mail.ui.Grey
import de.nico.mail.ui.Red
import de.nico.mail.ui.Yellow

@Composable
private fun Answer(label: String, color: Color, onClick: () -> Unit) = Text(
    label,
    Modifier.clip(CircleShape).border(1.dp, color.copy(alpha = 0.7f), CircleShape).clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 8.dp),
    color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold,
)

/** Vor dem Absendernamen. Rot: gefährlich. Gelb: vermutlich Spam. Grün: vertraut. */
@Composable
fun Shield(risk: Risk, modifier: Modifier = Modifier, trusted: Boolean = false) {
    val (icon, color, label) = when {
        risk == Risk.DANGER -> Triple(Icons.Outlined.GppBad, Red, "Gefährlich")
        risk == Risk.SUSPECT -> Triple(Icons.Outlined.GppMaybe, Yellow, "Vermutlich Spam")
        trusted -> Triple(Icons.Outlined.VerifiedUser, Green, "Vertrauter Absender")
        else -> return
    }
    Icon(icon, label, modifier, tint = color)
}

/** Ohne vorangestellte Zeichen wie Häkchen oder Schilde: die darf nur die App selbst setzen. */
fun senderName(name: String, address: String) = name.dropWhile {
    it.isWhitespace() || it.isSurrogate() || Character.getType(it) == Character.OTHER_SYMBOL.toInt() ||
        Character.getType(it) == Character.NON_SPACING_MARK.toInt() || it == '\u200d'
}.ifEmpty { address }

@Composable
fun VerdictBanner(verdict: Verdict, trust: () -> Unit, spam: (() -> Unit)?) {
    if (verdict.risk == Risk.NONE) return
    val danger = verdict.risk == Risk.DANGER
    val color = if (danger) Red else Yellow
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(shape)
            .background(color.copy(alpha = 0.12f)).border(1.dp, color.copy(alpha = 0.6f), shape).padding(12.dp),
    ) {
        Shield(verdict.risk, Modifier.size(28.dp))
        Column(Modifier.padding(start = 10.dp)) {
            Text(if (verdict.confirmed) "Spam" else if (danger) "Achtung, gefährlich" else "Vermutlich Spam", color = color, fontWeight = FontWeight.Bold)
            verdict.reasons.forEach {
                Row(Modifier.padding(top = 6.dp)) {
                    Text("•", Modifier.padding(end = 8.dp), color = color, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(it, fontSize = 14.sp, lineHeight = 19.sp)
                }
            }
            if (danger) Text("Links und Bilder sind gesperrt.", fontSize = 13.sp, color = Grey)
            // Bündig mit dem Text darüber, beide Antworten nebeneinander
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Answer("Kein Spam", White, trust)
                if (spam != null) Answer("Ist Spam", Red, spam)
            }
        }
    }
}
