package de.nico.mail.settings.ui

import de.nico.mail.core.domain.Links
import de.nico.mail.core.model.AccountLook
import de.nico.mail.core.data.AccountImages
import de.nico.mail.core.domain.formatSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.NotificationsOff
import de.nico.mail.folders.domain.AutoRead
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import de.nico.mail.core.model.SelectionAction
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as Settings_
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.text.DateFormat
import java.util.Date
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Folder as FolderIcon
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.nico.mail.App
import de.nico.mail.AppModel
import de.nico.mail.NewMailWorker
import de.nico.mail.Screen
import de.nico.mail.core.data.Logos
import de.nico.mail.core.designsystem.AccountImage
import de.nico.mail.core.designsystem.Green
import de.nico.mail.core.designsystem.GreenDark
import de.nico.mail.core.designsystem.Grey
import de.nico.mail.core.designsystem.Header
import de.nico.mail.core.designsystem.Line
import de.nico.mail.core.designsystem.MailSwitch
import de.nico.mail.core.designsystem.Red
import de.nico.mail.core.designsystem.panel
import de.nico.mail.core.designsystem.rememberContactPhotos
import de.nico.mail.core.domain.Spam
import de.nico.mail.inbox.domain.Ticker
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Settings
import de.nico.mail.core.model.SwipeAction
import de.nico.mail.core.storage.Store
import de.nico.mail.core.model.notifyMode
import androidx.compose.material.icons.outlined.SystemUpdate
import de.nico.mail.core.model.NotifyMode
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import de.nico.mail.core.designsystem.LoadingBar

/** Unterseiten der Einstellungen. */
enum class SettingsPage(val title: String) {
    FOLDERS("Virtuelle Ordner"), BLOCKED("Blockierte Absender"), LOOK("Aussehen"), MAIL("Mail-Ansicht"),
    SWIPE("Wischen"), TICKER("Ordner-Ticker"), PRIVACY("Privatsphäre"), SIGNATURE("Signatur"), SYNC("Sync über Datei"), AUTOREAD("Automatisch gelesen"), LICENSES("Verwendete Bibliotheken"), OFFLINE("Offline")
}

