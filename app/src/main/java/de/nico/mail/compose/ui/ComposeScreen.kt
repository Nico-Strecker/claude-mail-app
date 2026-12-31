package de.nico.mail.compose.ui

import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.White
import de.nico.mail.core.designsystem.Red
import de.nico.mail.core.designsystem.Panel
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.Black
import de.nico.mail.core.domain.Links
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.ScrollState
import androidx.compose.material.icons.outlined.Delete
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CircularProgressIndicator
import de.nico.mail.core.domain.Contact
import de.nico.mail.core.domain.Addresses
import de.nico.mail.ai.data.OnDeviceAi
import de.nico.mail.ai.domain.Draft
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.Alignment
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import de.nico.mail.core.domain.Recipients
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
import de.nico.mail.AppModel
import de.nico.mail.Screen
import de.nico.mail.core.designsystem.AccountImage
import de.nico.mail.core.designsystem.ActionButton
import de.nico.mail.core.designsystem.ActionRow
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.Input
import de.nico.mail.core.designsystem.LoadingBar
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.OutFile
import de.nico.mail.core.model.Outgoing
import de.nico.mail.core.storage.MAX_ATTACHMENTS
import de.nico.mail.core.storage.readFile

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
            address, Modifier.fillMaxWidth().clickable { set(Recipients.complete(field, address)) }.padding(start = 64.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
            color = Green, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Eine Zeile des Kopfes: Beschriftung links, Inhalt rechts, darunter eine feine Linie. */
@Composable
private fun HeadRow(label: String, trailing: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(48.dp), color = Grey, fontSize = 14.sp)
        Area(Modifier.weight(1f).padding(vertical = 6.dp)) { content() }
        trailing()
    }
    HorizontalDivider(color = Line)
}

