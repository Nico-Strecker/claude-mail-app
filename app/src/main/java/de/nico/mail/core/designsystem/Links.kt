package de.nico.mail.core.designsystem

import de.nico.mail.App
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey

private val url = Regex("https?://[^\\s<>\"']+[^\\s<>\"'.,;:)\\]]")

/** [text] mit antippbaren Adressen; [open] bekommt die angetippte. */
fun linked(text: AnnotatedString, open: (String) -> Unit): AnnotatedString = buildAnnotatedString {
    append(text)
    val style = TextLinkStyles(SpanStyle(color = Green, textDecoration = TextDecoration.Underline))
    url.findAll(text.text).forEach { found ->
        addLink(LinkAnnotation.Clickable(found.value, style) { open(found.value) }, found.range.first, found.range.last + 1)
    }
}

/**
 * Liefert eine Funktion, die erst nachfragt, bevor sie eine externe Seite öffnet.
 * Die Adresse steht vollständig da, damit man sieht, wohin es wirklich geht.
 */
@Composable
fun rememberLeave(): (String) -> Unit {
    val context = LocalContext.current
    var target by remember { mutableStateOf<String?>(null) }
    target?.let { address ->
        val host = Uri.parse(address).host.orEmpty()
        AlertDialog(
            onDismissRequest = { target = null },
            title = { Text("Externe Seite öffnen?", fontSize = 18.sp) },
            text = {
                Text("Du verlässt die App und öffnest $host im Browser. Die Seite sieht dann deine IP-Adresse.\n\n${address.take(400)}", color = Grey)
            },
            confirmButton = {
                TextButton({ target = null; runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address))) } }) { Text("Öffnen") }
            },
            dismissButton = { TextButton({ target = null }) { Text("Abbrechen") } },
        )
    }
    return { target = it }
}
