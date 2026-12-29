package de.nico.mail.ai.infrastructure

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import com.google.mlkit.genai.common.GenAiException
import de.nico.mail.settings.infrastructure.CrashLog

/** Das Sprachmodell, das Android selbst mitbringt (AICore, Gemini Nano). Rechnet auf dem Gerät. */
object OnDeviceAi {
    enum class State { NONE, DOWNLOADABLE, LOADING, READY }

    private val model by lazy { Generation.getClient() }

    /** NONE auf allen Geräten ohne passendes Modell; dann zeigt die App nichts davon. */
    suspend fun state(): State = try {
        when (model.checkStatus()) {
            FeatureStatus.AVAILABLE -> State.READY
            FeatureStatus.DOWNLOADABLE -> State.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> State.LOADING
            else -> State.NONE
        }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Throwable) {
        State.NONE
    }

    /** Lädt das Modell einmalig; meldet die bisher geladenen Bytes. */
    suspend fun download(progress: (Long) -> Unit) {
        model.download().collect { status ->
            when (status) {
                is DownloadStatus.DownloadProgress -> progress(status.totalBytesDownloaded)
                is DownloadStatus.DownloadFailed -> throw status.e
                else -> {}
            }
        }
    }

    /** Wird von der gerade laufenden Anfrage gesetzt, damit ein verirrter Fehler bei ihr ankommt. */
    @Volatile private var waiting: CompletableDeferred<String>? = null

    init {
        // Die Bibliothek wirft Ablehnungen teils in ihrem eigenen Thread; das darf die App nicht beenden
        CrashLog.survive = { error ->
            val ours = generateSequence(error) { it.cause }.take(5).any { it is GenAiException }
            if (ours) waiting?.completeExceptionally(error)
            ours
        }
    }

    /** Lehnt Android ab, weil die App nicht vorn ist? */
    fun background(error: Throwable) = generateSequence(error) { it.cause }.take(5)
        .any { it is GenAiException && it.errorCode == GenAiException.ErrorCode.BACKGROUND_USE_BLOCKED }

    private val calls = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Die ganze Antwort auf einmal; Fehler kommen als Ausnahme beim Aufrufer an. */
    suspend fun answer(prompt: String): String {
        val result = CompletableDeferred<String>()
        waiting = result
        val call = calls.launch {
            try {
                result.complete(model.generateContent(prompt).candidates.firstOrNull()?.text.orEmpty())
            } catch (e: Throwable) {
                result.completeExceptionally(e)
            }
        }
        return try {
            withTimeout(60_000) { result.await() }
        } finally {
            call.cancel()
        }
    }
}
