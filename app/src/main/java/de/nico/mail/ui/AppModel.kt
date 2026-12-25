package de.nico.mail.ui

import android.app.Application
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.nico.mail.data.*
import de.nico.mail.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed interface Screen {
    data object Welcome : Screen
    data object Setup : Screen
    data object Inbox : Screen
    data class Read(val mail: Mail) : Screen
    data class Compose(val to: String = "", val subject: String = "", val text: String = "", val from: String = "") : Screen
    data class FolderView(val name: String) : Screen
    data class BoxView(val box: Mailbox) : Screen
    data class FolderEdit(val name: String?) : Screen
    data object Search : Screen
    data object Rules : Screen
    data object Insight : Screen
    data class InsightList(val group: String) : Screen
    data class InsightMail(val mail: Mail) : Screen
    data class RuleEdit(val name: String?) : Screen
    data object Cleanup : Screen
    data object Trusted : Screen
    data object Stats : Screen
    data object Calendar : Screen
    data object SettingsView : Screen
}

/** Eintrag im Navigationsstapel; die id hält z. B. die Scrollposition beim Zurückgehen. */
data class Entry(val id: Int, val screen: Screen)

/** Noch nicht ausgeführtes Verschieben, das sich rückgängig machen lässt. */
class Undo(val label: String, val mails: List<Mail>, val job: Job)