/** Eine Gruppe zusammengehöriger Zeilen mit Überschrift. */
/** Zeigt, woran Benachrichtigungen scheitern können: Erlaubnis, Akku-Sparen und ob geprüft wurde. */
@Composable
private fun NotificationStatus() {
    val context = LocalContext.current
    // Nach einem Ausflug in die Systemeinstellungen neu lesen
    var visit by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        visit++
        onPauseOrDispose {}
    }
    val allowed = remember(visit) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    val unrestricted = remember(visit) {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }
    val checked = remember(visit) {
        val store = Store(context)
        val at = store.lastCheck
        val failed = store.lastCheckFailed
        if (at == 0L) "Noch nie"
        else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(at)) +
            (if (store.lastCheckInfo.isNotEmpty()) " · ${store.lastCheckInfo}" else "") +
            if (failed > 0) " · $failed Konto(en) nicht erreichbar" else ""
    }
    Divider()
    if (!allowed) {
        Entry(null, "Android blockiert die Benachrichtigungen", "Tippen und dort erlauben", {
            context.startActivity(
                Intent(Settings_.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings_.EXTRA_APP_PACKAGE, context.packageName),
            )
        })
    } else {
        Entry(null, "Testbenachrichtigung senden", null, { NewMailWorker.test(context) })
    }
    Divider()
    if (!unrestricted) {
        Entry(null, "Akku-Sparen kann die Prüfung verhindern", "Tippen, dann Akku → Nicht eingeschränkt", {
            context.startActivity(Intent(Settings_.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        })
        Divider()
    }
    Entry(null, "Letzte Prüfung im Hintergrund", checked)
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    if (title.isNotEmpty()) Text(title, Modifier.padding(start = 6.dp, top = 18.dp, bottom = 6.dp), color = Grey, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    else Spacer(Modifier.height(10.dp))
    Column(Modifier.fillMaxWidth().panel(18), content = content)
}

/** Offline lesen: erst der Zeitraum, darunter die Mindestmenge, unten was wirklich auf dem Handy liegt. */
@Composable
private fun Offline(model: AppModel, s: Settings, save: (Settings) -> Unit) {
    // Laufend neu zählen, solange im Hintergrund geladen wird
    var usage by remember { mutableStateOf(model.offlineUsage()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(400)
            usage = withContext(Dispatchers.IO) { model.offlineUsage() }
        }
    }
    val (count, bytes) = usage
    // Aus dem Gespeicherten geschätzt, anfangs ein üblicher Wert
    val each = if (count >= 10) bytes / count else 60_000L
    val plan = remember(model.mails, s.offlineDays, s.offlineMin, s.rules) { model.offlinePlan() }
    fun size(mails: Int) = "≈ ${formatSize(mails * each)}"

    Text(
        "Damit du Mails auch ohne Netz lesen kannst, legt die App ihren Text verschlüsselt auf dem Handy ab. Anhänge werden nicht gespeichert.",
        Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp), color = Grey, fontSize = 13.sp, lineHeight = 18.sp,
    )
    Group("1 · ZEITRAUM") {
        Choice("Alles aus den letzten", listOf(0, 3, 7, 14, 30), s.offlineDays, {
            if (it == 0) "Aus" else "$it Tagen · ${size(model.offlineDays(it))}"
        }) { save(s.copy(offlineDays = it)) }
        if (s.offlineDays > 0) Text(
            "Die letzten ${s.offlineDays} Tage sind gerade ${plan.days} Mails und belegen ${size(plan.days)}." +
                if (plan.days >= AppModel.OFFLINE_MAX) " Mehr als ${AppModel.OFFLINE_MAX} werden je Zeitraum nicht geladen." else "",
            Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), color = Green, fontSize = 13.sp, lineHeight = 18.sp,
        )
    }
    Group("2 · MINDESTENS") {
        Choice("Neueste relevante Mails", listOf(0, 50, 100, 250), s.offlineMin, { if (it == 0) "Keine" else "$it · ${size(it)}" }) {
            save(s.copy(offlineMin = it))
        }
        Text(
            "Gilt auch dann, wenn im Zeitraum oben weniger angekommen ist. Doppelte zählen nur einmal.",
            Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), color = Grey, fontSize = 12.sp, lineHeight = 16.sp,
        )
    }
    Group("GERADE AUF DEM HANDY") {
        Entry(Icons.Outlined.Storage, "$count Mailtexte · ${formatSize(bytes)}", "Vorgesehen sind ${plan.total} Mails, ${size(plan.total)}")
        if (model.offlineLeft > 0) {
            Text("Lädt noch ${model.offlineLeft} …", Modifier.padding(start = 62.dp), color = Green, fontSize = 12.sp)
            LoadingBar(Modifier.padding(bottom = 10.dp))
        }
    }
    Text("Die Größen sind Schätzungen.", Modifier.padding(8.dp), color = Grey, fontSize = 12.sp)
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(start = 62.dp), color = Line)

@Composable
private fun Entry(
    icon: ImageVector?, title: String, summary: String? = null, onClick: (() -> Unit)? = null,
    end: @Composable () -> Unit = { if (onClick != null) Text("›", color = Grey, fontSize = 22.sp) },
) = Row(
    Modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
        .heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) Box(Modifier.padding(end = 12.dp).size(36.dp).clip(RoundedCornerShape(11.dp)).background(GreenDark), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(19.dp), tint = Green)
    }
    Column(Modifier.weight(1f).padding(end = 10.dp)) {
        Text(title, fontSize = 15.sp)
        if (summary != null) Text(summary, color = Grey, fontSize = 12.sp, lineHeight = 16.sp)
    }
    end()
}

@Composable
private fun Toggle(title: String, summary: String, on: Boolean, icon: ImageVector? = null, set: (Boolean) -> Unit) =
    Entry(icon, title, summary, { set(!on) }) { MailSwitch(on, set) }

