package de.nico.mail.ui.components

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
import androidx.compose.material3.TextButton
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

/** Rotes Schild: gefährlich. Gelbes Schild: vermutlich Spam. */
@Composable
fun Shield(risk: Risk, modifier: Modifier = Modifier) {
    if (risk == Risk.NONE) return
    val danger = risk == Risk.DANGER
    Icon(
        if (danger) Icons.Outlined.GppBad else Icons.Outlined.GppMaybe,
        if (danger) "Gefährlich" else "Vermutlich Spam", modifier, tint = if (danger) Red else Yellow,
    )
}

@Composable
fun VerdictBanner(verdict: Verdict, trust: () -> Unit) {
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
            Text(if (danger) "Achtung, gefährlich" else "Vermutlich Spam", color = color, fontWeight = FontWeight.Bold)
            verdict.reasons.forEach { Text(it, fontSize = 13.sp) }
            if (danger) Text("Links und Bilder sind gesperrt.", fontSize = 13.sp, color = Grey)
            TextButton(trust) { Text("Absender ist in Ordnung", color = color) }
        }
    }
}
