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

    /** [prompts] vom vollständigen zum sparsamsten: lehnt Android einen ab, kommt der nächste. */
    fun summarize(prompts: List<String>) {
        val period = days
        ask(prompts) { text -> summaries = summaries + (period to text) }
    }

    fun question(question: String, prompts: List<String>) {
        val at = chat.size
        chat += Exchange(question, "")
        ask(prompts) { text -> if (at < chat.size) chat[at] = Exchange(question, text) }
    }

    private fun ask(prompts: List<String>, show: (String) -> Unit) {
        job?.cancel()
        thinking = true
        problem = null
        job = scope.launch {
            var failure: Throwable? = null
            for (prompt in prompts) {
                try {
                    show(Prompts.tidy(OnDeviceAi.answer(prompt)))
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
            failure?.let {
                val text = "Android hat diese Anfrage nicht beantwortet. Das passiert, wenn die Inhaltsprüfung des Modells anschlägt oder zu viel auf einmal gefragt wurde."
                problem = "$text (${it.message.orEmpty().take(100)})"
                show("Keine Antwort erhalten.")
            }
            thinking = false
        }
    }

    private suspend fun run(block: suspend () -> Unit) = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Throwable) {
        problem = "Das Modell ließ sich nicht laden. (${e.message.orEmpty().take(120)})"
    }

    companion object {
        /** Nur für die Bilder aus dem Debug-Build, wo es kein echtes Modell gibt. */
        var demoSummary: String? = null
    }
}
