package de.nico.mail.email.application

import de.nico.mail.email.domain.Account
import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.Mailbox
import de.nico.mail.email.domain.SearchQuery
import de.nico.mail.email.infrastructure.MailClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SEARCH_PAGE = 30

/**
 * Suche über alle Konten und Ordner. Treffer kommen seitenweise in Sortierrichtung, damit unten
 * angehängt wird statt dazwischen. Die Rückrufe laufen im Aufrufer-Kontext (Oberfläche).
 */
class SearchService(
    private val onPage: (List<Mail>) -> Unit,
    private val nothingShown: () -> Boolean,
    /** Verschobene und blockierte Mails bleiben draußen. */
    private val visible: (Mail) -> Boolean,
    private val problem: (String) -> Unit,
    /** Ein Schritt des Suchlaufs, für die Debug-Ansicht. */
    private val trace: (String) -> Unit = {},
) {
    private class Source(val account: Account, val box: Mailbox, val ids: ArrayDeque<Long>) {
        val buffer = mutableListOf<Mail>()
        /** Bis zu diesem Datum ist der Ordner schon durchgesehen. */
        var edge: Long? = null
    }

    private val sources = mutableListOf<Source>()

    val hasMore get() = sources.any { it.ids.isNotEmpty() || it.buffer.isNotEmpty() }

    fun clear() = sources.clear()

    suspend fun start(accounts: List<Account>, query: SearchQuery, oldestFirst: Boolean) {
        val found = Channel<Source>(Channel.UNLIMITED)
        coroutineScope {
            val searches = accounts.map { a ->
                launch(Dispatchers.IO) {
                    try {
                        MailClient.searchIds(a, query) { box, ids ->
                            found.trySend(Source(a, box, ArrayDeque(if (oldestFirst) ids.reversed() else ids)))
                        }
                        withContext(Dispatchers.Main) { trace("${a.email}: alle Ordner durchsucht") }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            trace("${a.email}: Fehler – ${e.message}")
                            problem("${a.email}: ${e.message}")
                        }
                    }
                }
            }
            launch {
                searches.forEach { it.join() }
                found.close()
            }
            for (source in found) {
                sources += source
                trace("${source.account.email} · ${source.box.name}: ${source.ids.size} Treffer beim Anbieter")
                // Noch nichts zu sehen: die ersten Treffer sofort zeigen
                if (nothingShown()) {
                    fetch(source, query, oldestFirst)
                    onPage(source.buffer.toList())
                }
            }
        }
        more(query, oldestFirst)
    }

    /** Gibt nur frei, was kein anderer Ordner mehr überholen kann. */
    suspend fun more(query: SearchQuery, oldestFirst: Boolean) {
        var added = 0
        var rounds = 0
        sources.filter { it.edge == null }.forEach { fetch(it, query, oldestFirst) }
        while (added < 3 * SEARCH_PAGE && rounds++ < 20) {
            val open = sources.filter { it.ids.isNotEmpty() }
            val edges = open.mapNotNull { it.edge }
            val border = if (oldestFirst) edges.minOrNull() else edges.maxOrNull()
            val ready = sources.flatMap { s ->
                val (now, later) = s.buffer.partition { border == null || if (oldestFirst) it.date <= border else it.date >= border }
                s.buffer.clear()
                s.buffer += later
                now
            }
            onPage(ready)
            added += ready.size
            val blocking = open.firstOrNull { it.edge == border } ?: open.firstOrNull() ?: break
            fetch(blocking, query, oldestFirst)
        }
    }

    private suspend fun fetch(source: Source, query: SearchQuery, oldestFirst: Boolean) {
        if (source.ids.isEmpty()) return
        val ids = List(minOf(SEARCH_PAGE, source.ids.size)) { source.ids.removeFirst() }
        val page = try {
            withContext(Dispatchers.IO) { MailClient.byUids(source.account, source.box, ids) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem("${source.account.email}: ${e.message}")
            source.ids.clear()
            return
        }
        source.edge = if (oldestFirst) page.maxOfOrNull { it.date } else page.minOfOrNull { it.date }
        val kept = page.filter { query.accepts(it) && visible(it) }
        source.buffer += kept
        trace("${source.account.email} · ${source.box.name}: ${page.size} geholt, ${kept.size} passen")
    }
}
