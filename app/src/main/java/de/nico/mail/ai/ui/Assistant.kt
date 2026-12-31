package de.nico.mail.ai.ui

import de.nico.mail.core.model.Mail
import de.nico.mail.ai.domain.Draft
import de.nico.mail.core.domain.Addresses
import de.nico.mail.core.domain.Contact
import de.nico.mail.ai.domain.Replies
import de.nico.mail.ai.domain.Prepared
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.nico.mail.ai.domain.Agent
import de.nico.mail.ai.domain.Chat
import de.nico.mail.ai.domain.Exchange
import de.nico.mail.ai.domain.Prompts
import de.nico.mail.ai.data.OnDeviceAi
import de.nico.mail.ai.domain.Recorder
import de.nico.mail.ai.domain.Tools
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
    /** Die eigenen gemerkten Angaben, etwa der Name für die Unterschrift. */
    var ownName: () -> String = { "" }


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

    /** Nach dem Weiterschreiben oder Senden den Stand im Chat nachziehen. */
    fun update(id: String, change: (Prepared) -> Prepared) {
        if (chats.none { c -> c.exchanges.any { it.draft?.id == id } }) return
        chats = chats.map { c -> c.copy(exchanges = c.exchanges.map { e -> if (e.draft?.id != id) e else e.copy(draft = change(e.draft)) }) }
        save(chats)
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
        // Solange eine Rückfrage offen ist, gehört der bisherige Auftrag dazu
        val before = chats.first { it.id == id }.exchanges.dropLast(1)
        val asked = before.takeLastWhile { it.used == ASKING }
        val last = before.lastOrNull()
        asking = scope.launch {
            val recorded = log.model(::model)
            fun finish(text: String, used: String, sources: List<Mail> = emptyList(), draft: Prepared? = null, choices: List<String> = emptyList()) {
                log.add("Fertig", used)
                put(id, at, Exchange(question, text, used = used, sources = sources, trace = log.entries, draft = draft, choices = choices))
                save(chats)
                onAnswer(question)
            }
            fun step(text: String) {
                log.add("Schritt", text)
                put(id, at, Exchange(question, step = text, trace = log.entries))
            }
            fun ready(draft: Prepared, used: String, sources: List<Mail> = emptyList(), note: String = "") = finish(
                "Die E-Mail ist bereit.$note\n\nAn: ${draft.to.ifEmpty { "noch offen" }}\nBetreff: ${draft.subject}\n\n${draft.body}",
                used, sources, draft,
            )
            fun askRecipient(draft: Prepared, who: String, matches: List<Contact>, sources: List<Mail> = emptyList()) = finish(
                if (matches.isEmpty()) "An wen soll die Mail gehen?" + (if (who.isEmpty()) "" else " Zu „$who“ habe ich keine Adresse.") + " Schreib mir Name oder Adresse."
                else "Welche Adresse meinst du?",
                ASK_TO, sources, draft, matches.map { it.address } + NO_RECIPIENT,
            )

            /** Antwort auf genau diese Mail schreiben. */
            suspend fun reply(wish: String, mail: Mail, facts: String) {
                step("Schreibe die Antwort …")
                val text = data.load(mail).ifBlank { mail.preview }
                val excerpt = "Von ${mail.from} am ${day(mail.date)}, Betreff: ${mail.subject}\n" + Agent.passages(text, Agent.content(wish).map { it.take(6) }, 1600)
                val prompt = Replies.writePrompt(wish, excerpt, ownName())
                val written = Tools.written(ask(prompt, recorded))
                    ?: Tools.written(ask("$prompt\nHalte dich genau an BETREFF: und TEXT: und lass keine Lücken.", recorded))
                when (written) {
                    null -> finish("Die KI hat keinen brauchbaren Text geliefert. Sag genauer, was du antworten willst.", "Antwort nicht geschrieben", listOf(mail))
                    is Tools.Written.Question -> finish(written.text, ASK_REPLY, listOf(mail))
                    is Tools.Written.Mail -> ready(
                        Prepared(newId(), wish, mail.fromAddress, written.subject, written.body, mail.account, Replies.quote(mail, text), Replies.subject(mail)),
                        "Antwort vorbereitet, noch nicht gesendet", listOf(mail),
                        (if (facts.isEmpty()) "" else "\nGelesen: $facts") +
                            (if (Regex("(?i)no-?reply|do-?not-?reply").containsMatchIn(mail.fromAddress)) "\nAchtung: Das ist eine automatische Adresse." else ""),
                    )
                }
            }

            // Zuerst offene Rückfragen
            val open = last?.draft
            if (last?.used == ASK_TO && open != null) {
                val address = Regex("[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}.-]+\\.\\p{L}{2,}").find(question)?.value
                val hits = if (address != null || question.split(' ').size > 4) emptyList() else Addresses.find(contacts(), question)
                val mine = open.copy(id = newId())
                when {
                    question == NO_RECIPIENT -> return@launch ready(mine, "Mail vorbereitet, ohne Empfänger")
                    address != null -> return@launch ready(mine.copy(to = address), "Mail vorbereitet, noch nicht gesendet")
                    hits.size == 1 -> return@launch ready(mine.copy(to = hits[0].address), "Mail vorbereitet, noch nicht gesendet")
                    hits.size > 1 -> return@launch askRecipient(mine, question, hits)
                }
            }
            val source = last?.sources?.firstOrNull()
            if (last?.used == ASK_CONDITION && source != null) {
                if (question == YES) return@launch reply("${last.question} (Die Person will trotzdem antworten.)", source, "")
                if (question == NO) return@launch finish("Okay, ich schreibe nichts.", "Nicht geschrieben")
            }
            if (last?.used == ASK_REPLY && source != null) return@launch reply("${last.question} (Rückfrage: ${last.answer} Antwort: $question)", source, "")

            val call = Tools.route(ask(Tools.routePrompt(question, asked.lastOrNull()?.answer.orEmpty()), recorded))
            log.add("Werkzeugaufruf", when (call) {
                Tools.Call.Mail -> "MAIL"
                is Tools.Call.Address -> "ADRESSE: ${call.name}"
                Tools.Call.Search -> "SUCHE"
                Tools.Call.Reply -> "ANTWORT"
            })
            if (call is Tools.Call.Address) {
                val hits = Addresses.find(contacts(), call.name)
                finish(
                    if (hits.isEmpty()) "Zu „${call.name}“ habe ich keine Adresse in den geladenen Mails."
                    else "Gefunden:\n" + hits.joinToString("\n") { (if (it.name.isEmpty()) "" else "${it.name}: ") + it.address + if (it.automatic) " (automatisch)" else "" },
                    "Adresse nachgeschlagen",
                )
                return@launch
            }
            if (call == Tools.Call.Reply) {
                step("Welche Mail ist gemeint? …")
                val found = log.data(context)
                val wanted = Replies.wanted(ask(Replies.findPrompt(question), recorded), question)
                step("Suche die Mail …")
                val since = found.now - 180L * 86_400_000
                val terms = listOfNotNull(wanted.sender.takeIf { it.isNotEmpty() }?.let { Agent.FROM + it.lowercase() }) + wanted.topic
                val hits = terms.flatMap {
                    try {
                        found.search(it, since, null, 45)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        emptyList()
                    }
                }
                val candidates = Replies.rank(found.mails + hits, wanted, found.text)
                if (candidates.isEmpty()) return@launch finish("Ich habe keine passende Mail gefunden. Nenne Absender oder Betreff.", "Keine Mail gefunden")
                for (mail in candidates) {
                    step("Lese die Mail von ${mail.from.take(30)} …")
                    val text = found.load(mail).ifBlank { mail.preview }
                    val excerpt = "Von ${mail.from} am ${day(mail.date)}, Betreff: ${mail.subject}\n" +
                        Agent.passages(text, (Agent.content(question) + wanted.topic).map { it.take(6) }, 1600)
                    val judged = Replies.judgement(ask(Replies.judgePrompt(question, excerpt, day(found.now)), recorded))
                    if (!judged.fits) continue
                    if (judged.condition == Replies.Condition.NONE || judged.condition == Replies.Condition.MET) return@launch reply(question, mail, judged.facts)
                    return@launch finish(
                        (if (judged.condition == Replies.Condition.NOT_MET) "Deine Bedingung ist nicht erfüllt." else "Ich kann deine Bedingung nicht sicher prüfen.") +
                            (if (judged.facts.isEmpty()) "" else "\nGelesen: ${judged.facts}") + "\nSoll ich trotzdem antworten?",
                        ASK_CONDITION, listOf(mail), choices = listOf(YES, NO),
                    )
                }
                return@launch finish("Ich bin nicht sicher, welche Mail du meinst. Am nächsten kommen diese. Nenne Absender oder Betreff genauer.", "Mail nicht eindeutig", candidates)
            }
            if (call == Tools.Call.Mail) {
                put(id, at, Exchange(question, step = "Schreibe die Mail …", trace = log.entries))
                val wish = (asked.map { "${it.question} (Rückfrage: ${it.answer})" } + question).joinToString(" ")
                val prompt = Tools.mailPrompt(wish, ownName())
                // Ein zweiter Versuch, falls die erste Antwort nicht brauchbar ist
                val mail = Tools.written(ask(prompt, recorded))
                    ?: Tools.written(ask("$prompt\nHalte dich genau an AN:, BETREFF: und TEXT: und lass keine Lücken.", recorded))
                when (mail) {
                    null -> finish("Die KI hat keinen brauchbaren Text geliefert. Beschreibe genauer, was in der Mail stehen soll.", "Mail nicht geschrieben")
                    is Tools.Written.Question -> finish(mail.text, ASKING)
                    is Tools.Written.Mail -> {
                        val (who, matches) = Tools.recipients(mail.who, wish, contacts())
                        val draft = Prepared(newId(), wish, matches.singleOrNull()?.address.orEmpty(), mail.subject, mail.body)
                        if (draft.to.isEmpty()) askRecipient(draft, who, matches) else ready(draft, "Mail vorbereitet, noch nicht gesendet")
                    }
                }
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
        private const val ASKING = "Rückfrage zur Mail"
        private const val ASK_TO = "Rückfrage zum Empfänger"
        private const val ASK_CONDITION = "Rückfrage zur Bedingung"
        private const val ASK_REPLY = "Rückfrage zur Antwort"
        private const val NO_RECIPIENT = "Ohne Empfänger"
        private const val YES = "Ja, trotzdem antworten"
        private const val NO = "Nein"
        private fun newId() = java.util.UUID.randomUUID().toString()
        private fun day(time: Long) = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.GERMANY).format(java.util.Date(time))
        /** Nur für die Bilder aus dem Debug-Build, wo es kein echtes Modell gibt. */
        var demoSummary: String? = null
    }
}
