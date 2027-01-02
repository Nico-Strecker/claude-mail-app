package de.nico.mail.settings.ui

import de.nico.mail.core.model.Folder
import de.nico.mail.core.model.Settings
import de.nico.mail.settings.data.RemoteConfig
import de.nico.mail.settings.data.SyncService
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

/** Wann abgeglichen wird; das Lesen und Schreiben der Datei macht [SyncService]. */
class SyncController(
    private val service: SyncService,
    private val run: (spinner: Boolean, block: suspend () -> Unit) -> Job,
    private val local: () -> Pair<List<Folder>, Settings>,
    private val adopt: (RemoteConfig) -> Unit,
    private val fail: (String?) -> Unit,
    private val done: () -> Unit,
) {
    var enabled by mutableStateOf(service.enabled); private set
    private var job: Job? = null

    fun choose(file: Uri, takeOver: Boolean) {
        if (!service.choose(file, takeOver)) return fail("Auf diese Datei gibt es keinen dauerhaften Zugriff")
        enabled = true
        sync()
    }

    fun stop() {
        job?.cancel()
        service.stop()
        enabled = false
    }

    fun sync(quiet: Boolean = false) {
        if (!service.enabled) return
        job?.cancel()
        job = run(!quiet) {
            // Beim Tippen (z. B. Signatur) nicht nach jedem Zeichen schreiben
            if (quiet) delay(1500)
            service.run(local, adopt)
            if (!quiet) done()
        }
    }
}
