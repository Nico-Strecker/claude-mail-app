package de.nico.mail.ai.domain

import de.nico.mail.core.model.Mail
/** Ein Schritt für die Debug-Ansicht: was getan wurde und wie lange nach der Frage. */
data class Trace(val kind: String, val text: String, val ms: Long)

/** Schreibt mit, was die KI zu einer Frage tut: Werkzeuge, Anfragen an das Modell und dessen Antworten. */
class Recorder(private val clock: () -> Long = System::currentTimeMillis) {
    private val start = clock()
    private val list = mutableListOf<Trace>()
    val entries: List<Trace> get() = synchronized(list) { list.toList() }

    fun add(kind: String, text: String) {
        synchronized(list) { if (list.size < MAX_ENTRIES) list += Trace(kind, text.take(MAX_TEXT), clock() - start) }
    }

    private suspend fun <T> logged(kind: String, block: suspend () -> T): T = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        if (e is kotlinx.coroutines.TimeoutCancellationException) add("Fehler", "$kind: Zeit abgelaufen")
        throw e
    } catch (e: Throwable) {
        add("Fehler", "$kind: ${e.javaClass.simpleName} ${e.message.orEmpty()}")
        throw e
    }

    fun model(call: suspend (String) -> String): suspend (String) -> String = { prompt ->
        add("An die KI", prompt)
        logged("KI") { call(prompt) }.also { add("Antwort der KI", it.ifBlank { "(leer)" }) }
    }

    fun data(data: Agent.Data): Agent.Data = data.copy(
        search = { term, since, until, limit ->
            val label = term.replace(Agent.FROM, "Absender: ")
            add("Werkzeug: Postfach durchsuchen", label.ifBlank { "(alle Mails im Zeitraum)" })
            logged("Suche") { data.search(term, since, until, limit) }.also { hits ->
                add("Ergebnis der Suche", "$label → ${hits.size} Treffer" + hits.take(5).joinToString("") { "\n• ${it.from}: ${it.subject}" })
            }
        },
        load = { mail ->
            add("Werkzeug: Mail lesen", "${mail.from}: ${mail.subject}")
            logged("Mail lesen") { data.load(mail) }.also { add("Mail gelesen", "${it.length} Zeichen") }
        },
    )

    private companion object {
        const val MAX_ENTRIES = 80
        const val MAX_TEXT = 4000
    }
}