/**
 * Adressfeld: fertige Empfänger als Kapseln (antippen zum Ändern, × entfernt), dahinter die Eingabe.
 * Der Cursor steht nach einem Vorschlag immer am Ende.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddressLine(label: String, value: String, onChange: (String) -> Unit, trailing: @Composable () -> Unit = {}) {
    var editing by remember { mutableStateOf(false) }
    val (done, typing) = Recipients.parts(value, editing)
    var field by remember { mutableStateOf(TextFieldValue(typing, TextRange(typing.length))) }
    val shown = if (field.text == typing) field else TextFieldValue(typing, TextRange(typing.length))
    val focus = LocalFocusManager.current
    HeadRow(label, trailing) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            done.forEachIndexed { i, address ->
                val good = '@' in address && '.' in address.substringAfter('@')
                Row(
                    Modifier.clip(CircleShape).background(Panel).border(1.dp, if (good) Green.copy(alpha = 0.45f) else Red, CircleShape),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        address,
                        Modifier.widthIn(max = 220.dp).clickable { onChange(done.filterIndexed { j, _ -> j != i }.joinToString("") { "$it, " } + address) }
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
                        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        Icons.Outlined.Close, "$address entfernen",
                        Modifier.clickable { onChange(done.filterIndexed { j, _ -> j != i }.joinToString("") { "$it, " } + typing) }.padding(6.dp).size(14.dp),
                        tint = Grey,
                    )
                }
            }
            BasicTextField(
                shown,
                { field = it; if (it.text != typing) onChange(Recipients.type(done, it.text)) },
                Modifier.widthIn(min = 80.dp).weight(1f).padding(vertical = 6.dp).onFocusChanged { editing = it.isFocused },
                singleLine = true, textStyle = TextStyle(color = White, fontSize = 15.sp), cursorBrush = SolidColor(Green),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
            )
        }
    }
}

/** "An wen?": Vorschläge beim Tippen, oder eine ganz neue Adresse. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecipientSheet(model: AppModel, start: String, close: () -> Unit, pick: (String) -> Unit) {
    var search by remember { mutableStateOf(start) }
    val contacts = remember { model.contacts() }
    val hits = remember(search) { Addresses.find(if (search.isBlank()) contacts.filterNot { it.automatic } else contacts, search, 5) }
    val typed = search.trim()
    val valid = '@' in typed && '.' in typed.substringAfter('@') && ' ' !in typed
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Panel) {
        Column(Modifier.fillMaxWidth().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Text("An wen soll die Mail gehen?", Modifier.padding(bottom = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp),
                placeholder = { Text("Name oder neue Adresse") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valid) pick(typed) }),
            )
            hits.forEach { c ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { pick(c.address) }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (c.name.isNotEmpty()) Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.address, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (valid) TextButton({ pick(typed) }) { Text("„$typed“ übernehmen") }
            TextButton(close) { Text("Später eintragen", color = Grey) }
        }
    }
}

@Composable
private fun Suggestion(label: String, click: () -> Unit) = Text(
    label,
    Modifier.clip(CircleShape).border(1.dp, Green.copy(alpha = 0.4f), CircleShape).clickable(onClick = click).padding(horizontal = 14.dp, vertical = 7.dp),
    color = Green, fontSize = 13.sp,
)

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
    var cc by rememberSaveable { mutableStateOf(start.cc) }
    var bcc by rememberSaveable { mutableStateOf("") }
    var more by rememberSaveable { mutableStateOf(start.cc.isNotBlank()) }
    var subject by rememberSaveable { mutableStateOf(start.subject) }
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val footer = model.settings.footer.trim()
        val signature = if (footer.isEmpty()) "" else "\n\n-- \n$footer"
        val index = start.text.indexOf("\n\n\n---")
        val initial = if (start.full) start.text else if (index >= 0) start.text.substring(0, index) + signature + start.text.substring(index)
        else start.text.ifEmpty { signature }
        mutableStateOf(TextFieldValue(initial))
    }
    var files by remember { mutableStateOf(listOf<OutFile>()) }
    var menu by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<Uri?>(null) }
    val draftId = rememberSaveable { start.draft.ifEmpty { java.util.UUID.randomUUID().toString() } }
    val initial = rememberSaveable { text.text }
    // Gesendet oder verworfen: dann nichts mehr sichern
    var done by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var overflow by remember { mutableStateOf(false) }
    // Geöffnet ist das Fragefenster nur, wenn etwas fehlt oder man es selbst aufruft
    var wish by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var drafted by rememberSaveable { mutableStateOf(false) }
    var assisting by remember { mutableStateOf("") }
    var generated by rememberSaveable { mutableStateOf("") }
    var others by remember { mutableStateOf(listOf<Contact>()) }
    // Weiß die KI den Empfänger nicht sicher, fragt sie nach
    var whom by rememberSaveable { mutableStateOf<String?>(null) }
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
    val changed = to != start.to || files.isNotEmpty() || subject != start.subject || text.text != initial
    /** Lohnt sich ein Entwurf? Eine von der KI geschriebene Mail immer. */
    fun keep() {
        if (done || !(changed || start.wish != null && text.text.isNotBlank())) return
        model.keepDraft(from, outgoing(), draftId, start.replaces)
        model.assistant.update(start.draft) { it.copy(to = to.trim().trimEnd(','), cc = cc, bcc = bcc, subject = subject, edited = text.text) }
    }
    // Wer die Mail verlässt, ob mit Zurück, zu einer anderen Seite oder aus der App, findet sie in Entwürfe
    val save by rememberUpdatedState(::keep)
    DisposableEffect(Unit) { onDispose { save() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { save() }

    /** Neuen Text einsetzen: ersetzt den vorigen Vorschlag, Signatur und Zitat bleiben stehen. */
    fun insert(title: String, body: String) {
        subject = title
        val now = text.text
        text = TextFieldValue(
            if (generated.isNotEmpty() && generated in now) now.replace(generated, body)
            else now.trimStart('\n').let { if (it.isEmpty()) body else "$body\n\n$it" }
        )
        generated = body
    }

    // Von der KI geschrieben: andere Empfänger anbieten, und nachfragen, wenn keiner sicher ist
    val request = start.wish.orEmpty()
    LaunchedEffect(Unit) {
        if (start.wish == null || drafted) return@LaunchedEffect
        drafted = true
        generated = if (start.full) "" else start.text.substringBefore("\n\n\n---")
        if (start.who.isNotEmpty()) others = Addresses.find(model.contacts(), start.who, 3)
        if (to.isBlank()) whom = start.who
    }

    Column(Modifier.fillMaxSize()) {
        Header("Neue Mail", { model.back() }) {
            Area {
                IconButton({ overflow = true }) { Icon(Icons.Outlined.MoreVert, "Mehr") }
                DropdownMenu(overflow, { overflow = false }) {
                    DropdownMenuItem(
                        { Text("Als Entwurf speichern") }, { overflow = false; model.keepDraft(from, outgoing(), draftId, start.replaces); done = true; model.back() },
                        leadingIcon = { Icon(Icons.Outlined.Save, null) }, enabled = !model.busy,
                    )
                    DropdownMenuItem(
                        { Text("Verwerfen") }, { overflow = false; done = true; model.dropDraft(from, draftId); model.back() },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null) }, enabled = !model.busy,
                    )
                }
            }
            val ready = (to + cc + bcc).contains('@') && !model.busy
            Row(
                Modifier.padding(end = 10.dp).clip(CircleShape).background(if (ready) Green else Panel)
                    .clickable(enabled = ready) { model.send(from, outgoing(), draftId, start.replaces) { done = true; model.assistant.update(start.draft) { it.copy(sent = true) } } }.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, null, Modifier.padding(end = 6.dp).size(18.dp), tint = if (ready) Black else Grey)
                Text("Senden", color = if (ready) Black else Grey, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        if (model.busy) LoadingBar()
        HorizontalDivider(color = Line)
        Column(Modifier.weight(1f)) {
            // Beim Schreiben klappt der Kopf zu einer Zeile zusammen
            AnimatedVisibility(!focused, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    HeadRow("Von") {
                        Area {
                            Row(Modifier.clip(CircleShape).clickable { menu = true }.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                AccountImage(model, from, 24)
                                Text(from, Modifier.padding(start = 8.dp).weight(1f, fill = false), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Outlined.ExpandMore, "Konto wählen", Modifier.size(18.dp), tint = Green)
                            }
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
                    }
                    AddressLine("An", to, { to = it }) {
                        if (!more) TextButton({ more = true }) { Text("Cc/Bcc", color = Grey, fontSize = 13.sp) }
                    }
                    Suggestions(model, to) { to = it }
                    if (more) {
                        AddressLine("Cc", cc, { cc = it })
                        Suggestions(model, cc) { cc = it }
                        AddressLine("Bcc", bcc, { bcc = it })
                        Suggestions(model, bcc) { bcc = it }
                    }
                    BasicTextField(
                        subject, { subject = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), singleLine = true,
                        textStyle = TextStyle(color = White, fontSize = 17.sp, fontWeight = FontWeight.Bold), cursorBrush = SolidColor(Green),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        decorationBox = { inner -> Area { if (subject.isEmpty()) Text("Betreff", color = Grey, fontSize = 17.sp); inner() } },
                    )
                    HorizontalDivider(color = Line)
                }
            }
            AnimatedVisibility(focused) {
                Column {
                    Text(
                        "An: ${to.trim().trimEnd(',').ifBlank { "–" }}  ·  ${subject.ifBlank { "kein Betreff" }}  ▾",
                        Modifier.fillMaxWidth().clickable { focus.clearFocus() }.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = Grey, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    HorizontalDivider(color = Line)
                }
            }
            Body(text, { text = it }, Modifier.fillMaxWidth().weight(1f)) { writing = it }
            if (files.isNotEmpty()) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                files.forEach { f ->
                    Row(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(Panel).border(1.dp, Green.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .padding(start = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (f.type.startsWith("image/")) Icons.Outlined.Image else Icons.Outlined.AttachFile, null, Modifier.size(18.dp), tint = Green)
                        Text(
                            "${Links.shortName(f.name)} · ${Formatter.formatShortFileSize(context, f.bytes.size.toLong())}",
                            Modifier.padding(start = 6.dp), fontSize = 13.sp, maxLines = 1,
                        )
                        IconButton({ files = files - f; text = TextFieldValue(text.text.replace("[Bild: ${f.name}]", "")) }) {
                            Icon(Icons.Outlined.Close, "Entfernen", Modifier.size(16.dp), tint = Grey)
                        }
                    }
                }
            }
        }
        // Vorschläge zum Antippen: andere Empfänger und andere Fassungen
        if (start.wish != null || generated.isNotEmpty()) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (assisting.isNotEmpty()) {
                CircularProgressIndicator(Modifier.size(16.dp), color = Green, strokeWidth = 2.dp)
                Text(assisting, color = Grey, fontSize = 13.sp)
            } else {
                others.filterNot { it.address in to }.forEach { c -> Suggestion("An: ${c.name.ifEmpty { c.address }}") { to = "${c.address}, " } }
                if (generated.isNotEmpty() && model.assistant.state == OnDeviceAi.State.READY) Draft.styles.forEach { style ->
                    Suggestion(style) {
                        assisting = "$style …"
                        scope.launch {
                            val next = model.assistant.ask(Draft.rewritePrompt(style, subject, generated))?.let(Draft::read)
                            if (next != null) insert(next.subject, next.body) else model.notice = "Das Modell hat keinen brauchbaren Vorschlag geliefert"
                            assisting = ""
                        }
                    }
                }
                Suggestion("Neu schreiben") { focus.clearFocus(); wish = request }
            }
        }
        // Liegt immer direkt über der Tastatur
        HorizontalDivider(color = Line)
        Area(Modifier.padding(vertical = 8.dp)) {
            ActionRow {
                ActionButton(Icons.Outlined.AttachFile, "Anhang") { pickFile.launch("*/*") }
                ActionButton(Icons.Outlined.Image, "Bild") { pickImage.launch("image/*") }
                ActionButton(Icons.Outlined.AutoAwesome, "Vorschreiben") { focus.clearFocus(); wish = "" }
            }
        }
    }

    whom?.let { who ->
        RecipientSheet(model, who, { whom = null }) { address -> to = "$address, "; whom = null }
    }

    wish?.let { asked ->
        DraftSheet(model, asked, to, { wish = null }) { who, title, body ->
            wish = null
            insert(title, body)
            if (to.isBlank()) {
                val matches = if (who.isEmpty()) emptyList() else Addresses.find(model.contacts(), who, 3)
                others = matches
                if (matches.size == 1) to = "${matches[0].address}, " else whom = who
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
}

/** Der Nachrichtentext. Die Zeile mit dem Cursor bleibt sichtbar, auch wenn die Tastatur den Platz verkleinert. */
@Composable
private fun Body(value: TextFieldValue, change: (TextFieldValue) -> Unit, modifier: Modifier, focus: (Boolean) -> Unit) =
    BoxWithConstraints(modifier) {
        val scroll = rememberScrollState()
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
        var focused by remember { mutableStateOf(false) }
        val height = constraints.maxHeight
        val inset = with(LocalDensity.current) { 12.dp.roundToPx() }
        LaunchedEffect(height, value.selection, layout, focused) {
            val drawn = layout ?: return@LaunchedEffect
            if (!focused) return@LaunchedEffect
            val cursor = drawn.getCursorRect(value.selection.end.coerceIn(0, drawn.layoutInput.text.length))
            // Kurz warten: der neue Scrollbereich steht erst nach dem Zeichnen fest
            withFrameNanos {}
            val top = cursor.top.toInt()
            val bottom = cursor.bottom.toInt() + 2 * inset
            // Sofort springen: die Tastatur ändert die Höhe in jedem Bild, eine eigene Animation
            // würde jedes Mal neu anlaufen und hinterherhinken
            if (bottom > scroll.value + height) scroll.scrollTo(bottom - height)
            else if (top < scroll.value) scroll.scrollTo(top)
        }
        BasicTextField(
            value, change,
            Modifier.fillMaxWidth().scrollbar(scroll).verticalScroll(scroll).heightIn(min = maxHeight)
                .onFocusChanged { focused = it.isFocused; focus(it.isFocused) },
            textStyle = TextStyle(color = White, fontSize = 16.sp, lineHeight = 23.sp), cursorBrush = SolidColor(Green),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            onTextLayout = { layout = it },
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (value.text.isEmpty()) Text("Nachricht", color = Grey, fontSize = 16.sp)
                    inner()
                }
            },
        )
    }

/** Schmaler Balken am Rand, nur wenn oben oder unten noch Text liegt. */
private fun Modifier.scrollbar(scroll: ScrollState) = drawWithContent {
    drawContent()
    val hidden = scroll.maxValue
    if (hidden <= 0 || hidden == Int.MAX_VALUE) return@drawWithContent
    val bar = (size.height * size.height / (size.height + hidden)).coerceAtLeast(32.dp.toPx())
    val top = (size.height - bar) * scroll.value / hidden
    drawRoundRect(
        Green.copy(alpha = 0.55f), Offset(size.width - 6.dp.toPx(), top), Size(3.dp.toPx(), bar), CornerRadius(2.dp.toPx()),
    )
}
