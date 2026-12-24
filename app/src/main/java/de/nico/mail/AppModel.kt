package de.nico.mail

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed interface Screen {
    data object Welcome : Screen
    data object Setup : Screen
    data object Inbox : Screen
    data class Read(val mail: Mail) : Screen
    data class Compose(val to: String = "", val subject: String = "", val text: String = "", val from: String = "") : Screen
    data class FolderView(val name: String) : Screen
    data class BoxView(val box: Box) : Screen
    data class FolderEdit(val name: String?) : Screen
    data object Search : Screen
    data object Cleanup : Screen
    data object Calendar : Screen
    data object SettingsView : Screen
}

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val network = Mutex()

    var accounts by mutableStateOf(store.accounts()); private set
    var folders by mutableStateOf(store.folders()); private set
    var settings by mutableStateOf(store.settings()); private set
    var mails by mutableStateOf(store.cachedMails()); private set
    var boxMails by mutableStateOf(listOf<Mail>()); private set
    var results by mutableStateOf(listOf<Mail>()); private set
    var body by mutableStateOf<Body?>(null); private set
    var busy by mutableStateOf(false); private set
    var syncEnabled by mutableStateOf(store.syncEnabled); private set
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    /** null = alle Konten */
    var account by mutableStateOf<String?>(null)
    var selected by mutableStateOf(setOf<String>())
    /** Mails, für die gerade ein virtueller Ordner gewählt wird. */
    var assigning by mutableStateOf<List<Mail>>(emptyList())
    var screen by mutableStateOf<Screen>(if (accounts.isEmpty()) Screen.Welcome else Screen.Inbox)
        private set
    private val history = ArrayDeque<Screen>()
    private var running = 0

    init {
        refresh()
    }

    fun go(s: Screen) {
        selected = emptySet()
        history.addLast(screen)
        screen = s
    }

    fun back() {
        if (selected.isNotEmpty()) {
            selected = emptySet()
            return
        }
        screen = history.removeLastOrNull() ?: if (accounts.isEmpty()) Screen.Welcome else Screen.Inbox
    }

    fun home() {
        history.clear()
        selected = emptySet()
        screen = if (accounts.isEmpty()) Screen.Welcome else Screen.Inbox
    }

    val canGoBack get() = selected.isNotEmpty() || (screen != Screen.Inbox && screen != Screen.Welcome)

    private fun io(spinner: Boolean = true, block: suspend () -> Unit) {
        viewModelScope.launch {
            if (spinner) {
                running++
                busy = true
            }
            try {
                network.withLock { block() }
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                if (spinner) busy = --running > 0
            }
        }
    }

    private suspend fun <T> net(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun acc(email: String) = accounts.firstOrNull { it.email == email } ?: error("Konto $email fehlt")

    /** Mails des gewählten Kontos ohne blockierte Absender. */
    fun visible(list: List<Mail> = mails) =
        list.filter { (account == null || it.account == account) && it.fromAddress.lowercase() !in settings.blocked }

    private suspend fun reload() {
        val result = mutableListOf<Mail>()
        for (a in accounts) {
            val old = mails.filter { it.account == a.email }
            try {
                result += net { MailClient.load(a, known = old.associate { it.uid to it.preview }) }
            } catch (e: Exception) {
                error = "${a.email}: ${e.message}"
                result += old
            }
        }
        mails = result.sortedByDescending { it.date }
        net { store.cacheMails(mails) }
        mails.maxOfOrNull { it.date }?.let { store.notifiedUntil = maxOf(store.notifiedUntil, it) }
    }

    fun refresh() {
        if (accounts.isNotEmpty()) io { reload() }
    }

    fun addAccount(a: Account) = io {
        net { MailClient.check(a) }
        accounts = accounts.filterNot { it.email.equals(a.email, true) } + a
        store.saveAccounts(accounts)
        home()
        reload()
    }

    fun removeAccount(a: Account) {
        accounts = accounts - a
        store.saveAccounts(accounts)
        mails = mails.filterNot { it.account == a.email }
        store.cacheMails(mails)
        if (account == a.email) account = null
        if (accounts.isEmpty()) home()
    }

    fun openBox(box: Box) {
        if (box == Box.INBOX) return home()
        boxMails = emptyList()
        go(Screen.BoxView(box))
        loadBox(box)
    }

    fun loadBox(box: Box) = io {
        val targets = accounts.filter { account == null || it.email == account }
        val result = mutableListOf<Mail>()
        for (a in targets) {
            try {
                result += net { MailClient.load(a, box, limit = 100) }
            } catch (e: Exception) {
                error = "${a.email}: ${e.message}"
            }
        }
        boxMails = result.sortedByDescending { it.date }
    }

    fun search(query: String) = io {
        results = emptyList()
        results = accounts.filter { account == null || it.email == account }.flatMap { a ->
            net { MailClient.search(a, query) }
        }.sortedByDescending { it.date }
    }

    private fun update(keys: Set<String>, change: (Mail) -> Mail) {
        mails = mails.map { if (it.key in keys) change(it) else it }
        boxMails = boxMails.map { if (it.key in keys) change(it) else it }
        results = results.map { if (it.key in keys) change(it) else it }
    }

    private fun remove(keys: Set<String>) {
        mails = mails.filterNot { it.key in keys }
        boxMails = boxMails.filterNot { it.key in keys }
        results = results.filterNot { it.key in keys }
    }

    private fun grouped(list: List<Mail>) = list.groupBy { it.account to it.box }

    fun markRead(list: List<Mail>, read: Boolean) {
        update(list.map { it.key }.toSet()) { it.copy(unread = !read) }
        io(spinner = false) {
            grouped(list).forEach { (k, v) -> net { MailClient.setRead(acc(k.first), k.second, v.map { it.uid }, read) } }
            net { store.cacheMails(mails) }
        }
    }

    fun move(list: List<Mail>, to: Box) {
        val keys = list.map { it.key }.toSet()
        remove(keys)
        selected = emptySet()
        io(spinner = false) {
            try {
                grouped(list).forEach { (k, v) ->
                    if (k.second != to) net { MailClient.move(acc(k.first), k.second, v.map { it.uid }, to) }
                }
                net { store.cacheMails(mails) }
                if (to == Box.INBOX) reload()
            } catch (e: Exception) {
                mails = (mails + list.filter { it.box == Box.INBOX }).distinctBy { it.key }.sortedByDescending { it.date }
                throw e
            }
        }
    }

    fun swipe(mail: Mail, action: SwipeAction) = when (action) {
        SwipeAction.READ -> markRead(listOf(mail), true)
        SwipeAction.TRASH -> move(listOf(mail), Box.TRASH)
        SwipeAction.ARCHIVE -> move(listOf(mail), Box.ARCHIVE)
        SwipeAction.FOLDER -> assigning = listOf(mail)
    }

    fun open(mail: Mail) {
        body = null
        go(Screen.Read(mail))
        io {
            val loaded = net { MailClient.body(acc(mail.account), mail.box, mail.uid) }
            // Nur anzeigen, wenn noch dieselbe Mail offen ist
            if ((screen as? Screen.Read)?.mail?.key == mail.key) body = loaded
            update(setOf(mail.key)) { it.copy(unread = false) }
        }
    }

    fun attachment(mail: Mail, a: Attachment, use: (ByteArray) -> Unit) = io {
        val bytes = net { MailClient.attachmentBytes(acc(mail.account), mail.box, mail.uid, a.index) }
        use(bytes)
    }

    fun saveAll(mail: Mail, list: List<Attachment>) = io {
        list.forEach { a ->
            val bytes = net { MailClient.attachmentBytes(acc(mail.account), mail.box, mail.uid, a.index) }
            net { saveToDownloads(getApplication(), a.name, a.type, bytes) }
        }
        notice = "In Downloads gespeichert"
    }

    fun send(from: String, out: Outgoing) = io {
        net { MailClient.send(acc(from), out) }
        notice = "Gesendet"
        back()
    }

    fun saveDraft(from: String, out: Outgoing) = io {
        net { MailClient.saveDraft(acc(from), out) }
        notice = "Entwurf gespeichert"
        back()
    }

    fun unsubscribe(mail: Mail, header: String, oneClick: Boolean, openUrl: (String) -> Unit) {
        val url = Unsubscribe.https(header)
        val address = Unsubscribe.mailto(header)
        when {
            url != null && oneClick -> io { net { oneClickUnsubscribe(url) }; notice = "Abgemeldet" }
            address != null -> io {
                net { MailClient.send(acc(mail.account), Outgoing(address, "", "", "unsubscribe", "unsubscribe", false, emptyList())) }
                notice = "Abmeldung per Mail geschickt"
            }
            url != null -> openUrl(url)
            else -> error = "Diese Mail bietet keine sichere Abmeldung an"
        }
    }

    /** Aufräum-Zentrale: braucht die Kopfzeilen der neuesten Mail des Absenders. */
    fun unsubscribeSender(mail: Mail, openUrl: (String) -> Unit) = io {
        val body = net { MailClient.body(acc(mail.account), mail.box, mail.uid, markRead = false) }
        val header = body.unsubscribe
        if (header == null) error = "Dieser Absender bietet keine Abmeldung an"
        else unsubscribe(mail, header, body.oneClick, openUrl)
    }

    fun trashSender(address: String) {
        val owners = mails.filter { it.fromAddress.equals(address, true) }.map { it.account }.distinct()
        io {
            owners.forEach { net { MailClient.trashFrom(acc(it), address) } }
            remove(mails.filter { it.fromAddress.equals(address, true) }.map { it.key }.toSet())
            net { store.cacheMails(mails) }
        }
    }

    fun block(mail: Mail) {
        saveSettings(settings.copy(blocked = settings.blocked + mail.fromAddress.lowercase()))
        move(listOf(mail), Box.SPAM)
        notice = "Absender blockiert"
    }

    fun saveSettings(s: Settings) {
        val notificationsChanged = s.notifications != settings.notifications
        settings = s
        store.saveSettings(s)
        store.configChanged = System.currentTimeMillis()
        if (notificationsChanged) NewMailWorker.schedule(getApplication(), s.notifications)
    }

    fun saveFolders(list: List<Folder>) {
        folders = list
        store.saveFolders(list)
        store.configChanged = System.currentTimeMillis()
    }

    fun assign(folder: String) {
        val keys = assigning.map { it.key }
        saveFolders(folders.map { if (it.name == folder) it.copy(manual = it.manual + keys) else it })
        notice = "In „$folder“"
        assigning = emptyList()
        selected = emptySet()
    }

    fun setSync(enabled: Boolean) {
        syncEnabled = enabled
        store.syncEnabled = enabled
    }

    fun sync(token: String, quiet: Boolean = false) = io(spinner = !quiet) {
        val local = JSONObject().put("changed", store.configChanged)
            .put("folders", Config.json(folders)).put("settings", Config.json(settings))
        val remote = net { DriveSync.sync(token, local) }
        if (remote != null) {
            folders = Config.folders(remote.getJSONArray("folders"))
            settings = Config.settings(remote.getJSONObject("settings"))
            store.saveFolders(folders)
            store.saveSettings(settings)
            store.configChanged = remote.getLong("changed")
        }
        if (!quiet) notice = "Synchronisiert"
    }
}
