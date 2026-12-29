package de.nico.mail.ui.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.nico.mail.ai.domain.Prompts
import de.nico.mail.ai.infrastructure.OnDeviceAi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Zustand des KI-Überblicks. */
class Assistant(private val scope: CoroutineScope) {
    var state by mutableStateOf(OnDeviceAi.State.NONE); private set
    var days by mutableStateOf(1); private set

    /** Zusammenfassung je Zeitraum (Tage), damit sie beim Zurückkommen noch da ist. */
    var summaries by mutableStateOf(mapOf<Int, String>()); private set
    var thinking by mutableStateOf(false); private set
    var problem by mutableStateOf<String?>(null); private set
    var loaded by mutableStateOf(0L); private set

    data class Exchange(val question: String, val answer: String)
    val chat = mutableStateListOf<Exchange>()

    private var job: Job? = null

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
        thinking = false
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

    fun summarize(prompt: String) {
        val period = days
        ask(prompt) { text -> summaries = summaries + (period to text) }
    }

    fun question(question: String, prompt: String) {
        chat += Exchange(question, "")
        val at = chat.lastIndex
        ask(prompt) { text -> if (at < chat.size) chat[at] = Exchange(question, text) }
    }

    private fun ask(prompt: String, show: (String) -> Unit) {
        job?.cancel()
        thinking = true
        problem = null
        job = scope.launch {
            val answer = StringBuilder()
            run {
                OnDeviceAi.answer(prompt).collect {
                    answer.append(it)
                    show(Prompts.tidy(answer.toString()))
                }
            }
            thinking = false
        }
    }

    private suspend fun run(block: suspend () -> Unit) = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Throwable) {
        // Auch Fehler aus der Bibliothek selbst sollen die App nicht beenden
        // Android begrenzt, wie viel eine App am Stück fragen darf
        problem = "Das Modell konnte gerade nicht antworten. Versuch es gleich noch einmal. (${e.message.orEmpty().take(120)})"
    }

    companion object {
        /** Nur für die Bilder aus dem Debug-Build, wo es kein echtes Modell gibt. */
        var demoSummary: String? = null
    }
}
