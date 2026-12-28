package de.nico.mail.email.application

import de.nico.mail.email.domain.Account
import de.nico.mail.email.domain.Mail
import de.nico.mail.email.domain.Mailbox
import de.nico.mail.email.domain.SearchQuery
import de.nico.mail.email.domain.SearchStage
import de.nico.mail.email.infrastructure.MailClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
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
) {
    private class Source(val account: Account, val box: Mailbox, val ids: ArrayDeque<Long>) {
        val buffer = mutableListOf<Mail>()
        /** Bis zu diesem Datum ist der Ordner schon durchgesehen. */
        var edge: Long? = null
    }

    private val sources = mutableListOf<Source>()

    val hasMore get() = sources.any { it.ids.isNotEmpty() || it.buffer.isNotEmpty() }

    fun clear() = sources.clear()

    /** Was die Suchläufe melden: Treffer eines Ordners oder eine abgeschlossene Stufe. */
    private sealed interface Event {
        class Hits(val source: Source) : Event
        class Done(val stages: Int) : Event
    }

    /** [onStage] meldet, wie viele Stufen bei allen Konten durch sind. */
    suspend fun start(accounts: List<Account>, query: SearchQuery, oldestFirst: Boolean, onStage: (Int) -> Unit) {
        val stages: List<SearchStage?> = if (query.text.isBlank()) listOf(null) else SearchStage.entries
        val events = Channel<Event>(Channel.UNLIMITED)
        /** Ein Treffer aus einer früheren Stufe wird nicht noch einmal geladen. */
        val known = HashSet<Triple<String, Mailbox, Long>>()
        coroutineScope {
            val done = IntArray(accounts.size)
            var reported = 0
            fun report(account: Int, count: Int) = synchronized(done) {
                done[account] = count
                val all = done.min()
                if (all > reported) {
                    reported = all
                    events.trySend(Event.Done(all))
                }
            }
            val searches = accounts.mapIndexed { i, a ->
                launch(Dispatchers.IO) {
                    try {
                        stages.forEachIndexed { n, stage ->
                            MailClient.searchIds(a, query, stage) { box, ids ->
                                events.trySend(Event.Hits(Source(a, box, ArrayDeque(if (oldestFirst) ids.reversed() else ids))))
                            }
                            ensureActive()
                            report(i, n + 1)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) { problem("${a.email}: ${e.message}") }
                        report(i, stages.size)
                    }
                }
            }
            launch {
                searches.forEach { it.join() }
                events.close()
            }
            for (event in events) when (event) {
                is Event.Hits -> {
                    val source = event.source
                    source.ids.removeAll { !known.add(Triple(source.account.email, source.box, it)) }
                    if (source.ids.isEmpty()) continue
                    sources += source
                    // Noch nichts zu sehen: die ersten Treffer sofort zeigen
                    if (nothingShown()) {
                        fetch(source, query, oldestFirst)
                        onPage(source.buffer.toList())
                    }
                }
                // Die Treffer dieser Stufe zeigen, während die nächste noch sucht
                is Event.Done -> {
                    onStage(event.stages)
                    if (event.stages < stages.size) more(query, oldestFirst)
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
        source.buffer += page.filter { query.accepts(it) && visible(it) }
    }
}
