package de.nico.mail.ui

import de.nico.mail.settings.infrastructure.PendingDraft
import kotlinx.coroutines.sync.withLock
import de.nico.mail.ai.domain.Draft
import de.nico.mail.email.domain.Contact
import de.nico.mail.ai.domain.Agent
import de.nico.mail.email.domain.SpamMark
import de.nico.mail.ai.infrastructure.AnswerNotification
import de.nico.mail.email.infrastructure.MailActionReceiver
import de.nico.mail.email.infrastructure.MailAction
import de.nico.mail.email.infrastructure.MailRef
import de.nico.mail.email.domain.AutoRead
import de.nico.mail.email.domain.Recipients
import android.app.Application
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import de.nico.mail.App
import de.nico.mail.email.application.ExportService
import de.nico.mail.email.application.SearchService
import de.nico.mail.email.application.UnsubscribeService
import de.nico.mail.email.application.Unsubscribed
import de.nico.mail.email.domain.Account
import de.nico.mail.email.domain.Attachment
import de.nico.mail.email.domain.Body
import de.nico.mail.email.domain.FullText
import de.nico.mail.email.domain.IndexedMail
import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.MailIndex
import de.nico.mail.email.domain.Mailbox
import de.nico.mail.email.domain.Outgoing
import de.nico.mail.email.domain.PendingMove
import de.nico.mail.email.domain.SearchQuery
import de.nico.mail.email.domain.Unsubscribe
import de.nico.mail.email.domain.SortMode
import de.nico.mail.email.infrastructure.MailClient
import de.nico.mail.email.infrastructure.NewMailWorker
import de.nico.mail.email.infrastructure.PushService
import de.nico.mail.email.infrastructure.saveToDownloads
import de.nico.mail.folder.domain.Folder
import de.nico.mail.folder.domain.Rule
import de.nico.mail.folder.domain.Rules
import de.nico.mail.security.domain.Risk
import de.nico.mail.security.domain.Spam
import androidx.core.content.pm.PackageInfoCompat
import de.nico.mail.shared.formatSize
import de.nico.mail.settings.infrastructure.Release
import de.nico.mail.settings.infrastructure.Updater
import de.nico.mail.security.domain.Verdict
import de.nico.mail.security.infrastructure.Blocklist
import de.nico.mail.sender.infrastructure.AccountImages
import de.nico.mail.settings.domain.Settings
import de.nico.mail.settings.domain.SwipeAction
import de.nico.mail.settings.infrastructure.Config
import de.nico.mail.settings.infrastructure.FileSync
import de.nico.mail.settings.infrastructure.Store
import de.nico.mail.shared.friendly
import de.nico.mail.ui.components.imageVersion
import de.nico.mail.ui.settings.SettingsPage

sealed interface Screen {
    data object Welcome : Screen
    data object Setup : Screen
    data object Inbox : Screen
    data class Read(val mail: Mail) : Screen
    data class Compose(
        val to: String = "", val subject: String = "", val text: String = "", val from: String = "",
        /** Auftrag an die KI, wenn sie die Mail geschrieben hat; [who] ist der genannte Empfänger. */
        val wish: String? = null,
        val who: String = "",
        val cc: String = "",
        /** Kennung der im Chat vorbereiteten Mail; [full]: der Text ist schon fertig, ohne neue Signatur. */
        val draft: String = "",
        val full: Boolean = false,
        /** UID des Entwurfs, der weitergeschrieben wird und beim Sichern ersetzt wird. */
        val replaces: Long = 0,
    ) : Screen
    data class FolderView(val name: String) : Screen
    data class BoxView(val box: Mailbox) : Screen
    data class FolderEdit(val name: String?) : Screen
    /** [from] füllt die Suche nach einem Absender vor. */
    data class Search(val from: String = "") : Screen
    data object Rules : Screen
    data object Insight : Screen
    data class InsightList(val group: String) : Screen
    data class InsightMail(val mail: Mail) : Screen
    data class RuleEdit(val name: String?) : Screen
    data object Cleanup : Screen
    data class Sender(val address: String) : Screen
    data object Trusted : Screen
    data object Stats : Screen
    data object Messages : Screen
    data object Assistant : Screen
    data object Chat : Screen
    data object Calendar : Screen
    data object SettingsView : Screen
    data class SettingsDetail(val page: SettingsPage) : Screen
}

/** Eintrag im Navigationsstapel; die id hält z. B. die Scrollposition beim Zurückgehen. */
data class Entry(val id: Int, val screen: Screen)

/** Noch nicht ausgeführtes Verschieben, das sich rückgängig machen lässt. */
class Undo(val label: String, val mails: List<Mail>, val job: Job, val revert: () -> Unit)

/** Etwas ist schiefgelaufen; steht unter ⋮ › Meldungen. */
data class Problem(val text: String, val time: Long)

private const val RESULT_STEP = 1000

