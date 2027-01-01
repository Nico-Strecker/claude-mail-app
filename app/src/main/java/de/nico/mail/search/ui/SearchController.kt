package de.nico.mail.search.ui

import de.nico.mail.search.domain.IndexedMail
import de.nico.mail.search.domain.MailIndex
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.SearchQuery
import de.nico.mail.core.storage.Store
import de.nico.mail.search.data.SearchService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RESULT_STEP = 1000

/** Zustand und Ablauf der Suche: zuerst das Gerät, dann der Anbieter. */
class SearchController(
    private val scope: CoroutineScope,
    private val store: Store,
    private val visible: () -> List<Mail>,
    /** Verschoben oder blockiert. */
    private val hidden: (Mail) -> Boolean,
    private val moved: (Mail) -> Boolean,
    private val targets: () -> List<Account>,
    private val oldestFirst: () -> Boolean,
    private val problem: (String) -> Unit,
) {
    var results by mutableStateOf(listOf<Mail>()); private set

    /** Verschieben und Gelesen wirken auch auf die Treffer. */
    fun change(how: (List<Mail>) -> List<Mail>) {
        results = how(results)
    }

    private val searcher = SearchService(
        onPage = { page -> fromServer += page.map(::identity); addResults(page) },
        nothingShown = { results.isEmpty() },
        visible = { !hidden(it) },
        problem = problem,
        trace = ::trace,
    )

    /** Ablauf der letzten Suche mit Zeit seit dem Start, für die Debug-Ansicht. */
    var steps by mutableStateOf(listOf<Pair<Long, String>>()); private set
    private var searchStarted = 0L
    private fun trace(text: String) {
        steps = (steps + (System.currentTimeMillis() - searchStarted to text)).takeLast(200)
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

    /** Die nächste Suche fragt frisch nach, auch mit gleichem Begriff. */
    fun forget() {
        lastQuery = null
    }
    var searching by mutableStateOf(false); private set
    /** So viele Treffer werden angezeigt, bis man "Mehr" wählt. */
    var shown by mutableIntStateOf(RESULT_STEP)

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
        val oldestFirst = oldestFirst()
        // Zurück aus einer Mail: Ergebnisse behalten
        val key = query to oldestFirst
        if (key == lastQuery) return
        lastQuery = key
        searchJob?.cancel()
        searcher.clear()
        fromServer.clear()
        searchStarted = System.currentTimeMillis()
        steps = emptyList()
        trace("Start: " + listOf("Suchwort" to query.text, "Von" to query.from, "Betreff" to query.subject, "Text" to query.body)
            .filter { it.second.isNotBlank() }.joinToString { "${it.first} „${it.second}“" }.ifEmpty { "nur Filter" })
        // Ohne Eingabe erscheint alles: erst das Geladene, dann Archiv und Gesendet vom Server
        // Schon Gefundenes behalten, soweit es noch passt
        val known = index?.search(query).orEmpty()
        results = (visible() + results).filter { (query.matchesLocally(it) || it.key in known && query.accepts(it)) && !moved(it) }
            .distinctBy { Triple(it.account, it.date, it.subject) }.sortedByDescending { it.date }
        shown = RESULT_STEP
        searching = true
        searchJob = scope.launch {
            // Zuerst das Gerät: auch Offline-Texte, mit verziehenen Tippfehlern
            if (!query.isEmpty) {
                val mails = visible()
                // Erst Absender, Betreff, Vorschau: das ist sofort da. Danach die offline gespeicherten Texte.
                for (bodies in listOf(false, true)) {
                    val fresh = withContext(Dispatchers.Default) { buildIndex(mails, bodies) }
                    index = fresh
                    val hits = fresh.search(query).orEmpty()
                    addResults(mails.filter { it.key in hits && query.accepts(it) && !moved(it) })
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

    val hasMore get() = searching || searcher.hasMore

    fun more() {
        val key = lastQuery ?: return
        if (searching || !searcher.hasMore) return
        searching = true
        searchJob = scope.launch {
            try {
                searcher.more(key.first, key.second)
            } finally {
                if (lastQuery == key) searching = false
            }
        }
    }
}