private const val SEARCH_PAGE = 30
private const val RESULT_STEP = 1000

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    var accounts by mutableStateOf(store.accounts()); private set
    var folders by mutableStateOf(store.folders()); private set
    var settings by mutableStateOf(store.settings()); private set
    var mails by mutableStateOf(listOf<Mail>()); private set
    var boxMails by mutableStateOf(listOf<Mail>()); private set
    var results by mutableStateOf(listOf<Mail>()); private set
    private var bodies by mutableStateOf(mapOf<String, Body>())
    var syncEnabled by mutableStateOf(store.syncEnabled); private set
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var undo by mutableStateOf<Undo?>(null); private set
    /** null = alle Konten */
    var account by mutableStateOf<String?>(null)
    var selected by mutableStateOf(setOf<String>())
    /** Mails, für die gerade ein virtueller Ordner gewählt wird. */
    var assigning by mutableStateOf<List<Mail>>(emptyList())

    private var blocklist by mutableIntStateOf(0)

    fun verdict(mail: Mail): Verdict {
        blocklist // neu bewerten, sobald die Liste geladen ist
        if (!settings.spamCheck || mail.box == Mailbox.SENT || mail.box == Mailbox.DRAFTS) return Verdict(Risk.NONE)
        val address = mail.fromAddress.lowercase()
        val checked = Spam.check(mail, address in settings.trusted, Blocklist::contains)
        return if (address in settings.suspects && checked.risk != Risk.DANGER) {
            Verdict(Risk.SUSPECT, listOf("Von dir als vermutlich Spam markiert") + checked.reasons)
        } else checked
    }

    fun listed(domain: String) = Blocklist.contains(domain)

    private fun updateBlocklist() = viewModelScope.launch {
        if (!settings.spamCheck) return@launch
        net { Blocklist.load(getApplication()) }
        blocklist++
        // Ohne Netz bleibt die alte Liste
        if (net { runCatching { Blocklist.update(getApplication()) }.getOrDefault(false) }) blocklist++
    }

    private var running by mutableIntStateOf(0)
    val busy get() = running > 0

    private var nextId = 0
    var stack by mutableStateOf(listOf(Entry(0, if (accounts.isEmpty()) Screen.Welcome else Screen.Inbox))); private set
    val screen get() = stack.last().screen

    /** Verschobene Mails: ein gleichzeitig laufendes Laden darf sie nicht zurückbringen. */
    private val gone = mutableSetOf<String>()
    /** Lokal geänderter Gelesen-Status, solange der Server ihn noch nicht bestätigt hat. */
    private val readState = mutableMapOf<String, Boolean>()

    /** Mails des gewählten Kontos ohne blockierte Absender. */
    val visibleMails by derivedStateOf {
        mails.filter { (account == null || it.account == account) && it.fromAddress.lowercase() !in settings.blocked }
    }
    private val relevant by derivedStateOf { visibleMails.partition { it.relevant } }

    fun tab(other: Boolean) = if (other) relevant.second else relevant.first

    init {
        updateBlocklist()
        viewModelScope.launch {
            // Cache im Hintergrund entschlüsseln, damit der Start nicht hängt
            val cached = withContext(Dispatchers.IO) { store.cachedMails() }
            if (mails.isEmpty()) mails = cached
            refresh()
        }
    }

    // Navigation

    fun go(s: Screen) {
        selected = emptySet()
        // Jede neu geöffnete Suche fragt frisch nach
        if (s == Screen.Search) lastQuery = null
        stack = stack + Entry(++nextId, s)
    }

    fun back() {
        when {
            selected.isNotEmpty() -> selected = emptySet()
            stack.size > 1 -> stack = stack.dropLast(1)
            else -> home()
        }
    }

    fun home() {
        selected = emptySet()
        val root = if (accounts.isEmpty()) Screen.Welcome else Screen.Inbox
        stack = if (stack.first().screen == root) listOf(stack.first()) else listOf(Entry(++nextId, root))
    }

    val canGoBack get() = selected.isNotEmpty() || stack.size > 1

    // Netzwerk

    private fun io(spinner: Boolean = true, block: suspend () -> Unit) = viewModelScope.launch {
        if (spinner) running++
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
        } finally {
            if (spinner) running--
        }
    }

    private suspend fun <T> net(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun acc(email: String) = accounts.firstOrNull { it.email == email } ?: error("Konto $email fehlt")

    private fun targets() = accounts.filter { account == null || it.email == account }

    private var loading: Job? = null
    private var older: Job? = null

    var loadingOlder by mutableStateOf(false); private set
    /** Konten, bei denen schon alle Mails geladen sind. */
    private var complete by mutableStateOf(setOf<String>())
    val hasOlder get() = targets().any { it.email !in complete }

    /** Holt nach und nach das ganze Postfach, seitenweise im Hintergrund. */
    fun loadOlder() {
        if (older?.isActive == true || loading?.isActive == true || !hasOlder) return
        loadingOlder = true
        older = io(spinner = false) {
            var pages = 0
            while (hasOlder) {
                for (a in targets().filter { it.email !in complete }) {
                    val oldest = mails.filter { it.account == a.email }.minOfOrNull { it.uid }
                    if (oldest == null) {
                        complete = complete + a.email
                        continue
                    }
                    val page = try {
                        net { MailClient.loadOlder(a, oldest, MailClient.PAGE) }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = "${a.email}: ${e.message}"
                        // Erst nach dem nächsten "Neu laden" wieder versuchen
                        complete = complete + a.email
                        continue
                    }
                    if (page.size < MailClient.PAGE) complete = complete + a.email
                    mails = (mails + page.filterNot { it.key in gone }).distinctBy { it.key }.sortedByDescending { it.date }
                    applyRules()
                    if (++pages % 4 == 0) saveCache()
                }
                // Anderes (Öffnen, Scrollen) zwischendurch drankommen lassen
                delay(150)
            }
            saveCache()
        }.also { job -> job.invokeOnCompletion { loadingOlder = false } }
    }

    private var caching: Job? = null

    /** Mehrere Änderungen kurz sammeln und dann einmal schreiben. */
    private fun saveCache() {
        caching?.cancel()
        caching = viewModelScope.launch {
            delay(800)
            saveCache()
        }
    }

    fun refresh() {
        if (accounts.isEmpty() || loading?.isActive == true) return
        // Neu laden geht vor: ein laufendes Nachladen älterer Mails wird abgebrochen
        older?.cancel()
        loading = io {
            complete = emptySet()
            val previous = mails
            // Alle Konten gleichzeitig laden
            val loaded = coroutineScope {
                accounts.map { a ->
                    async(Dispatchers.IO) {
                        val old = previous.filter { it.account == a.email }
                        runCatching { MailClient.load(a, known = old.associateBy { it.uid }) }
                            .getOrElse { error = "${a.email}: ${it.message}"; old }
                    }
                }.awaitAll().flatten()
            }
            mails = loaded.filterNot { it.key in gone }
                .map { m -> readState[m.key]?.let { m.copy(unread = !it) } ?: m }
                .sortedByDescending { it.date }
            applyRules()
            saveCache()
            mails.maxOfOrNull { it.date }?.let { store.notifiedUntil = maxOf(store.notifiedUntil, it) }
            prefetch()
        }.also { job -> job.invokeOnCompletion { if (!job.isCancelled) viewModelScope.launch { loadOlder() } } }
    }

    /** Sofort in der Liste als gelesen zeigen, den Server im Hintergrund nachziehen. */
    private fun applyRules() {
        val done = store.ruleDone
        val hits = Rules.hits(settings.rules, mails, done)
        if (hits.isEmpty()) return
        val keys = hits.map { it.key }.toSet()
        store.ruleDone = done + keys
        keys.forEach { readState[it] = true }
        update(keys) { it.copy(unread = false) }
        io(spinner = false) {
            try {
                grouped(hits).forEach { (k, v) -> net { MailClient.setRead(acc(k.first), k.second, v.map { it.uid }, true, background = true) } }
            } catch (e: Exception) {
                // Beim nächsten Laden erneut versuchen
                store.ruleDone = store.ruleDone - keys
                throw e
            } finally {
                keys.forEach { readState.remove(it) }
            }
        }
    }

    fun saveRules(list: List<Rule>) {
        saveSettings(settings.copy(rules = list))
        applyRules()
    }

    /** Die neuesten Mails vorab holen, damit sie sofort aufgehen. */
    private fun prefetch() = io(spinner = false) {
        tab(false).take(6).filter { it.key !in bodies }.forEach { m ->
            runCatching { net { MailClient.body(acc(m.account), m.box, m.uid, markRead = false) } }
                .onSuccess { remember(m.key, it) }
        }
    }

    private fun remember(key: String, body: Body) {
        bodies = (bodies - key + (key to body)).entries.toList().takeLast(30).associate { it.toPair() }
    }

    fun body(mail: Mail) = bodies[mail.key]

    /** Nur für die Demo-Ansicht im Debug-Build. */
    fun preload(mail: Mail, body: Body) = remember(mail.key, body)

    fun addAccount(a: Account) = io {
        net { MailClient.check(a) }
        accounts = accounts.filterNot { it.email.equals(a.email, true) } + a
        store.saveAccounts(accounts)
        home()
        loading?.cancel()
        refresh()
    }

    fun removeAccount(a: Account) {
        accounts = accounts - a
        store.saveAccounts(accounts)
        mails = mails.filterNot { it.account == a.email }
        val snapshot = mails
        io(spinner = false) { net { store.cacheMails(snapshot); MailClient.disconnect() } }
        if (account == a.email) account = null
        if (accounts.isEmpty()) home()
    }

    fun openBox(box: Mailbox) {
        if (box == Mailbox.INBOX) return home()
        boxMails = emptyList()
        go(Screen.BoxView(box))
        loadBox(box)
    }

    fun loadBox(box: Mailbox) = io {
        val result = mutableListOf<Mail>()
        for (a in targets()) {
            try {
                result += net { MailClient.load(a, box, limit = 100) }
            } catch (e: Exception) {
                error = "${a.email}: ${e.message}"
            }
        }
        boxMails = result.filterNot { it.key in gone }.sortedByDescending { it.date }
    }

    // Suche: Treffer laufen seitenweise ein, zwei Seiten werden vorausgeladen

    private class Source(val account: Account, val box: Mailbox, val ids: ArrayDeque<Long>)

    private val sources = mutableListOf<Source>()
    private var searchJob: Job? = null
    private var lastQuery: SearchQuery? = null
    var searching by mutableStateOf(false); private set
    /** So viele Treffer werden angezeigt, bis man "Mehr" wählt. */
    var shown by mutableIntStateOf(RESULT_STEP)
    var sort by mutableStateOf(SortMode.NEWEST)

    fun search(query: SearchQuery) {
        // Zurück aus einer Mail: Ergebnisse behalten
        if (query == lastQuery) return
        lastQuery = query
        searchJob?.cancel()
        sources.clear()
        // Ohne Eingabe erscheint alles: erst das Geladene, dann Archiv und Gesendet vom Server
        // Schon Gefundenes behalten, soweit es noch passt
        results = (visibleMails + results).filter { query.matchesLocally(it) && it.key !in gone }
            .distinctBy { Triple(it.account, it.date, it.subject) }.sortedByDescending { it.date }
        shown = RESULT_STEP
        searching = true
        searchJob = viewModelScope.launch {
            // Erst suchen, wenn kurz nicht mehr getippt wird
            if (!query.isEmpty) delay(350)
            try {
                coroutineScope {
                    targets().forEach { a ->
                        launch {
                            val found = Channel<Source>(Channel.UNLIMITED)
                            launch(Dispatchers.IO) {
                                try {
                                    MailClient.searchIds(a, query) { box, ids -> found.trySend(Source(a, box, ArrayDeque(ids))) }
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) { error = "${a.email}: ${e.message}" }
                                } finally {
                                    found.close()
                                }
                            }
                            for (source in found) {
                                sources += source
                                pull(source, query)
                            }
                        }
                    }
                }
            } finally {
                if (lastQuery == query) searching = false
            }
        }
    }

    private suspend fun pull(source: Source, query: SearchQuery) {
        var found = 0
        var pages = 0
        // Erste Seite plus zwei auf Vorrat; bei Filtern, die nur das Gerät kennt, weiter blättern
        while (source.ids.isNotEmpty() && found < 3 * SEARCH_PAGE && pages++ < 12) {
            val ids = List(minOf(SEARCH_PAGE, source.ids.size)) { source.ids.removeFirst() }
            val page = try {
                net { MailClient.byUids(source.account, source.box, ids) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "${source.account.email}: ${e.message}"
                return
            }.filter { query.accepts(it) && it.key !in gone && it.fromAddress.lowercase() !in settings.blocked }
            found += page.size
            // Gmail führt dieselbe Mail in mehreren Ordnern
            results = (results + page).distinctBy { Triple(it.account, it.date, it.subject) }.sortedByDescending { it.date }
        }
    }

    fun searchMore() {
        val query = lastQuery ?: return
        if (searching || sources.none { it.ids.isNotEmpty() }) return
        searching = true
        searchJob = viewModelScope.launch {
            try {
                sources.toList().forEach { pull(it, query) }
            } finally {
                if (lastQuery == query) searching = false
            }
        }
    }

    private fun update(keys: Set<String>, change: (Mail) -> Mail) {
        mails = mails.map { if (it.key in keys) change(it) else it }
        boxMails = boxMails.map { if (it.key in keys) change(it) else it }
        results = results.map { if (it.key in keys) change(it) else it }
    }

    private fun grouped(list: List<Mail>) = list.groupBy { it.account to it.box }

    fun markRead(list: List<Mail>, read: Boolean) {
        val keys = list.map { it.key }.toSet()
        keys.forEach { readState[it] = read }
        update(keys) { it.copy(unread = !read) }
        io(spinner = false) {
            grouped(list).forEach { (k, v) -> net { MailClient.setRead(acc(k.first), k.second, v.map { it.uid }, read) } }
            keys.forEach { readState.remove(it) }
            saveCache()
        }
    }

    /** Sofort aus der Liste nehmen; auf dem Server erst nach Ablauf der Rückgängig-Zeit. */
    fun move(list: List<Mail>, to: Mailbox) {
        val moving = list.filter { it.box != to }
        if (moving.isEmpty()) return
        val keys = moving.map { it.key }.toSet()
        val before = Triple(mails, boxMails, results)
        gone += keys
        mails = mails.filterNot { it.key in keys }
        boxMails = boxMails.filterNot { it.key in keys }
        results = results.filterNot { it.key in keys }
        selected = emptySet()
        fun restore() {
            gone -= keys
            mails = (mails + before.first.filter { it.key in keys }).sortedByDescending { it.date }
            boxMails = (boxMails + before.second.filter { it.key in keys }).sortedByDescending { it.date }
            results = (results + before.third.filter { it.key in keys }).sortedByDescending { it.date }
        }
        lateinit var job: Job
        job = viewModelScope.launch {
            delay(4000)
            if (undo?.job === job) undo = null
            try {
                grouped(moving).forEach { (k, v) -> net { MailClient.move(acc(k.first), k.second, v.map { it.uid }, to) } }
                val snapshot = mails
                net { store.cacheMails(snapshot) }
                if (to == Mailbox.INBOX) refresh()
            } catch (e: Exception) {
                restore()
                error = e.message
            }
        }
        val what = if (moving.size == 1) "Mail" else "${moving.size} Mails"
        undo = Undo("$what → ${to.label}", moving, job)
        job.invokeOnCompletion { if (job.isCancelled) restore() }
    }

    fun undoMove() {
        undo?.job?.cancel()
        undo = null
    }

    fun dismissUndo() {
        undo = null
    }

    fun swipe(mail: Mail, action: SwipeAction) = when (action) {
        SwipeAction.READ -> markRead(listOf(mail), mail.unread)
        SwipeAction.TRASH -> move(listOf(mail), Mailbox.TRASH)
        SwipeAction.ARCHIVE -> move(listOf(mail), Mailbox.ARCHIVE)
        SwipeAction.FOLDER -> assigning = listOf(mail)
    }

    fun open(mail: Mail) {
        go(Screen.Read(mail))
        val cached = bodies[mail.key]
        if (cached != null) {
            if (mail.unread) markRead(listOf(mail), true)
            return
        }
        io {
            val loaded = net { MailClient.body(acc(mail.account), mail.box, mail.uid) }
            remember(mail.key, loaded)
            update(setOf(mail.key)) { it.copy(unread = false) }
        }
    }

    /** Anhang direkt aus der Liste öffnen. */
    fun attachment(mail: Mail, name: String, use: (Attachment, ByteArray) -> Unit) = io {
        val body = bodies[mail.key] ?: net { MailClient.body(acc(mail.account), mail.box, mail.uid, markRead = false) }
        remember(mail.key, body)
        val a = body.attachments.firstOrNull { it.name == name } ?: error("Anhang nicht gefunden")
        use(a, net { MailClient.attachmentBytes(acc(mail.account), mail.box, mail.uid, a.index) })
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
                net { MailClient.send(acc(mail.account), Outgoing(address, "", "", "unsubscribe", "unsubscribe", emptyList())) }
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
            val keys = mails.filter { it.fromAddress.equals(address, true) }.map { it.key }.toSet()
            gone += keys
            mails = mails.filterNot { it.key in keys }
            saveCache()
        }
    }

    fun trust(address: String, trusted: Boolean) {
        val a = address.lowercase()
        saveSettings(settings.copy(trusted = if (trusted) settings.trusted + a else settings.trusted - a,
            suspects = if (trusted) settings.suspects - a else settings.suspects))
    }

    fun suspect(address: String, on: Boolean) {
        val a = address.lowercase()
        saveSettings(settings.copy(suspects = if (on) settings.suspects + a else settings.suspects - a,
            trusted = if (on) settings.trusted - a else settings.trusted))
    }

    fun block(mail: Mail) {
        val a = mail.fromAddress.lowercase()
        saveSettings(settings.copy(blocked = settings.blocked + a, trusted = settings.trusted - a))
        move(listOf(mail), Mailbox.SPAM)
    }

    // Konfiguration

    fun saveSettings(s: Settings) {
        val notificationsChanged = s.notifications != settings.notifications
        val checkChanged = s.spamCheck != settings.spamCheck
        settings = s
        if (checkChanged) updateBlocklist()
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

    // Kontobilder

    var iconVersion by mutableIntStateOf(0); private set

    fun setAccountImage(email: String, uri: android.net.Uri?) = io(spinner = false) {
        net { if (uri == null) AccountImages.remove(getApplication(), email) else AccountImages.save(getApplication(), email, uri) }
        iconVersion++
        imageVersion++
    }

    suspend fun quota(a: Account) = runCatching { net { MailClient.quota(a) } }.getOrNull()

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
