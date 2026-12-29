package de.nico.mail.ui.mail

import androidx.compose.foundation.text.KeyboardOptions
import de.nico.mail.ui.Green
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import de.nico.mail.email.domain.Recipients
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box as Area
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.OutFile
import de.nico.mail.email.domain.Outgoing
import de.nico.mail.email.infrastructure.MAX_ATTACHMENTS
import de.nico.mail.email.infrastructure.readFile
import de.nico.mail.ui.AppModel
import de.nico.mail.ui.Grey
import de.nico.mail.ui.Screen
import de.nico.mail.ui.components.AccountImage
import de.nico.mail.ui.components.ActionButton
import de.nico.mail.ui.components.ActionRow
import de.nico.mail.ui.components.Header
import de.nico.mail.ui.components.Input
import de.nico.mail.ui.components.LoadingBar

private fun TextFieldValue.insert(before: String, after: String = ""): TextFieldValue {
    val start = selection.min
    val end = selection.max
    val result = text.substring(0, start) + before + text.substring(start, end) + after + text.substring(end)
    return TextFieldValue(result, TextRange(end + before.length))
}

/** Passende Adressen unter dem Feld; die oft und zuletzt genutzten zuerst. */
@Composable
private fun Suggestions(model: AppModel, field: String, set: (String) -> Unit) {
    val matches = remember(field) { model.suggestRecipients(field) }
    // Ist die Adresse schon vollständig getippt, braucht es keinen Vorschlag mehr
    matches.filterNot { it.equals(Recipients.typing(field), true) }.forEach { address ->
        Text(
            address, Modifier.fillMaxWidth().clip(CircleShape).clickable { set(Recipients.complete(field, address)) }.padding(horizontal = 14.dp, vertical = 8.dp),
            color = Green, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Adressfeld: setzt ein Vorschlag den Text, steht der Cursor danach am Ende. */
@Composable
private fun AddressInput(label: String, value: String, onChange: (String) -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (field.text == value) field else TextFieldValue(value, TextRange(value.length))
    OutlinedTextField(
        shown, { field = it; if (it.text != value) onChange(it.text) }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
    )
}

@Composable
fun ComposeScreen(model: AppModel, start: Screen.Compose) {
    val context = LocalContext.current
    val accounts = model.accounts
    if (accounts.isEmpty()) return
    var from by rememberSaveable {
        mutableStateOf(
            start.from.takeIf { f -> accounts.any { it.email == f } }
                ?: model.settings.defaultFrom.takeIf { f -> accounts.any { it.email == f } }
                ?: model.account ?: accounts.first().email,
        )
    }
    var to by rememberSaveable { mutableStateOf(start.to) }
    var cc by rememberSaveable { mutableStateOf("") }
    var bcc by rememberSaveable { mutableStateOf("") }
    var more by rememberSaveable { mutableStateOf(false) }
    var subject by rememberSaveable { mutableStateOf(start.subject) }
    var text by remember {
        val footer = model.settings.footer.trim()
        val signature = if (footer.isEmpty()) "" else "\n\n-- \n$footer"
        val index = start.text.indexOf("\n\n\n---")
        val initial = if (index >= 0) start.text.substring(0, index) + signature + start.text.substring(index)
        else start.text.ifEmpty { signature }
        mutableStateOf(TextFieldValue(initial))
    }
    var files by remember { mutableStateOf(listOf<OutFile>()) }
    var menu by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<Uri?>(null) }
    var leave by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    // Nur solange die Tastatur offen ist
    val focused = writing && WindowInsets.ime.getBottom(LocalDensity.current) > 0

    fun add(uri: Uri, inline: Boolean) {
        runCatching {
            var file = readFile(context, uri, inline)
            if (files.any { it.name == file.name }) file = OutFile("${files.size}_${file.name}", file.type, file.bytes, inline)
            require(files.sumOf { it.bytes.size.toLong() } + file.bytes.size <= MAX_ATTACHMENTS) { "Anhänge zusammen größer als 20 MB" }
            files = files + file
            if (inline) text = text.insert("\n[Bild: ${file.name}]\n")
        }.onFailure { model.fail(it.message) }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { list -> list.forEach { add(it, false) } }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { image = it }

    fun outgoing() = Outgoing(
        to.trim().trimEnd(','), cc.trim().trimEnd(','), bcc.trim().trimEnd(','), subject, text.text,
        // Bilder, deren Marke gelöscht wurde, gehen als Anhang mit
        files.map { if (it.inline && "[Bild: ${it.name}]" !in text.text) OutFile(it.name, it.type, it.bytes, false) else it },
    )
    val changed = to != start.to || files.isNotEmpty() || subject != start.subject

    Column(Modifier.fillMaxSize()) {
        Header("Neue Mail", { if (changed) leave = true else model.back() }) {
            if (focused) {
                IconButton({ pickFile.launch("*/*") }) { Icon(Icons.Outlined.AttachFile, "Anhang") }
                IconButton({ pickImage.launch("image/*") }) { Icon(Icons.Outlined.Image, "Bild") }
            }
            IconButton({ model.saveDraft(from, outgoing()) }, enabled = !model.busy) { Icon(Icons.Outlined.Save, "Als Entwurf speichern") }
            OutlinedButton(
                { model.send(from, outgoing()) }, Modifier.padding(end = 8.dp),
                enabled = (to + cc + bcc).contains('@') && !model.busy,
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, null, Modifier.padding(end = 6.dp))
                Text("Senden")
            }
        }
        if (model.busy) LoadingBar()
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            AnimatedVisibility(!focused, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    Area {
                        OutlinedButton({ menu = true }, Modifier.fillMaxWidth()) { Text("Von: $from ▾", maxLines = 1) }
                        DropdownMenu(menu, { menu = false }) {
                            accounts.forEach { a ->
                                DropdownMenuItem(
                                    { Text(a.email) }, { from = a.email; menu = false },
                                leadingIcon = { AccountImage(model, a.email, 28) },
                                    trailingIcon = {
                                        TextButton({ model.saveSettings(model.settings.copy(defaultFrom = a.email)) }) {
                                            Text(if (model.settings.defaultFrom == a.email) "★ Standard" else "☆")
                                        }
                                    },
                                )
                            }
                        }
                    }
                    AddressInput("An", to) { to = it }
                    Suggestions(model, to) { to = it }
                    if (more) {
                        AddressInput("Cc", cc) { cc = it }
                        Suggestions(model, cc) { cc = it }
                        AddressInput("Bcc", bcc) { bcc = it }
                        Suggestions(model, bcc) { bcc = it }
                    } else TextButton({ more = true }) { Text("Cc / Bcc") }
                    Input("Betreff", subject) { subject = it }
                }
            }
            AnimatedVisibility(focused) {
                Text(
                    "An: ${to.ifBlank { "–" }}  ·  ${subject.ifBlank { "kein Betreff" }}  ▾",
                    Modifier.fillMaxWidth().clickable { focus.clearFocus() }.padding(vertical = 4.dp),
                    color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth().weight(1f).onFocusChanged { writing = it.isFocused },
                label = { Text("Nachricht") }, shape = RoundedCornerShape(16.dp),
            )
            files.forEach { f ->
                OutlinedButton({ files = files - f; text = TextFieldValue(text.text.replace("[Bild: ${f.name}]", "")) }) {
                    Text("${f.name} · ${Formatter.formatShortFileSize(context, f.bytes.size.toLong())}", maxLines = 1)
                    Icon(Icons.Outlined.Close, "Entfernen", Modifier.padding(start = 8.dp))
                }
            }
        }
        if (!focused) Area(Modifier.padding(vertical = 8.dp)) {
            ActionRow {
                ActionButton(Icons.Outlined.AttachFile, "Anhang") { pickFile.launch("*/*") }
                ActionButton(Icons.Outlined.Image, "Bild") { pickImage.launch("image/*") }
            }
        }
    }

    image?.let { uri ->
        AlertDialog(
            onDismissRequest = { image = null },
            title = { Text("Bild einfügen") },
            confirmButton = { TextButton({ add(uri, true); image = null }) { Text("Am Cursor einfügen") } },
            dismissButton = { TextButton({ add(uri, false); image = null }) { Text("Als Anhang") } },
        )
    }
    if (leave) {
        AlertDialog(
            onDismissRequest = { leave = false },
            title = { Text("Entwurf behalten?") },
            confirmButton = { TextButton({ leave = false; model.saveDraft(from, outgoing()) }) { Text("Speichern") } },
            dismissButton = { TextButton({ leave = false; model.back() }) { Text("Verwerfen") } },
        )
    }
}