/** Auswahl als Chips, die umbrechen statt seitlich zu verschwinden. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(title: String, options: List<T>, selected: T, label: (T) -> String, pick: (T) -> Unit) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(title, fontSize = 15.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { FilterChip(it == selected, { pick(it) }, { Text(label(it)) }, shape = CircleShape) }
        }
    }

@Composable
private fun Page(title: String, model: AppModel, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize()) {
        Header(title, { model.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp).padding(bottom = 24.dp), content = content)
    }

@Composable
fun SettingsScreen(model: AppModel) {
    val s = model.settings
    var account by remember { mutableStateOf<Account?>(null) }
    var target by rememberSaveable { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.setAccountImage(target, uri)
    }
    fun open(page: SettingsPage) = model.go(Screen.SettingsDetail(page))

    Page("Einstellungen", model) {
        Group("KONTEN") {
            model.accounts.forEach { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { account = a }.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountImage(a.email, 36)
                    Text(a.email, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("›", color = Grey, fontSize = 22.sp)
                }
                Divider()
            }
            Entry(Icons.Outlined.Add, "Konto hinzufügen", onClick = { model.go(Screen.Setup) }, end = {})
        }
        Group("SORTIEREN") {
            Entry(Icons.Outlined.FolderIcon, "Virtuelle Ordner", count(model.folders.size), { open(SettingsPage.FOLDERS) })
            Divider()
            Entry(Icons.Outlined.AutoAwesome, "Regeln", count(s.rules.size), { model.go(Screen.Rules) })
            Divider()
            Entry(Icons.Outlined.VerifiedUser, "Vertraute Absender", count(s.trusted.size), { model.go(Screen.Trusted) })
            Divider()
            Entry(Icons.Outlined.Block, "Blockierte Absender", count(s.blocked.size), { open(SettingsPage.BLOCKED) })
        }
        Group("BEDIENUNG") {
            Entry(Icons.Outlined.Palette, "Aussehen", "Dunkle Mails, Kontaktfotos, Punkt", { open(SettingsPage.LOOK) })
            Divider()
            Entry(Icons.Outlined.Mail, "Mail-Ansicht", "Knöpfe und Betreff", { open(SettingsPage.MAIL) })
            Divider()
            Entry(Icons.Outlined.Swipe, "Wischen", "Rechts: ${s.swipeRight.label} · Links: ${s.swipeLeft.label}", { open(SettingsPage.SWIPE) })
            Divider()
            Entry(Icons.Outlined.ViewDay, "Ordner-Ticker", "„Neu“ gilt ${days(s.days)}", { open(SettingsPage.TICKER) })
        }
        Group("SONSTIGES") {
            Toggle("Benachrichtigungen", "Relevante Mails: etwa alle 2,5 Min.", s.notifications, Icons.Outlined.Notifications) {
                model.saveSettings(s.copy(notifications = it))
            }
            if (s.notifications) {
                Toggle("Sofort benachrichtigen", "Hält eine Verbindung offen: etwas mehr Akku und eine stille Dauer-Mitteilung", s.push) {
                    model.saveSettings(s.copy(push = it))
                }
                AutoRead.categories.sortedBy { it.first.isNotEmpty() }.forEach { (key, name) ->
                    Choice(name, NotifyMode.entries, s.notifyMode(key), { it.label }) { model.saveSettings(s.copy(notifyBy = s.notifyBy + (key to it))) }
                }
                Text(
                    "Gesammelt heißt: höchstens alle 10 Minuten, als aufklappbare Gruppe. Verdächtige Mails werden nie gemeldet.",
                    Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp), color = Grey, fontSize = 12.sp, lineHeight = 16.sp,
                )
                Divider()
                Entry(Icons.Outlined.NotificationsOff, "Nicht benachrichtigen", "Als Regel: Absender oder Wörter wählen, Aktion „Nicht benachrichtigen“", { model.go(Screen.Rules) })
                NotificationStatus()
            }
            Divider()
            Entry(Icons.Outlined.DoneAll, "Automatisch gelesen", if (s.autoRead.isEmpty()) "Aus" else s.autoRead.entries.joinToString { (k, v) -> "${k.ifEmpty { "Relevant" }} nach $v Tagen" }, { open(SettingsPage.AUTOREAD) })
            Divider()
            Entry(
                Icons.Outlined.CloudOff, "Offline",
                listOfNotNull(
                    if (s.offlineDays > 0) "${s.offlineDays} Tage" else null,
                    if (s.offlineMin > 0) "mindestens ${s.offlineMin} Mails" else null,
                ).joinToString(", ").ifEmpty { "Aus" },
                { open(SettingsPage.OFFLINE) },
            )
            Divider()
            Entry(Icons.Outlined.Draw, "Signatur", s.footer.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() } ?: "Keine", { open(SettingsPage.SIGNATURE) })
            Divider()
            Entry(Icons.Outlined.Lock, "Privatsphäre", "Spam-Prüfung und Absender-Logos", { open(SettingsPage.PRIVACY) })
            Divider()
            Entry(Icons.Outlined.Sync, "Sync über Datei", if (model.syncEnabled) "An" else "Aus", { open(SettingsPage.SYNC) })
            Divider()
            Entry(Icons.Outlined.Info, "Verwendete Bibliotheken", "Lizenzen und Quellen", { open(SettingsPage.LICENSES) })
        }
        Group("APP") {
            val update = model.update
            Entry(
                Icons.Outlined.SystemUpdate, if (update.release == null) "Nach Update suchen" else "Update installieren", update.text,
                { if (update.release == null) model.checkUpdate() else model.installUpdate() },
            )
            if (update.busy) LoadingBar(Modifier.padding(bottom = 8.dp))
        }
        VersionFooter()
    }

    account?.let { a ->
        var remove by remember(a.email) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { account = null },
            title = { Text(if (remove) "Konto entfernen?" else a.email, fontSize = 18.sp) },
            text = {
                if (remove) Text("${a.email} wird aus der App entfernt. Auf dem Server bleibt alles erhalten.")
                else Column {
                    TextButton({ target = a.email; account = null; pick.launch("image/*") }) { Text("Eigenes Bild wählen") }
                    val context = LocalContext.current
                    val own = remember(a.email, model.iconVersion) { AccountImages.load(context, a.email) != null }
                    if (own) {
                        val look = s.accountLooks[a.email] ?: AccountLook.LOGO_BIG.name
                        AccountLook.entries.forEach { option ->
                            Row(
                                Modifier.fillMaxWidth().clickable { model.saveSettings(s.copy(accountLooks = s.accountLooks + (a.email to option.name))) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(look == option.name, null, Modifier.padding(12.dp))
                                Text(option.label)
                            }
                        }
                        TextButton({ model.setAccountImage(a.email, null); account = null }) { Text("Eigenes Bild entfernen") }
                    }
                    val place = model.accounts.indexOfFirst { it.email == a.email }
                    if (place > 0) TextButton({ model.moveAccount(a, -1) }) { Text("Nach oben schieben") }
                    if (place < model.accounts.lastIndex) TextButton({ model.moveAccount(a, 1) }) { Text("Nach unten schieben") }
                    TextButton({ remove = true }) { Text("Konto entfernen", color = Red) }
                }
            },
            confirmButton = { if (remove) TextButton({ model.removeAccount(a); account = null }) { Text("Entfernen", color = Red) } },
            dismissButton = { TextButton({ account = null }) { Text("Abbrechen") } },
        )
    }
}

private fun count(n: Int) = if (n == 0) "Noch keine" else "$n"

private fun days(n: Int) = if (n == 1) "1 Tag lang" else "$n Tage lang"

@Composable
fun SettingsDetailScreen(model: AppModel, page: SettingsPage) {
    val s = model.settings
    fun save(settings: Settings) {
        model.saveSettings(settings)
        if (page == SettingsPage.AUTOREAD) model.autoRead()
    }
    Page(page.title, model) {
        when (page) {
            SettingsPage.FOLDERS -> Group("") {
                model.folders.forEach { f ->
                    Entry(Icons.Outlined.FolderIcon, f.name, if (f.hide) "Blendet aus dem Posteingang aus" else null, { model.go(Screen.FolderEdit(f.name)) })
                    Divider()
                }
                Entry(Icons.Outlined.Add, "Neuer Ordner", onClick = { model.go(Screen.FolderEdit(null)) }, end = {})
            }
            SettingsPage.BLOCKED -> Group("") {
                if (s.blocked.isEmpty()) Entry(null, "Niemand ist blockiert", "Blockieren geht im ⋮-Menü einer Mail.")
                s.blocked.sorted().forEach { address ->
                    Entry(null, address) { TextButton({ save(s.copy(blocked = s.blocked - address)) }) { Text("Freigeben") } }
                }
            }
            SettingsPage.LICENSES -> Licenses()
            SettingsPage.OFFLINE -> Offline(model, s, save = ::save)
            SettingsPage.AUTOREAD -> {
                Group("Nach wie vielen Tagen") {
                    AutoRead.categories.forEach { (key, name) ->
                        Choice(name, listOf(0, 1, 3, 7, 14, 30), s.autoRead[key] ?: 0, { if (it == 0) "Nie" else "$it" }) {
                            save(s.copy(autoRead = if (it == 0) s.autoRead - key else s.autoRead + (key to it)))
                        }
                    }
                }
                Group("Ausnahmen: bleiben ungelesen") {
                    var entry by remember { mutableStateOf("") }
                    s.autoReadExcept.sorted().forEach { address ->
                        Entry(null, address) { TextButton({ save(s.copy(autoReadExcept = s.autoReadExcept - address)) }) { Text("Entfernen") } }
                        Divider()
                    }
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(entry, { entry = it }, Modifier.weight(1f), placeholder = { Text("Adresse oder Domain") }, singleLine = true)
                        TextButton(
                            { save(s.copy(autoReadExcept = s.autoReadExcept + entry.trim().lowercase())); entry = "" },
                            enabled = entry.contains('.'),
                        ) { Text("Hinzufügen") }
                    }
                }
                Text("Betrifft ungelesene Mails im Posteingang, auch ältere. Sie werden nur als gelesen markiert, nichts wird verschoben.", Modifier.padding(8.dp), color = Grey, fontSize = 12.sp)
            }
            SettingsPage.LOOK -> Group("") {
                AccentPicker(s.accent) { save(s.copy(accent = it)) }
                Toggle("Mails dunkel anzeigen", "Lässt sich in jeder Mail umschalten", s.darkMails) { save(s.copy(darkMails = it)) }
                val contacts = rememberContactPhotos({ model.saveSettings(model.settings.copy(contactPhotos = it)) }) { model.fail("Ohne Zugriff auf die Kontakte gibt es keine Kontaktfotos") }
                Toggle("Kontaktfotos", "Bild aus deinen Kontakten, bleibt auf dem Handy", s.contactPhotos, set = contacts)
                Toggle("Punkt bei ungelesen", "Vor Uhrzeit oder Datum", s.unreadDot) { save(s.copy(unreadDot = it)) }
            }
            SettingsPage.MAIL -> {
                Group("MEHR VOM ABSENDER") {
                    Toggle("Aktuelle Suche ersetzen", "Sonst öffnet sich jedes Mal eine neue", s.replaceSearch) { save(s.copy(replaceSearch = it)) }
                }
                Group("KNÖPFE BEI AUSGEWÄHLTEN MAILS") {
                    val order = SelectionAction.ordered(s.selectionOrder)
                    order.forEachIndexed { i, action ->
                        fun move(to: Int) = save(s.copy(selectionOrder = order.map { it.name }.toMutableList().apply { add(to, removeAt(i)) }))
                        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(action.label, Modifier.weight(1f), fontSize = 15.sp)
                            IconButton({ move(i - 1) }, enabled = i > 0) { Icon(Icons.Outlined.KeyboardArrowUp, "${action.label} nach vorne") }
                            IconButton({ move(i + 1) }, enabled = i < order.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, "${action.label} nach hinten") }
                        }
                    }
                }
                Group("NEBEN DEM ABSENDER") {
                    listOf("trust" to "Vertrauen", "dark" to "Hell / Dunkel", "images" to "Bilder laden").forEach { (key, label) ->
                        val beside = key !in s.inMenu
                        Toggle(label, if (beside) "Als Knopf sichtbar" else "Nur im ⋮-Menü", beside) { on ->
                            save(s.copy(inMenu = if (on) s.inMenu - key else s.inMenu + key))
                        }
                    }
                }
                Group("HINWEISBOXEN IM POSTEINGANG") {
                    listOf("code" to "Codes", "paket" to "Pakete", "termin" to "Termine", "rechnung" to "Rechnungen").forEach { (kind, label) ->
                        val on = kind !in s.offInfos
                        Toggle(label, if (on) "Wird angezeigt" else "Ausgeblendet", on) { show ->
                            save(s.copy(offInfos = if (show) s.offInfos - kind else s.offInfos + kind))
                        }
                    }
                }
                Group("EINGEKLAPPTER KOPF") {
                    Toggle("Laufender Betreff", "Lange Betreffzeilen laufen langsam durch", s.marquee) { save(s.copy(marquee = it)) }
                }
            }
            SettingsPage.SWIPE -> Group("") {
                Choice("Nach rechts wischen", SwipeAction.entries, s.swipeRight, { it.label }) { save(s.copy(swipeRight = it)) }
                Choice("Nach links wischen", SwipeAction.entries, s.swipeLeft, { it.label }) { save(s.copy(swipeLeft = it)) }
            }
            SettingsPage.TICKER -> Group("") {
                Choice("Als „neu“ zählt", listOf(1, 3, 7, 14, 30), s.days, { if (it == 1) "1 Tag" else "$it Tage" }) { save(s.copy(days = it)) }
                Toggle("Laufenden Ordner oben", "Sonst ist die Liste alphabetisch", s.currentFirst) { save(s.copy(currentFirst = it)) }
            }
            SettingsPage.PRIVACY -> Group("") {
                Toggle("Spam-Prüfung", "Lädt täglich eine Phishing-Liste (ca. 5 MB) und prüft auf dem Gerät", s.spamCheck) { save(s.copy(spamCheck = it)) }
                Toggle("Absender-Logos", "Von der Webseite des Absenders; diese sieht deine IP-Adresse", s.logos) { save(s.copy(logos = it)) }
            }
            SettingsPage.SIGNATURE -> {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(s.footer, { save(s.copy(footer = it)) }, Modifier.fillMaxWidth().heightIn(min = 140.dp), label = { Text("Signatur unter neuen Mails") })
            }
            SettingsPage.SYNC -> {
                val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
                    it?.let { file -> model.setSyncFile(file, adopt = false) }
                }
                val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
                    it?.let { file -> model.setSyncFile(file, adopt = true) }
                }
                Group("") {
                    if (model.syncEnabled) {
                        Entry(Icons.Outlined.Sync, "Jetzt synchronisieren", "Läuft sonst beim Start und nach Änderungen", { model.sync() })
                        Divider()
                        Entry(Icons.Outlined.Close, "Sync beenden", "Die Datei bleibt erhalten", { model.stopSync() })
                    } else {
                        Entry(Icons.Outlined.Add, "Neue Sync-Datei anlegen", "Im nächsten Schritt den Ort wählen, z. B. Google Drive", { create.launch("nico-mail-einstellungen.json") })
                        Divider()
                        Entry(Icons.Outlined.FileOpen, "Vorhandene Datei übernehmen", "Zweites Gerät oder nach Neuinstallation", { open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) })
                    }
                }
                Text(
                    "In der Datei stehen Ordner, Regeln und Einstellungen, nie Passwörter. Deine Regeln können Absenderadressen enthalten, teile die Datei also nicht.",
                    Modifier.padding(8.dp), color = Grey, fontSize = 12.sp,
                )
            }
        }
    }
}
