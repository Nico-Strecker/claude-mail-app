package de.nico.mail.ai.infrastructure

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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

    /** Die Antwort kommt in Stücken. */
    fun answer(prompt: String): Flow<String> = model.generateContentStream(prompt).map { it.candidates.firstOrNull()?.text.orEmpty() }
}