private const val BOX_PAGE = 25

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val exports = ExportService()
    private val unsubscriber = UnsubscribeService()

    var accounts by mutableStateOf(store.accounts()); private set
    var folders by mutableStateOf(store.folders()); private set
    var settings by mutableStateOf(store.settings()); private set
    var mails by mutableStateOf(listOf<Mail>()); private set
    var boxMails by mutableStateOf(listOf<Mail>()); private set
    var results by mutableStateOf(listOf<Mail>()); private set
    private var bodies by mutableStateOf(mapOf<String, Body>())
    var syncEnabled by mutableStateOf(store.syncFile != null); private set
    private var syncJob: Job? = null
    private val syncLock = kotlinx.coroutines.sync.Mutex()
    var problems by mutableStateOf(listOf<Problem>()); private set
    var unseen by mutableStateOf(false)
    /** Kurzer Hinweis am unteren Rand, nur nach eigenen Aktionen; blockiert nichts. */
    var banner by mutableStateOf<String?>(null)

    private val hiccups = HashMap<String, Int>()

    /** Merken, ohne zu stören: Punkt am ⋮-Menü. */
    fun note(text: String?) {
        val shown = friendly(text)
        problems = (listOf(Problem(shown, System.currentTimeMillis())) + problems.filterNot { it.text == shown }).take(30)
        // Ein paar Aussetzer im Netz sind normal; erst ab dem vierten in Folge gibt es den roten Punkt
        if ("Keine Verbindung" in shown) {
            val count = (hiccups[shown] ?: 0) + 1
            hiccups[shown] = count
            if (count > 3) unseen = true
        } else unseen = true
    }

    fun fail(text: String?) {
        note(text)
        banner = friendly(text)
    }

    fun clearProblems() {
        problems = emptyList()
        unseen = false
    }
    var notice by mutableStateOf<String?>(null)
    var undo by mutableStateOf<Undo?>(null); private set
    /** null = alle Konten */
    var account by mutableStateOf<String?>(null)
    var selected by mutableStateOf(setOf<String>())
    /** Mails, für die gerade ein virtueller Ordner gewählt wird. */
    var assigning by mutableStateOf<List<Mail>>(emptyList())

    private var blocklist by mutableIntStateOf(0)

    /** Grünes Schild nur, wenn auch der Server die Herkunft nicht anzweifelt: Absender lassen sich fälschen. */
    fun trustedSender(mail: Mail) = mail.fromAddress.lowercase() in settings.trusted && mail.box != Mailbox.SPAM &&
        !mail.dmarcFail && !mail.spfFail && !mail.unverified && !mail.brokenSignature

    fun verdict(mail: Mail): Verdict {
        blocklist // neu bewerten, sobald die Liste geladen ist
        if (!settings.spamCheck || mail.box == Mailbox.SENT || mail.box == Mailbox.DRAFTS) return Verdict(Risk.NONE)
        val address = mail.fromAddress.lowercase()
        val body = bodies[mail.key]
        // Die Liste fragt bei jedem Zeichnen: nur neu prüfen, wenn sich etwas geändert hat
        val basis = VerdictBasis(mail, System.identityHashCode(body), warned[mail.key], address in settings.trusted, address in settings.suspects, written(address), blocklist, confirmedSpam(mail))
        verdicts[mail.key]?.let { (known, verdict) -> if (known == basis) return verdict }
        return check(mail, address, body).also { verdicts[mail.key] = basis to it }
    }

    private data class VerdictBasis(val mail: Mail, val body: Int, val warned: Verdict?, val trusted: Boolean, val suspect: Boolean, val written: Boolean, val blocklist: Any?, val confirmed: Boolean)

    private val verdicts = java.util.concurrent.ConcurrentHashMap<String, Pair<VerdictBasis, Verdict>>()

    private fun check(mail: Mail, address: String, body: Body?): Verdict {
        var checked = Spam.check(mail, address in settings.trusted, body?.html, body?.text, written(address), body, Blocklist::contains)
        // Das eigene "Ist Spam" schlägt jede Vermutung
        if (confirmedSpam(mail)) return Verdict(Risk.DANGER, listOf("Von dir als Spam markiert") + checked.reasons, confirmed = true)
        // Ohne geladenen Text gilt, was er früher ergeben hat
        if (body == null && address !in settings.trusted) warned[mail.key]?.let { if (it.risk > checked.risk) checked = it }
        return if (address in settings.suspects && checked.risk != Risk.DANGER) {
            Verdict(Risk.SUSPECT, listOf("Von dir als vermutlich Spam markiert") + checked.reasons)
        } else checked
    }

    private var warned by mutableStateOf(store.warned)

    /** Was der Text über eine Mail verrät, dauerhaft merken. Aus jedem Thread aufrufbar. */
    private fun judge(mail: Mail, body: Body): Pair<String, Verdict> =
        mail.key to Spam.check(mail, mail.fromAddress.lowercase() in settings.trusted, body.html, body.text, written(mail.fromAddress), body, Blocklist::contains)

    private fun keepWarnings(found: List<Pair<String, Verdict>>) {
        val next = warned.toMutableMap()
        found.forEach { (key, verdict) -> if (verdict.risk == Risk.NONE) next -= key else next[key] = verdict }
        if (next != warned) {
            warned = next
            store.warned = next
        }
    }

    fun listed(domain: String) = Blocklist.contains(domain)

    fun indexBytes(mail: Mail) = store.indexBytes(mail)
    /** Mailtexte, die gerade im Arbeitsspeicher liegen: Anzahl und Zeichen mal zwei. */
    fun loadedTexts() = bodies.size to bodies.values.sumOf { (it.text.length + (it.html?.length ?: 0)) * 2L }

    /** Hat man dieser Adresse selbst schon geschrieben? */
    fun written(address: String) = address.lowercase() in recipients

    fun signals(mail: Mail) = bodies[mail.key].let { Spam.signals(mail, it?.html, it?.text, it) }

    private fun updateBlocklist() = viewModelScope.launch {
        if (!settings.spamCheck) return@launch
        net { Blocklist.load(getApplication()) }
        blocklist++
        // Ohne Netz bleibt die alte Liste
        if (net { runCatching { Blocklist.update(getApplication()) }.getOrDefault(false) }) blocklist++
    }

    /** Bis der Zwischenspeicher gelesen ist, steht nicht "Keine Mails" da. */
    var starting by mutableStateOf(true); private set

    private var running by mutableIntStateOf(0)
    val busy get() = running > 0

    private var nextId = 0
    var stack by mutableStateOf(listOf(Entry(0, if (accounts.isEmpty()) Screen.Welcome else Screen.Inbox))); private set
    val screen get() = stack.last().screen

    /** Verschobene Mails: ein gleichzeitig laufendes Laden darf sie nicht zurückbringen. */
    private val gone = store.pending.map { it.key }.toMutableSet()
    /** Noch in der Rückgängig-Zeit; darf nicht vorzeitig zum Server. */
    private val held = mutableSetOf<String>()
    private val waiting = mutableListOf<CompletableDeferred<Unit>>()
    private val sending = Mutex()
    /** Lokal geänderter Gelesen-Status, solange der Server ihn noch nicht bestätigt hat. */
    private val readState = mutableMapOf<String, Boolean>()

    /** Mails des gewählten Kontos ohne blockierte Absender. */
    val visibleMails by derivedStateOf {
        mails.filter { (account == null || it.account == account) && it.fromAddress.lowercase() !in settings.blocked }
    }
    private val relevant by derivedStateOf { visibleMails.partition { Rules.relevant(settings.rules, it) } }

    fun tab(other: Boolean) = if (other) relevant.second else relevant.first

    /** Kategorie unter "Sonstige" und die Filter aus dem Sortiermenü. */
    var category by mutableStateOf("Alle")
    var onlyFiles by mutableStateOf(false)
    var onlyUnread by mutableStateOf(false)

    /** Genau das, was die Liste zeigt; "Alle auswählen" darf nichts Unsichtbares treffen. */
    fun inbox(other: Boolean) = tab(other).filter { m ->
        folders.none { it.hide && it.matches(m) } && (!other || category == "Alle" || m.category == category) &&
            (!onlyFiles || m.hasAttachment) && (!onlyUnread || m.unread)
    }

    init {
        // Reste vom letzten Mal, falls die App beim Anzeigen beendet wurde
        java.io.File(getApplication<Application>().cacheDir, "fulltext").deleteRecursively()
        updateBlocklist()
        viewModelScope.launch { MailActionReceiver.changes.collect { (ref, action) -> applied(ref, action) } }
        viewModelScope.launch {
            // Cache im Hintergrund entschlüsseln, damit der Start nicht hängt
            // Geöffnete Anhänge gelten nur vorübergehend
            withContext(Dispatchers.IO) { java.io.File(getApplication<Application>().cacheDir, "attachments").deleteRecursively() }
            val cached = withContext(Dispatchers.IO) { store.cachedMails() }.filterNot { it.key in gone }
            if (mails.isEmpty()) mails = cached
            starting = false
            refresh()
        }
    }

    // Navigation

    fun go(s: Screen) {
        selected = emptySet()
        // Jede neu geöffnete Suche fragt frisch nach
        if (s is Screen.Search) lastQuery = null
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

    private fun io(spinner: Boolean = true, quiet: Boolean = !spinner, block: suspend () -> Unit) = viewModelScope.launch {
        if (spinner) running++
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val text = e.message ?: e.javaClass.simpleName
            if (quiet) note(text) else fail(text)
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
                        note("${a.email}: ${e.message}")
                        // Erst nach dem nächsten "Neu laden" wieder versuchen
                        complete = complete + a.email
                        continue
                    }
                    if (page.size < MailClient.PAGE) complete = complete + a.email
                    mails = (mails + page.filterNot { it.key in gone }).distinctBy { it.key }.sortedByDescending { it.date }
                    applyRules()
                    autoRead()
                    if (++pages % 4 == 0) saveCache()
                }
                // Anderes (Öffnen, Scrollen) zwischendurch drankommen lassen
                delay(150)
            }
            saveCache()
        }.also { job ->
            job.invokeOnCompletion {
                loadingOlder = false
                // Erst jetzt sind genug alte Mails da, um die Mindestzahl offline zu halten
                if (!job.isCancelled && settings.offlineMin > 0) keepOffline()
            }
        }
    }

    private var caching: Job? = null

    /** Mehrere Änderungen kurz sammeln und dann einmal schreiben. */
    private fun saveCache() {
        caching?.cancel()
        caching = viewModelScope.launch {
            delay(800)
            writeCache()
        }
    }

    private suspend fun writeCache() {
        val snapshot = mails
        // Ein begonnenes Schreiben wird nicht mehr abgebrochen
        withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { store.cacheMails(snapshot) }
    }

    fun refresh() {
        if (accounts.isEmpty() || loading?.isActive == true) return
        // Neu laden geht vor: ein laufendes Nachladen älterer Mails wird abgebrochen
        older?.cancel()
        loading = io(quiet = true) {
            // Was beim letzten Mal nicht beim Server ankam, zuerst nachholen
            flushPending()
            complete = emptySet()
            val previous = mails
            // Alle Konten gleichzeitig laden
            val loaded = coroutineScope {
                accounts.map { a ->
                    async(Dispatchers.IO) {
                        val old = previous.filter { it.account == a.email }
                        runCatching { MailClient.load(a, known = old.associateBy { it.uid }) }
                            .onSuccess { withContext(Dispatchers.Main) { solved(a.email) } }
                            .getOrElse { withContext(Dispatchers.Main) { note("${a.email}: ${it.message}") }; old }
                    }
                }.awaitAll().flatten()
            }
            mails = loaded.filterNot { it.key in gone }
                .map { m -> readState[m.key]?.let { m.copy(unread = !it) } ?: m }
                .sortedByDescending { it.date }
            applyRules()
            autoRead()
            saveCache()
            mails.maxOfOrNull { it.date }?.let {
                store.notifiedUntil = maxOf(store.notifiedUntil, it)
                store.otherUntil = maxOf(store.otherUntil, it)
            }
            prefetch()
            keepOffline()
        }.also { job -> job.invokeOnCompletion { if (!job.isCancelled) viewModelScope.launch { loadOlder() } } }
    }

    /** Ein Konto ist wieder erreichbar: alte Meldungen dazu sind erledigt. */
    private fun solved(email: String) {
        problems = problems.filterNot { it.text.startsWith("$email:") }
        hiccups.keys.removeAll { it.startsWith("$email:") }
        if (problems.isEmpty()) unseen = false
    }

    /** Was laut Einstellung alt genug ist, als gelesen markieren. */
    fun autoRead() {
        val due = AutoRead.due(settings.autoRead, settings.autoReadExcept, mails, System.currentTimeMillis())
        if (due.isNotEmpty()) markRead(due, true)
    }

    /** Aus einer Benachrichtigung: die Mail öffnen, auf Wunsch gleich mit Antwort. */
    fun openFromNotification(ref: MailRef, reply: Boolean) {
        val account = accounts.firstOrNull { it.email == ref.account } ?: return
        io(spinner = false) {
            val mail = mails.firstOrNull { it.key == ref.key }
                ?: net { MailClient.byUids(account, ref.box, listOf(ref.uid)) }.firstOrNull()
                ?: return@io fail("Die Mail ist nicht mehr da")
            stack.lastOrNull()?.let { if ((it.screen as? Screen.Read)?.mail?.key != mail.key) open(mail) }
            if (reply) {
                val body = bodies[mail.key] ?: runCatching { net { MailClient.body(account, mail.box, mail.uid, markRead = false) } }.getOrNull()
                val text = body?.let { b -> b.text.ifBlank { MailClient.stripHtml(b.html.orEmpty()) } }.orEmpty()
                val subject = if (mail.subject.startsWith("Re: ", true)) mail.subject else "Re: ${mail.subject}"
                val quote = "\n\n\n--- Ursprüngliche Nachricht ---\nVon: ${mail.from} <${mail.fromAddress}>\nBetreff: ${mail.subject}\n\n${text.take(20000)}"
                go(Screen.Compose(mail.fromAddress, subject, quote, mail.account))
            }
        }
    }

    private fun applied(ref: MailRef, action: MailAction) {
        if (action == MailAction.READ) update(setOf(ref.key)) { it.copy(unread = false) }
        else {
            gone += ref.key
            mails = mails.filterNot { it.key == ref.key }
        }
        saveCache()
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
        // Verschobene Mails verschwinden gleich aus der Liste; vorher gelesen, damit Zurückholen sie nicht erneut trifft
        val away = hits.mapNotNull { m -> Rules.target(settings.rules, m)?.let { m.key to it } }.toMap()
        if (away.isNotEmpty()) {
            gone += away.keys
            mails = mails.filterNot { it.key in away }
            notice = if (away.size == 1) "Eine Mail durch Regeln verschoben" else "${away.size} Mails durch Regeln verschoben"
        }
        io(spinner = false) {
            try {
                grouped(hits).forEach { (k, v) -> net { MailClient.setRead(acc(k.first), k.second, v.map { it.uid }, true, background = true) } }
                hits.filter { it.key in away }.groupBy { Triple(it.account, it.box, away.getValue(it.key)) }.forEach { (k, v) ->
                    net { MailClient.move(acc(k.first), k.second, v.map { it.uid }, k.third) }
                }
            } catch (e: Exception) {
                // Beim nächsten Laden erneut versuchen
                store.ruleDone = store.ruleDone - keys
                gone -= away.keys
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

    private var offline: Job? = null

    data class OfflinePlan(val days: Int, val total: Int)

    /** Wie viele Mails aus dem Zeitraum offline gehalten würden. */
    fun offlineDays(days: Int): Int {
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        return mails.count { it.date >= cutoff }.coerceAtMost(OFFLINE_MAX)
    }

    private fun minimum() = mails.filter { Rules.relevant(settings.rules, it) }.take(settings.offlineMin)

    private fun wanted(): List<Mail> {
        val days = if (settings.offlineDays == 0) emptyList()
        else (System.currentTimeMillis() - settings.offlineDays * 86_400_000L).let { cutoff -> mails.filter { it.date >= cutoff }.take(OFFLINE_MAX) }
        return (days + minimum()).distinctBy { it.key }
    }

    fun offlinePlan() = OfflinePlan(if (settings.offlineDays == 0) 0 else offlineDays(settings.offlineDays), wanted().size)

    /** So viele Texte fehlen noch auf dem Handy. */
    var offlineLeft by mutableStateOf(0); private set

    /** Holt die Texte der letzten Tage auf das Handy und wirft ältere weg. */
    private fun keepOffline() {
        offline?.cancel()
        val days = settings.offlineDays
        val cutoff = if (days == 0) Long.MAX_VALUE else System.currentTimeMillis() - days * 86_400_000L
        val owners = accounts.map { it.email }
        val minimum = minimum()
        val wanted = wanted()
        offline = io(spinner = false) {
            net { store.pruneBodies(cutoff, owners, minimum) }
            val missing = net { wanted.filterNot(store::hasBody) }
            offlineLeft = missing.size
            try {
                // Je Ordner in Paketen: der Ordner wird nur einmal geöffnet statt für jede Mail
                for ((from, group) in missing.groupBy { it.account to it.box }) {
                    for (part in group.chunked(20)) {
                        val found = mutableListOf<Pair<String, Verdict>>()
                        val done = runCatching {
                            net {
                                MailClient.bodies(acc(from.first), from.second, part.map { it.uid }) { uid, body ->
                                    val mail = part.first { it.uid == uid }
                                    store.saveBody(mail, body)
                                    found += judge(mail, body)
                                }
                            }
                        }
                        keepWarnings(found)
                        // Ohne Netz hier aufhören; beim nächsten Laden geht es weiter
                        if (done.isFailure) return@io
                        offlineLeft = (offlineLeft - part.size).coerceAtLeast(0)
                    }
                }
            } finally {
                offlineLeft = 0
            }
        }
    }

    private fun remember(key: String, body: Body) {
        (mails.firstOrNull { it.key == key } ?: boxMails.firstOrNull { it.key == key } ?: results.firstOrNull { it.key == key })
            ?.let { mail ->
                // Die Prüfung langer Texte darf die Oberfläche nicht anhalten
                viewModelScope.launch { keepWarnings(listOf(withContext(Dispatchers.Default) { judge(mail, body) })) }
            }
        bodies = (bodies - key + (key to body)).entries.toList().takeLast(30).associate { it.toPair() }
    }

    fun body(mail: Mail) = bodies[mail.key]

    /** Nur für die Demo-Ansicht im Debug-Build. */
    fun preload(mail: Mail, body: Body) = remember(mail.key, body)

    fun addAccount(a: Account) = io(quiet = false) {
        net { MailClient.check(a) }
        accounts = accounts.filterNot { it.email.equals(a.email, true) } + a
        store.saveAccounts(accounts)
        home()
        loading?.cancel()
        refresh()
    }

    /** Reihenfolge in Menü und Einstellungen. */
    fun moveAccount(a: Account, step: Int) {
        val from = accounts.indexOfFirst { it.email == a.email }
        val to = from + step
        if (from < 0 || to !in accounts.indices) return
        accounts = accounts.toMutableList().apply { add(to, removeAt(from)) }
        store.saveAccounts(accounts)
    }

    fun removeAccount(a: Account) {
        accounts = accounts - a
        store.saveAccounts(accounts)
        assistant.clearChats()
        mails = mails.filterNot { it.account == a.email }
        val snapshot = mails
        val owners = accounts.map { it.email }
        offline?.cancel()
        io(spinner = false) { net { store.cacheMails(snapshot); store.pruneBodies(0, owners); MailClient.disconnect() } }
        if (account == a.email) account = null
        if (accounts.isEmpty()) home()
    }

    fun openBox(box: Mailbox) {
        if (box == Mailbox.INBOX) return home()
        go(Screen.BoxView(box))
        loadBox(box)
    }

    /** Konten, bei denen im offenen Ordner nichts Älteres mehr kommt. */
    private var boxDone by mutableStateOf(setOf<String>())
    private var boxJob: Job? = null
    var loadingBox by mutableStateOf(false); private set

    /** Ordner wie Spam kommen in Stücken: erst das Neueste, Älteres beim Weiterblättern. */
    /** Für die Anzeige im Ordner: lädt er noch, oder warum ist er leer geblieben? */
    var boxLoading by mutableStateOf(false); private set
    var boxError by mutableStateOf<String?>(null); private set

    fun loadBox(box: Mailbox) {
        boxJob?.cancel()
        boxDone = emptySet()
        boxMails = emptyList()
        boxError = null
        boxLoading = true
        boxJob = io {
            for (a in targets()) {
                try {
                    val page = net { MailClient.load(a, box, limit = BOX_PAGE) }
                    addToBox(page)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    boxDone = boxDone + a.email
                    boxError = friendly("${a.email}: ${e.message}")
                    fail("${a.email}: ${e.message}")
                }
            }
            boxLoading = false
        }
    }

    fun loadOlderBox(box: Mailbox) {
        if (boxJob?.isActive == true) return
        val open = targets().filter { it.email !in boxDone }
        if (open.isEmpty()) return
        loadingBox = true
        boxJob = io(spinner = false) {
            try {
                for (a in open) {
                    val oldest = boxMails.filter { it.account == a.email }.minOfOrNull { it.uid }
                    val page = if (oldest == null) emptyList() else try {
                        net { MailClient.loadOlder(a, oldest, BOX_PAGE, box) }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        note("${a.email}: ${e.message}")
                        emptyList()
                    }
                    if (page.isEmpty()) boxDone = boxDone + a.email else addToBox(page)
                }
            } finally {
                loadingBox = false
            }
        }
    }

    private fun addToBox(page: List<Mail>) {
        boxMails = (boxMails + page.filterNot { it.key in gone }).distinctBy { it.key }.sortedByDescending { it.date }
    }

    fun offlineUsage() = store.textUsage()

    init {
        de.nico.mail.settings.infrastructure.CrashLog.take(getApplication())?.let {
            note("Die App ist beim letzten Mal abgestürzt. Zum Weitergeben gedrückt halten und kopieren:\n$it")
        }
    }

    /** Ändert sich, wenn eine neue Sperrliste da ist. */
    val verdictStamp get() = blocklist

    /** KI auf dem Gerät; ohne passendes Modell bleibt alles davon unsichtbar. */
    val assistant = de.nico.mail.ui.ai.Assistant(viewModelScope, store.chats) { store.chats = it }.also { ai ->
        ai.check()
        ai.contacts = { contacts() }
        ai.ownName = { answers["name"].orEmpty() }
        ai.awaitForeground = { while (!inForeground()) kotlinx.coroutines.delay(1000) }
        ai.onAnswer = { question ->
            val watching = inForeground() && stack.last().screen == Screen.Chat
            if (!watching) {
                if (inForeground()) notice = "Die KI-Antwort ist da"
                AnswerNotification.show(getApplication(), question)
            }
        }
    }

    private fun inForeground() = android.app.ActivityManager.RunningAppProcessInfo()
        .also(android.app.ActivityManager::getMyMemoryState).importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

    fun openPrepared(p: de.nico.mail.ai.domain.Prepared, reply: Boolean) {
        // Schon einmal gesichert: nach dem Senden muss der Entwurf wieder weg
        if (p.edited != null) uploaded += p.id
        go(
            Screen.Compose(
                if (p.to.isEmpty()) "" else "${p.to.trim().trimEnd(',')}, ",
                if (reply && p.edited == null) p.replySubject else p.subject,
                p.edited ?: (p.body + if (reply) p.quote else ""),
                p.account, wish = p.wish, cc = p.cc, draft = p.id, full = p.edited != null,
            ),
        )
    }

    /** Was die KI nachschlagen darf: nur unverdächtige Mails, nur lesend. */
    fun agentData() = de.nico.mail.ai.domain.Agent.Data(
        mails.filter {
            it.fromAddress.lowercase() !in settings.blocked &&
                verdict(it).risk == de.nico.mail.security.domain.Risk.NONE
        },
        { if (Rules.relevant(settings.rules, it)) "Relevant" else it.category },
        ::savedText, System.currentTimeMillis(), ::fullText,
        ::searchAgentMails,
    )

    /** Holt nur Treffer-Kopfzeilen nach; Mailtexte werden erst für die ausgewählten Quellen geladen. */
    private suspend fun searchAgentMails(term: String, since: Long, until: Long?, limit: Int): List<Mail> {
        val query = when {
            term.startsWith(Agent.FROM) -> SearchQuery(from = term.removePrefix(Agent.FROM), since = since, until = until ?: 0L)
            else -> when (term) {
            "__UNREAD__" -> SearchQuery(unread = true, since = since, until = until ?: 0L)
            "__ATTACHMENTS__" -> SearchQuery(attachment = true, since = since, until = until ?: 0L)
            else -> SearchQuery(text = term, since = since, until = until ?: 0L)
            }
        }
        // Alle Konten gleichzeitig
        val found = kotlinx.coroutines.coroutineScope {
            targets().map { a ->
                async {
                    val ids = linkedMapOf<Mailbox, MutableList<Long>>()
                    net {
                        MailClient.searchIds(a, query) { box, uids ->
                            ids.getOrPut(box) { mutableListOf() }.addAll(uids.take((limit + 2) / 3))
                        }
                    }
                    ids.flatMap { (box, matches) -> matches.chunked(100).flatMap { page -> net { MailClient.byUids(a, box, page) } } }
                }
            }.map { it.await() }.flatten()
        }
        return found.distinctBy { it.key }.filter {
            it.key !in gone && it.fromAddress.lowercase() !in settings.blocked &&
                it.date >= since && (until == null || it.date < until) &&
                verdict(it).risk == de.nico.mail.security.domain.Risk.NONE
        }
    }

    private suspend fun fullText(mail: Mail): String = savedText(mail).ifBlank {
        runCatching { net { MailClient.body(acc(mail.account), mail.box, mail.uid, markRead = false) } }.getOrNull()
            ?.let { b -> b.text.ifBlank { MailClient.stripHtml(b.html.orEmpty()) }.take(4000) }.orEmpty()
    }

    fun openAssistant() {
        if (accounts.isNotEmpty() && stack.last().screen != Screen.Chat) go(Screen.Chat)
    }

    /** Text einer offline gespeicherten Mail, sonst leer; für Fragen an die KI. */
    fun savedText(mail: Mail): String = (bodies[mail.key] ?: store.savedBody(mail))?.let { b -> b.text.ifBlank { MailClient.stripHtml(b.html.orEmpty()) } }.orEmpty().take(4000)

    /** Stand des Update-Knopfs. */
    data class Update(val text: String, val release: Release? = null, val percent: Int? = null, val busy: Boolean = false)

    var update by mutableStateOf(Update("Tippen, um nachzusehen")); private set

    fun checkUpdate() {
        if (update.busy) return
        update = Update("Sehe nach …", busy = true)
        viewModelScope.launch {
            update = try {
                val release = net { Updater.latest() }
                val context = getApplication<Application>()
                val mine = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
                when {
                    release == null -> Update("Noch nichts veröffentlicht")
                    release.build <= mine -> Update("Du hast die neueste Version")
                    else -> Update("Build ${release.build} ist da · ${formatSize(release.size)} · tippen zum Installieren", release)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Update("Ging nicht: ${friendly(e.message)}")
            }
        }
    }

    fun installUpdate() {
        val release = update.release ?: return
        if (update.busy) return
        update = update.copy(text = "Lade …", percent = 0, busy = true)
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val file = net { Updater.download(context, release) { p -> update = update.copy(text = "Lade … $p %", percent = p) } }
                update = Update("Geladen · tippen zum erneuten Installieren", release)
                Updater.install(context, file)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                update = Update("Ging nicht: ${friendly(e.message)} · tippen für neuen Versuch", release)
            }
        }
    }

    fun headers(mail: Mail, use: (String) -> Unit) = io(spinner = false) {
        use(net { MailClient.headers(acc(mail.account), mail.box, mail.uid) })
    }

    // Suche: Treffer laufen seitenweise in Sortierrichtung ein, damit unten angehängt wird statt dazwischen

    private val searcher = SearchService(
        onPage = { page -> fromServer += page.map(::identity); addResults(page) },
        nothingShown = { results.isEmpty() },
        visible = { it.key !in gone && it.fromAddress.lowercase() !in settings.blocked },
        problem = ::note,
        trace = ::trace,
    )

    /** Ablauf der letzten Suche mit Zeit seit dem Start, für die Debug-Ansicht. */
    var searchSteps by mutableStateOf(listOf<Pair<Long, String>>()); private set
    private var searchStarted = 0L
    private fun trace(text: String) {
        searchSteps = (searchSteps + (System.currentTimeMillis() - searchStarted to text)).takeLast(200)
    }
    /** Steigt, wenn sich ändert, was das Gerät über die Treffer weiß. */
    var indexVersion by mutableIntStateOf(0); private set

    /** Was der Anbieter selbst gefunden hat; er durchsucht den ganzen Text und gilt als genau. */
    private val fromServer = mutableSetOf<Triple<String, Long, String>>()
    private fun identity(m: Mail) = Triple(m.account, m.date, m.subject)

    private fun matches(mail: Mail): List<MailIndex.Match> {
        val query = lastQuery?.first ?: return emptyList()
        return indexed[mail.key]?.let { MailIndex.explain(query, it) }.orEmpty()
    }

    /** Nur wegen eines ähnlichen Worts gefunden? */
    fun fuzzy(mail: Mail) = identity(mail) !in fromServer && matches(mail).any { it.fuzzy }

    /** Kurze Begründung eines Treffers für die Debug-Ansicht. */
    fun why(mail: Mail): String {
        val source = if (identity(mail) in fromServer) "Anbieter" else "nur Handy"
        val words = matches(mail).joinToString(" · ") {
            when {
                it.found == null -> "„${it.typed}“: nicht in Absender, Betreff, Vorschau"
                it.fuzzy -> "„${it.typed}“ ≈ „${it.found}“ (${it.field})"
                else -> "„${it.typed}“ in „${it.found}“ (${it.field})"
            }
        }
        return "$source · ${words.ifEmpty { "nur Filter, kein Suchwort" }}"
    }

    private var searchJob: Job? = null
    private var lastQuery: Pair<SearchQuery, Boolean>? = null
    var searching by mutableStateOf(false); private set
    /** So viele Treffer werden angezeigt, bis man "Mehr" wählt. */
    var shown by mutableIntStateOf(RESULT_STEP)
    var sort by mutableStateOf(SortMode.NEWEST)

    /** Worte der Mails auf dem Gerät; bleibt für die nächste Suche im Speicher. */
    private val indexed = java.util.concurrent.ConcurrentHashMap<String, IndexedMail>()
    private var index: MailIndex? = null

    private fun buildIndex(mails: List<Mail>, bodies: Boolean = true): MailIndex {
        indexed.keys.retainAll(mails.mapTo(HashSet()) { it.key })
        return MailIndex(mails.map { m ->
            val known = indexed[m.key]
            // Kam inzwischen der Offline-Text dazu, die Mail neu aufnehmen
            if (known != null && (known.full || !bodies || !store.hasBody(m))) known else {
                val body = if (bodies) store.savedBody(m) else null
                val text = body?.let { it.text.ifBlank { IndexedMail.plain(it.html.orEmpty()) } }
                IndexedMail.of(m, text).also { indexed[m.key] = it }
            }
        })
    }

    fun search(query: SearchQuery) {
        val oldestFirst = sort == SortMode.OLDEST
        // Zurück aus einer Mail: Ergebnisse behalten
        val key = query to oldestFirst
        if (key == lastQuery) return
        lastQuery = key
        searchJob?.cancel()
        searcher.clear()
        fromServer.clear()
        searchStarted = System.currentTimeMillis()
        searchSteps = emptyList()
        trace("Start: " + listOf("Suchwort" to query.text, "Von" to query.from, "Betreff" to query.subject, "Text" to query.body)
            .filter { it.second.isNotBlank() }.joinToString { "${it.first} „${it.second}“" }.ifEmpty { "nur Filter" })
        // Ohne Eingabe erscheint alles: erst das Geladene, dann Archiv und Gesendet vom Server
        // Schon Gefundenes behalten, soweit es noch passt
        val known = index?.search(query).orEmpty()
        results = (visibleMails + results).filter { (query.matchesLocally(it) || it.key in known && query.accepts(it)) && it.key !in gone }
            .distinctBy { Triple(it.account, it.date, it.subject) }.sortedByDescending { it.date }
        shown = RESULT_STEP
        searching = true
        searchJob = viewModelScope.launch {
            // Zuerst das Gerät: auch Offline-Texte, mit verziehenen Tippfehlern
            if (!query.isEmpty) {
                val mails = visibleMails
                // Erst Absender, Betreff, Vorschau: das ist sofort da. Danach die offline gespeicherten Texte.
                for (bodies in listOf(false, true)) {
                    val fresh = withContext(Dispatchers.Default) { buildIndex(mails, bodies) }
                    index = fresh
                    val hits = fresh.search(query).orEmpty()
                    addResults(mails.filter { it.key in hits && query.accepts(it) && it.key !in gone })
                    indexVersion++
                    trace("Gerät (${if (bodies) "mit Mailtexten" else "Kopfzeilen"}): ${hits.size} von ${mails.size} Mails")
                }
            }
            // Erst suchen, wenn kurz nicht mehr getippt wird
            if (!query.isEmpty) delay(350)
            try {
                searcher.start(targets(), query, oldestFirst)
                trace("Fertig: ${results.size} Mails")
            } finally {
                if (lastQuery == key) searching = false
            }
        }
    }

    private fun addResults(page: List<Mail>) {
        // Gmail führt dieselbe Mail in mehreren Ordnern
        if (page.isNotEmpty()) results = (results + page).distinctBy { Triple(it.account, it.date, it.subject) }.sortedByDescending { it.date }
    }

    val hasMoreResults get() = searching || searcher.hasMore

    fun searchMore() {
        val key = lastQuery ?: return
        if (searching || !searcher.hasMore) return
        searching = true
        searchJob = viewModelScope.launch {
            try {
                searcher.more(key.first, key.second)
            } finally {
                if (lastQuery == key) searching = false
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
        if (to == Mailbox.SPAM) noteSpam(moving.filter { m -> spamMarks.none { it.date == m.date && it.subject == m.subject && it.kind == "Spam" } }, "Spam")
        else if (to == Mailbox.INBOX) forgetSpam(moving.filter { it.box == Mailbox.SPAM })
        val keys = moving.map { it.key }.toSet()
        io(spinner = false) { net { moving.forEach(store::forgetBody) } }
        val before = Triple(mails, boxMails, results)
        gone += keys
        held += keys
        // Sofort festhalten: beendet Android die App, wird es beim nächsten Start nachgeholt
        store.pending = store.pending + moving.map { PendingMove(it.account, it.box, it.uid, to) }
        mails = mails.filterNot { it.key in keys }
        boxMails = boxMails.filterNot { it.key in keys }
        results = results.filterNot { it.key in keys }
        selected = emptySet()
        saveCache()
        fun revert() {
            gone -= keys
            held -= keys
            store.pending = store.pending.filterNot { it.key in keys }
            mails = (mails + before.first.filter { it.key in keys }).sortedByDescending { it.date }
            boxMails = (boxMails + before.second.filter { it.key in keys }).sortedByDescending { it.date }
            results = (results + before.third.filter { it.key in keys }).sortedByDescending { it.date }
            saveCache()
        }
        val hurry = CompletableDeferred<Unit>()
        waiting += hurry
        lateinit var job: Job
        job = viewModelScope.launch {
            withTimeoutOrNull(2500) { hurry.await() }
            waiting -= hurry
            held -= keys
            if (undo?.job === job) undo = null
            flushPending()
            if (to == Mailbox.INBOX) refresh()
        }
        val what = if (moving.size == 1) "Mail" else "${moving.size} Mails"
        undo = Undo("$what → ${to.label}", moving, job, ::revert)
    }

    /** Die App geht in den Hintergrund: nicht länger auf "Rückgängig" warten. */
    fun flush() {
        waiting.toList().forEach { it.complete(Unit) }
        // Beim Verlassen sofort speichern, nicht erst nach der Wartezeit
        if (caching?.isActive == true) {
            caching?.cancel()
            viewModelScope.launch { writeCache() }
        }
    }

    private suspend fun flushPending() = sending.withLock {
        val due = store.pending.filterNot { it.key in held }
        due.groupBy { Triple(it.account, it.box, it.to) }.forEach { (group, moves) ->
            val (email, box, to) = group
            val keys = moves.map { it.key }.toSet()
            fun forget() {
                store.pending = store.pending.filterNot { it.key in keys }
            }
            val a = accounts.firstOrNull { it.email == email }
            if (a == null) {
                forget()
                return@forEach
            }
            try {
                net { MailClient.move(a, box, moves.map { it.uid }, to) }
                forget()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val tries = moves.minOf { it.tries } + 1
                // Ohne Netz bleibt es vorgemerkt; lehnt der Server dauerhaft ab, kommt die Mail zurück
                if (e is javax.mail.MessagingException && tries < 5) {
                    store.pending = store.pending.map { if (it.key in keys) it.copy(tries = tries) else it }
                    note("$email: Verschieben wird nachgeholt. ${friendly(e.message)}")
                } else {
                    forget()
                    gone -= keys
                    fail("$email: Verschieben nach ${to.label} ging nicht. ${friendly(e.message)}")
                }
            }
        }
    }

    fun undoMove() {
        undo?.let {
            it.job.cancel()
            it.revert()
        }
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
        fetch(mail)
    }

    /** Text der geöffneten Mail holen; auch für "Erneut versuchen". */
    fun fetch(mail: Mail) {
        io {
            // Offline gespeichert: sofort zeigen, "gelesen" wird wie gewohnt nachgezogen
            val saved = net { store.savedBody(mail) }
            if (saved != null) {
                remember(mail.key, saved)
                if (mail.unread) markRead(listOf(mail), true)
                return@io
            }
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

    /** Fortschritt laufender Anhang-Downloads von 0 bis 1. */
    val downloads = mutableStateMapOf<String, Float>()

    private suspend fun download(mail: Mail, a: Attachment): ByteArray {
        val id = "${mail.key}/${a.index}"
        downloads[id] = 0f
        // Die Serverangabe zählt die Kodierung mit, der Anhang selbst ist rund ein Viertel kleiner
        val expected = (a.size * 0.73f).coerceAtLeast(1f)
        return try {
            net {
                MailClient.attachmentBytes(acc(mail.account), mail.box, mail.uid, a.index) { read ->
                    downloads[id] = (read / expected).coerceAtMost(0.97f)
                }
            }
        } finally {
            downloads.remove(id)
        }
    }

    fun attachment(mail: Mail, a: Attachment, use: (ByteArray) -> Unit) = io(spinner = false, quiet = false) {
        // Ein zweiter Tipp, während er noch lädt, startet nichts Neues
        if ("${mail.key}/${a.index}" !in downloads) use(download(mail, a))
    }

    fun exportOriginal(mail: Mail) = io {
        net {
            saveToDownloads(getApplication(), exports.originalName(mail), "message/rfc822") {
                MailClient.writeOriginal(acc(mail.account), mail.box, mail.uid, it)
            }
        }
        notice = "In Downloads gespeichert"
    }

    /** Den ganzen Text einer gekürzt angezeigten Mail als Textdatei speichern. */
    fun saveFullText(mail: Mail) = io(quiet = false) {
        net {
            saveToDownloads(getApplication(), exports.originalName(mail).removeSuffix(".eml") + ".txt", "text/plain") {
                MailClient.writeText(acc(mail.account), mail.box, mail.uid, it)
            }
        }
        notice = "In Downloads gespeichert"
    }

    /** Baut die Anzeigeseite für den ganzen Text im Cache; nach dem Schließen wird sie gelöscht. */
    suspend fun fullText(mail: Mail, dark: Boolean): java.io.File? {
        val dir = fullTextDir()
        val raw = java.io.File(dir, "text.txt")
        val page = java.io.File(dir, "text.html")
        try {
            net {
                dir.deleteRecursively()
                dir.mkdirs()
                raw.outputStream().buffered().use { MailClient.writeText(acc(mail.account), mail.box, mail.uid, it) }
                raw.reader().use { text -> page.bufferedWriter().use { FullText.page(text, it, dark) } }
                raw.delete()
            }
            return page
        } catch (e: kotlinx.coroutines.CancellationException) {
            dir.deleteRecursively()
            throw e
        } catch (e: Exception) {
            dir.deleteRecursively()
            return null
        }
    }

    private fun fullTextDir() = java.io.File(getApplication<Application>().cacheDir, "fulltext")

    fun dropFullText() { fullTextDir().deleteRecursively() }

    /** Baut die eigenständige HTML-Fassung; [use] bekommt Dateinamen und Inhalt. */
    fun exportHtml(mail: Mail, extension: String, use: (String, String) -> Unit) = io {
        val body = bodies[mail.key] ?: net { MailClient.body(acc(mail.account), mail.box, mail.uid, markRead = false) }
        // Spam wird wie in der App nur als reiner Text ausgegeben
        val trusted = mail.box != Mailbox.SPAM && verdict(mail).risk == Risk.NONE
        val document = exports.document(mail, body, trusted, extension)
        use(document.name, document.html)
    }

    fun saveHtml(name: String, html: String) = io {
        net { saveToDownloads(getApplication(), name, "text/html", html.toByteArray()) }
        notice = "In Downloads gespeichert"
    }

    fun saveAll(mail: Mail, list: List<Attachment>) = io(spinner = false, quiet = false) {
        list.forEach { a ->
            val bytes = download(mail, a)
            net { saveToDownloads(getApplication(), a.name, a.type, bytes) }
        }
        notice = "In Downloads gespeichert"
    }

    private var recipients = store.recipients()

    /** Wem man schreiben kann: zuerst die oft Angeschriebenen, dann die Absender. */
    fun contacts(): List<Contact> {
        val now = System.currentTimeMillis()
        val names = mails.associate { it.fromAddress.lowercase() to it.from }
        val written = recipients.entries.sortedByDescending { Recipients.score(it.value, now) }.map { it.key }
        val senders = mails.map { it.fromAddress.lowercase() }
        val own = accounts.map { it.email.lowercase() }.toSet()
        return (written + senders).distinct().filter { '@' in it && it !in own }.map { a ->
            val automatic = a !in recipients && (a.startsWith("noreply") || a.startsWith("no-reply") || mails.any { it.bulk && it.fromAddress.equals(a, true) })
            Contact(names[a].orEmpty().trim('"', '\'').takeIf { !it.equals(a, true) }.orEmpty(), a, automatic)
        }
    }

    /** Gemerkte Antworten für das Vorschreiben; bleiben verschlüsselt auf dem Handy. */
    var answers: Map<String, String>
        get() = store.answers
        set(value) { store.answers = value }

    var templates: List<Draft.Own>
        get() = store.templates
        set(value) { store.templates = value }

    fun suggestRecipients(field: String): List<String> {
        if (Recipients.typing(field).isEmpty()) return emptyList()
        val senders = mails.asSequence().filter { !it.bulk && "noreply" !in it.fromAddress && "no-reply" !in it.fromAddress }
            .map { it.fromAddress.lowercase() }.distinct().toList()
        return Recipients.suggest(recipients, senders, field, System.currentTimeMillis())
    }

    /** Ein Entwurf nach dem anderen, damit beim Ersetzen keine Doppel entstehen. */
    private val drafting = kotlinx.coroutines.sync.Mutex()
    private val uploaded = mutableSetOf<String>()

    fun send(from: String, out: Outgoing, draft: String = "", replaces: Long = 0, sent: () -> Unit = {}) = io {
        net { MailClient.send(acc(from), out) }
        sent()
        recipients = Recipients.add(recipients, "${out.to},${out.cc},${out.bcc}", System.currentTimeMillis())
        store.saveRecipients(recipients)
        notice = "Gesendet"
        back()
        dropDraft(from, draft, replaces)
    }

    /** Entwurf sichern, ohne zu fragen. Bis der Server ihn hat, liegt der Text zusätzlich auf dem Handy. */
    fun keepDraft(from: String, out: Outgoing, id: String, replaces: Long = 0) {
        store.pendingDrafts = store.pendingDrafts + (id to PendingDraft(from, out.to, out.cc, out.bcc, out.subject, out.text, replaces))
        io(spinner = false) {
            drafting.withLock {
                // Inzwischen gesendet oder verworfen
                if (id !in store.pendingDrafts) return@withLock
                try {
                    net { MailClient.saveDraft(acc(from), out, id, replaces) }
                    uploaded += id
                    store.pendingDrafts = store.pendingDrafts - id
                    notice = "In Entwürfe gespeichert"
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    fail("Entwurf noch nicht hochgeladen. Der Text bleibt auf dem Handy" + if (out.files.isEmpty()) "." else ", ohne Anhänge.")
                }
            }
        }
    }

    /** Nach dem Senden oder Verwerfen: den selbst gesicherten Entwurf wieder entfernen. */
    fun dropDraft(from: String, id: String, replaces: Long = 0) {
        if (id.isEmpty()) return
        store.pendingDrafts = store.pendingDrafts - id
        io(spinner = false, quiet = true) {
            drafting.withLock { if (id in uploaded || replaces > 0) net { MailClient.dropDraft(acc(from), id, replaces) } }
        }
    }

    init {
        // Was beim letzten Mal nicht hochkam
        store.pendingDrafts.forEach { (id, d) ->
            if (accounts.any { it.email == d.from }) keepDraft(d.from, Outgoing(d.to, d.cc, d.bcc, d.subject, d.text, emptyList()), id, d.replaces)
        }
    }

    fun unsubscribe(mail: Mail, header: String, oneClick: Boolean, openUrl: (String) -> Unit) = io {
        val account = acc(mail.account)
        when (val result = net { unsubscriber.run(account, header, oneClick) }) {
            Unsubscribed.Done -> { notice = "Abgemeldet"; rememberUnsubscribed(mail) }
            Unsubscribed.MailSent -> { notice = "Abmeldung per Mail geschickt"; rememberUnsubscribed(mail) }
            is Unsubscribed.Browser -> openUrl(result.url)
            Unsubscribed.Unavailable -> fail("Diese Mail bietet keine sichere Abmeldung an")
        }
    }

    private fun rememberUnsubscribed(mail: Mail) = saveSettings(
        settings.copy(unsubscribed = settings.unsubscribed + (mail.fromAddress.lowercase() to maxOf(mail.date, System.currentTimeMillis()))),
    )

    /** Schon abgemeldet und seither keine neue Mail von dort. */
    fun unsubscribedFrom(mail: Mail) = mail.date <= (settings.unsubscribed[mail.fromAddress.lowercase()] ?: 0)

    /** Worauf die oberste Suche gerade nach Absender filtert. */
    /** Welche Seite unten zuletzt gewählt war, damit die Pille herübergleitet. */
    var lastCalendar = false
    var searchSender by mutableStateOf("")
    /** Die offene Suche soll auf diesen Absender umschalten. */
    var senderRequest by mutableStateOf<String?>(null)

    fun filteredBy(address: String) = stack.any { it.screen is Screen.Search } && searchSender.equals(address, true)

    fun moreFrom(address: String) {
        selected = emptySet()
        val at = stack.indexOfLast { it.screen is Screen.Search }
        if (settings.replaceSearch && at >= 0) {
            stack = stack.take(at + 1)
            senderRequest = address
        } else go(Screen.Search(address))
    }

    /** Absender mit nutzbarer Abmeldung; nur für diese erscheint der Knopf. */
    val unsubscribable = mutableStateMapOf<String, Boolean>()

    fun checkUnsubscribe(mail: Mail) {
        val sender = mail.fromAddress.lowercase()
        if (!mail.bulk || sender in unsubscribable) return
        unsubscribable[sender] = false
        io(spinner = false) {
            val header = net { MailClient.unsubscribeHeader(acc(mail.account), mail.box, mail.uid) }
            unsubscribable[sender] = Unsubscribe.https(header) != null || Unsubscribe.mailto(header) != null
        }
    }

    /** Aufräum-Zentrale: braucht die Kopfzeilen der neuesten Mail des Absenders. */
    fun unsubscribeSender(mail: Mail, openUrl: (String) -> Unit) = io {
        val body = net { MailClient.body(acc(mail.account), mail.box, mail.uid, markRead = false) }
        val header = body.unsubscribe
        if (header == null) fail("Dieser Absender bietet keine Abmeldung an")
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
        // Vertrauen hebt auch eine Blockade auf und holt die geladenen Mails aus dem Spam-Ordner
        if (trusted) move(boxMails.filter { it.box == Mailbox.SPAM && it.fromAddress.equals(a, true) }, Mailbox.INBOX)
        saveSettings(settings.copy(trusted = if (trusted) settings.trusted + a else settings.trusted - a,
            blocked = if (trusted) settings.blocked - a else settings.blocked,
            suspects = if (trusted) settings.suspects - a else settings.suspects))
    }

    fun suspect(address: String, on: Boolean) {
        val a = address.lowercase()
        saveSettings(settings.copy(suspects = if (on) settings.suspects + a else settings.suspects - a,
            trusted = if (on) settings.trusted - a else settings.trusted))
    }

    var spamMarks by mutableStateOf(store.spamMarks); private set

    /** Merkt sich von Hand Eingestuftes, damit man es gesammelt ansehen und die Filter verbessern kann. */
    fun noteSpam(list: List<Mail>, kind: String) {
        val new = list.map { m ->
            val seen = verdict(m).reasons + signals(m).filter { it.hit }.map { it.title }
            SpamMark(m.account, m.fromAddress, m.subject, m.date, kind, seen.distinct())
        }
        saveMarks(spamMarks.filterNot { old -> new.any { it.date == old.date && it.subject == old.subject } } + new)
    }

    private fun confirmedSpam(mail: Mail) = spamMarks.any {
        it.kind == "Spam" && it.date == mail.date && it.account == mail.account && it.subject == mail.subject && it.address == mail.fromAddress
    }

    fun forgetSpam(list: List<Mail>) = saveMarks(spamMarks.filterNot { old -> list.any { it.date == old.date && it.subject == old.subject } })

    private fun saveMarks(list: List<SpamMark>) {
        if (list == spamMarks) return
        spamMarks = list
        store.spamMarks = list
    }

    fun exportSpam() = io(quiet = false) {
        val marks = spamMarks
        var missing = 0
        val zip = net {
            val bytes = java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(bytes).use { out ->
                val report = StringBuilder()
                marks.forEachIndexed { i, mark ->
                    val raw = runCatching { MailClient.original(acc(mark.account), mark.address, mark.date, mark.subject) }.getOrNull()
                    if (raw == null) missing++
                    else {
                        out.putNextEntry(java.util.zip.ZipEntry("${i + 1}.eml"))
                        out.write(raw)
                        out.closeEntry()
                    }
                    report.append("${i + 1}. ${mark.kind}\nVon: ${mark.address}\nBetreff: ${mark.subject}\n")
                    report.append("Prüfung sah: ${mark.seen.joinToString("; ").ifEmpty { "nichts" }}\n")
                    if (raw == null) report.append("(Original nicht mehr gefunden)\n")
                    report.append('\n')
                }
                out.putNextEntry(java.util.zip.ZipEntry("bericht.txt"))
                out.write(report.toString().toByteArray())
                out.closeEntry()
            }
            bytes.toByteArray()
        }
        net { saveToDownloads(getApplication(), "spam-beispiele.zip", "application/zip", zip) }
        notice = if (missing == 0) "spam-beispiele.zip liegt in Downloads" else "In Downloads gespeichert, $missing ohne Original"
    }

    fun unblock(address: String) {
        saveSettings(settings.copy(blocked = settings.blocked - address.lowercase()))
        notice = "Absender freigegeben"
    }

    fun block(mail: Mail) {
        val a = mail.fromAddress.lowercase()
        noteSpam(listOf(mail), "Blockiert")
        saveSettings(settings.copy(blocked = settings.blocked + a, trusted = settings.trusted - a))
        move(listOf(mail), Mailbox.SPAM)
    }

    // Konfiguration

    fun saveSettings(s: Settings) {
        val notificationsChanged = s.notifications != settings.notifications
        val pushChanged = notificationsChanged || s.push != settings.push
        val checkChanged = s.spamCheck != settings.spamCheck
        settings = s
        if (checkChanged) updateBlocklist()
        val offlineChanged = s.offlineDays != store.settings().offlineDays || s.offlineMin != store.settings().offlineMin
        store.saveSettings(s)
        if (offlineChanged) keepOffline()
        store.configChanged = System.currentTimeMillis()
        if (notificationsChanged) NewMailWorker.schedule(getApplication(), s.notifications)
        if (pushChanged) PushService.apply(getApplication(), s.notifications && s.push)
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

    /** Datei für den Abgleich wählen: neu angelegt ([adopt] = false) oder eine vorhandene übernehmen. */
    fun setSyncFile(file: android.net.Uri, adopt: Boolean) {
        runCatching { FileSync.keep(getApplication(), file) }
            .onFailure { return fail("Auf diese Datei gibt es keinen dauerhaften Zugriff") }
        store.syncFile = file.toString()
        store.syncAdopt = adopt
        syncEnabled = true
        sync()
    }

    fun stopSync() {
        syncJob?.cancel()
        store.syncFile = null
        syncEnabled = false
    }

    fun sync(quiet: Boolean = false) {
        val file = store.syncFile?.let(android.net.Uri::parse) ?: return
        syncJob?.cancel()
        syncJob = io(spinner = !quiet) {
            // Beim Tippen (z. B. Signatur) nicht nach jedem Zeichen schreiben
            if (quiet) delay(1500)
            syncLock.withLock {
                val local = JSONObject().put("changed", store.configChanged)
                    .put("folders", Config.json(folders)).put("settings", Config.json(settings))
                val adopt = store.syncAdopt
                val remote = net {
                    val (step, remote) = FileSync.decide(FileSync.read(getApplication(), file), store.configChanged, adopt)
                    if (step == FileSync.Step.WRITE) FileSync.write(getApplication(), file, local)
                    remote
                }
                if (remote != null) apply(remote)
                if (adopt) store.syncAdopt = false
            }
            if (!quiet) notice = "Synchronisiert"
        }
    }

    private fun apply(remote: JSONObject) {
        // Erst alles lesen, dann übernehmen: eine kaputte Datei ändert nichts
        val newFolders = Config.folders(remote.getJSONArray("folders"))
        val newSettings = Config.settings(remote.getJSONObject("settings"))
        saveSettings(newSettings)
        saveFolders(newFolders)
        store.configChanged = remote.getLong("changed")
    }

    companion object {
        const val OFFLINE_MAX = 300
    }
}
