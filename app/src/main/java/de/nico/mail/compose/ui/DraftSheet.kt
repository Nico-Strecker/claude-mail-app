package de.nico.mail.compose.ui

import de.nico.mail.core.model.Mail
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.ai.domain.Draft
import de.nico.mail.ai.domain.Tools
import de.nico.mail.ai.data.OnDeviceAi
import de.nico.mail.AppModel
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.ai.ui.Beta
import kotlinx.coroutines.launch

/** Mail vorschreiben: sagen, was rein soll; die KI schreibt und fragt nur nach, wenn etwas fehlt. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftSheet(model: AppModel, start: String, to: String, close: () -> Unit, use: (who: String, subject: String, body: String) -> Unit) {
    val scope = rememberCoroutineScope()
    val stored = remember { model.answers }
    var wish by remember { mutableStateOf(start) }
    var name by remember { mutableStateOf(stored["name"].orEmpty()) }
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    var own by remember { mutableStateOf(model.templates) }

    fun write() {
        if (question.isNotEmpty() && answer.isNotBlank()) {
            wish = "$wish (Rückfrage: $question Antwort: $answer)"
            question = ""
            answer = ""
        }
        model.answers = stored + ("name" to name.trim())
        val recipient = to.trim().trimEnd(',')
        val task = if (recipient.isEmpty()) wish else "$wish (Empfänger: $recipient)"
        busy = true
        problem = ""
        scope.launch {
            when (val mail = model.assistant.ask(Tools.mailPrompt(task, name.trim()))?.let(Tools::written)) {
                is Tools.Written.Mail -> use(mail.who.takeIf { it.isNotBlank() && wish.contains(it, true) }.orEmpty(), mail.subject, mail.body)
                is Tools.Written.Question -> question = mail.text
                null -> problem = "Die KI hat keinen brauchbaren Text geliefert. Beschreibe genauer, was drin stehen soll."
            }
            busy = false
        }
    }

    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Panel) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(20.dp), tint = Green)
                Text("Was soll in der Mail stehen?", Modifier.padding(horizontal = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Beta()
            }
            if (own.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                own.forEach { t ->
                    Row(
                        Modifier.clip(CircleShape).border(1.dp, Line, CircleShape).clickable { wish = t.wish }.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(t.name, color = Green, fontSize = 13.sp)
                        Icon(
                            Icons.Outlined.Close, "Vorlage löschen",
                            Modifier.padding(start = 6.dp).size(16.dp).clickable { own = own - t; model.templates = own }, tint = Grey,
                        )
                    }
                }
            }
            Field(wish, "z. B. Sag ab für Montag, ich bin krank") { wish = it }
            if (question.isNotEmpty()) {
                Text(question, color = Green, fontWeight = FontWeight.Bold)
                Field(answer, "Deine Antwort") { answer = it }
            }
            if (stored["name"].isNullOrBlank()) Field(name, "Dein Name für die Unterschrift (freiwillig)") { name = it }
            if (problem.isNotEmpty()) Text(problem, color = Grey, fontSize = 13.sp)
            val ready = model.assistant.state == OnDeviceAi.State.READY
            if (!ready) Text("Die KI ist auf diesem Handy nicht bereit. Du lädst sie im KI-Überblick.", color = Grey, fontSize = 13.sp)
            Button({ write() }, Modifier.fillMaxWidth(), enabled = ready && !busy && wish.isNotBlank(), shape = CircleShape) {
                if (busy) CircularProgressIndicator(Modifier.padding(end = 8.dp).size(16.dp), strokeWidth = 2.dp)
                Text(if (busy) "Schreibe …" else "Schreiben lassen")
            }
            if (wish.isNotBlank() && own.none { it.wish == wish }) TextButton({
                own = Draft.keep(own, Draft.Own(wish.trim().take(24), wish))
                model.templates = own
            }) { Text("Als Vorlage merken", color = Grey) }
        }
    }
}

@Composable
private fun Field(value: String, hint: String, change: (String) -> Unit) = OutlinedTextField(
    value, change, Modifier.fillMaxWidth(), placeholder = { Text(hint) }, shape = RoundedCornerShape(14.dp),
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
)
