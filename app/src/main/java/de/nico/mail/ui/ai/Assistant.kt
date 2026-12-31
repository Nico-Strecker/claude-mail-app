package de.nico.mail.ui.ai

import de.nico.mail.ai.domain.Draft
import de.nico.mail.email.domain.Addresses
import de.nico.mail.email.domain.Contact
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.nico.mail.ai.domain.Agent
import de.nico.mail.ai.domain.Chat
import de.nico.mail.ai.domain.Exchange
import de.nico.mail.ai.domain.Prompts
import de.nico.mail.ai.domain.Recorder
import de.nico.mail.ai.infrastructure.OnDeviceAi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Zustand des KI-Überblicks. */
class Assistant(
    private val scope: CoroutineScope,
    saved: List<Chat> = emptyList(),
    private val save: (List<Chat>) -> Unit = {},
) {
    var state by mutableStateOf(OnDeviceAi.State.NONE); private set
    var days by mutableStateOf(1); private set

    /** Zusammenfassung je Zeitraum (Tage), damit sie beim Zurückkommen noch da ist. */
    var summaries by mutableStateOf(mapOf<Int, String>()); private set
    var summarizing by mutableStateOf(false); private set
    var problem by mutableStateOf<String?>(null); private set
    var loaded by mutableStateOf(0L); private set

    /** Alle Gespräche, das neueste zuletzt. */
    var chats by mutableStateOf(saved); private set
    var current by mutableStateOf(saved.lastOrNull()?.id ?: 0L); private set
    val chat get() = chats.firstOrNull { it.id == current }?.exchanges.orEmpty()

    fun open(id: Long) {
        current = id
    }

    /** Beginnt ein leeres Gespräch; es erscheint in der Liste mit der ersten Frage. */
    fun newChat() {
        current = 0L
    }

    fun delete(id: Long) {
        chats = chats.filterNot { it.id == id }
        if (current == id) current = chats.lastOrNull()?.id ?: 0L
        save(chats)
    }

    /** Etwa beim Entfernen eines Kontos: in den Antworten stehen Auszüge aus dessen Mails. */
    fun clearChats() {
        asking?.cancel()
        chats = emptyList()
        current = 0L
        save(chats)
    }

    private fun put(id: Long, at: Int, exchange: Exchange) {
        chats = chats.map { c -> if (c.id != id) c else c.copy(exchanges = c.exchanges.mapIndexed { i, old -> if (i == at) exchange else old }) }
    }

    /** Die Antwort ist da; wer woanders in der App ist, soll es erfahren. */
    var onAnswer: (String) -> Unit = {}

    /** Wartet, bis die App wieder vorn ist: im Hintergrund rechnet das Modell nicht. */
    var awaitForeground: suspend () -> Unit = {}

    var contacts: () -> List<Contact> = { emptyList() }
    var onWrite: (String) -> Unit = {}

    /** Eine einzelne Anfrage an das Modell; null, wenn keines da ist oder es nicht antwortet. */
    suspend fun ask(prompt: String): String? = ask(prompt, ::model)

    private suspend fun ask(prompt: String, call: suspend (String) -> String): String? {
        if (state != OnDeviceAi.State.READY) return null
        return try {
            call(prompt).ifBlank { null }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        }
    }

    /** Was ohne Modell und ohne Suche geht: eine Adresse nachschlagen oder das Vorschreiben öffnen. */
    private fun tool(question: String): String? {
        Addresses.asked(question)?.let { who ->
            val hits = Addresses.find(contacts(), who)
            if (hits.isEmpty()) return "Zu „$who“ habe ich keine Adresse in den geladenen Mails."
            return "Gefunden:\n" + hits.joinToString("\n") { (if (it.name.isEmpty()) "" else "${it.name}: ") + it.address + if (it.automatic) " (automatisch)" else "" }
        }
        if (!Draft.wanted(question)) return null
        onWrite(question)
        return "Ich habe die Mail für dich vorbereitet. Prüfe sie vor dem Senden."
    }

    private var job: Job? = null
    private var asking: Job? = null

    fun check() = scope.launch {
        val demo = demoSummary
        if (demo == null) state = OnDeviceAi.state()
        else {
            summaries = mapOf(1 to demo)
            state = OnDeviceAi.State.READY
        }
    }

    fun period(value: Int) {
        if (value == days) return
        job?.cancel()
        summarizing = false
        problem = null
        days = value
    }

    fun download() {
        if (state == OnDeviceAi.State.LOADING && job?.isActive == true) return
        state = OnDeviceAi.State.LOADING
        problem = null
        job = scope.launch {
            run { OnDeviceAi.download { loaded = it } }
            state = OnDeviceAi.state()
        }
    }

    private suspend fun model(prompt: String): String = try {
        OnDeviceAi.answer(prompt)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Throwable) {
        // Wurde die App gerade verlassen, nach der Rückkehr noch einmal versuchen
        if (OnDeviceAi.background(e)) {
            awaitForeground()
            OnDeviceAi.answer(prompt)
        } else throw e
    }

    /** [prompts] vom vollständigen zum sparsamsten: lehnt Android einen ab, kommt der nächste. */
    fun summarize(prompts: List<String>) {
        val period = days
        job?.cancel()
        summarizing = true
        problem = null
        job = scope.launch {
            var failure: Throwable? = null
            for (prompt in prompts) {
                try {
                    summaries = summaries + (period to Prompts.tidy(model(prompt)))
                    failure = null
                    break
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    failure = e
                    break
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    failure = e
                }
            }
            summarizing = false
            if (failure == null) onAnswer("Die Zusammenfassung ist da")
            else problem = "Android hat diese Anfrage nicht beantwortet. Das passiert, wenn die Inhaltsprüfung des Modells " +
                "anschlägt oder zu viel auf einmal gefragt wurde. (${failure.message.orEmpty().take(100)})"
        }
    }

    fun question(question: String, data: Agent.Data) {
        if (asking?.isActive == true) return
        val history = chat.filter { it.answer.isNotEmpty() }.map { it.question to it.answer }
        val context = data.copy(references = chat.lastOrNull()?.sources.orEmpty())
        val at = chat.size
        if (chats.none { it.id == current }) {
            current = System.currentTimeMillis()
            chats = (chats + Chat(current)).takeLast(MAX_CHATS)
        }
        val id = current
        chats = chats.map { if (it.id == id) it.copy(exchanges = it.exchanges + Exchange(question)) else it }
        val log = Recorder()
        log.add("Frage", question)
        tool(question)?.let {
            log.add(if (Addresses.asked(question) != null) "Werkzeug: Adresse suchen" else "Werkzeug: Mail vorschreiben", "Ohne KI erkannt\n$it")
            put(id, at, Exchange(question, it, trace = log.entries))
            save(chats)
            return
        }
        asking = scope.launch {
            val recorded = log.model(::model)
            if (Draft.maybe(question) && ask(Draft.intentPrompt(question), recorded)?.let(Draft::sends) == true) {
                log.add("Werkzeug: Mail vorschreiben", "Die KI hat den Schreibwunsch erkannt")
                put(id, at, Exchange(question, "Ich habe die Mail für dich vorbereitet. Prüfe sie vor dem Senden.", trace = log.entries))
                save(chats)
                onWrite(question)
                return@launch
            }
            val answer = try {
                log.add("Daten", "${context.mails.size} Mails sind für die KI sichtbar (nur unverdächtige)")
                Agent.run(question, history, log.data(context), recorded) { step ->
                    log.add("Schritt", step)
                    put(id, at, Exchange(question, step = step, trace = log.entries))
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                log.add("Fehler", "${e.javaClass.simpleName} ${e.message.orEmpty()}")
                Agent.Answer("Das hat nicht geklappt. (${e.message.orEmpty().take(100)})", "")
            }
            log.add("Fertig", answer.used.ifBlank { "Antwort angezeigt" })
            put(id, at, Exchange(question, answer.text, "", answer.used, answer.sources, log.entries))
            save(chats)
            onAnswer(question)
        }
    }

    /** Das Modell beantwortet immer nur eine Frage, egal in welchem Gespräch. */
    val answering get() = chats.any { it.exchanges.lastOrNull()?.answer?.isEmpty() == true }

    private suspend fun run(block: suspend () -> Unit) = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Throwable) {
        problem = "Das Modell ließ sich nicht laden. (${e.message.orEmpty().take(120)})"
    }

    companion object {
        private const val MAX_CHATS = 20
        /** Nur für die Bilder aus dem Debug-Build, wo es kein echtes Modell gibt. */
        var demoSummary: String? = null
    }
}
