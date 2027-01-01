package de.nico.mail.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.ui.theme.Grey
import kotlinx.coroutines.delay

/** Warum nichts da ist, mit der Möglichkeit, es noch einmal zu versuchen. */
@Composable
fun LoadHint(text: String, retry: (() -> Unit)? = null) =
    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = Grey, fontSize = 14.sp, textAlign = TextAlign.Center)
        if (retry != null) TextButton(retry) { Text("Erneut versuchen") }
    }

/** Erst nach ein paar Sekunden: sagt, dass noch auf den Server gewartet wird. */
@Composable
fun SlowHint() {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(5_000)
        slow = true
    }
    if (slow) LoadHint("Das dauert länger als sonst. Ich warte noch auf den Server.")
}
