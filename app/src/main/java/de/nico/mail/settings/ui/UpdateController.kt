package de.nico.mail.settings.ui

import de.nico.mail.core.domain.formatSize
import de.nico.mail.core.domain.friendly
import de.nico.mail.core.storage.Release
import de.nico.mail.core.storage.Updater
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Stand des Update-Knopfs. */
data class Update(val text: String, val release: Release? = null, val percent: Int? = null, val busy: Boolean = false)

/** Nach einer neuen Version sehen und sie installieren. */
class UpdateController(private val scope: CoroutineScope, private val context: Application) {
    var state by mutableStateOf(Update("Tippen, um nachzusehen")); private set

    fun check() {
        if (state.busy) return
        state = Update("Sehe nach …", busy = true)
        scope.launch {
            state = try {
                val release = withContext(Dispatchers.IO) { Updater.latest() }
                val mine = PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
                when {
                    release == null -> Update("Noch nichts veröffentlicht")
                    release.build <= mine -> Update("Du hast die neueste Version")
                    else -> Update("Build ${release.build} ist da · ${formatSize(release.size)} · tippen zum Installieren", release)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Update("Ging nicht: ${friendly(e.message)}")
            }
        }
    }

    fun install() {
        val release = state.release ?: return
        if (state.busy) return
        state = state.copy(text = "Lade …", percent = 0, busy = true)
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { Updater.download(context, release) { p -> state = state.copy(text = "Lade … $p %", percent = p) } }
                state = Update("Geladen · tippen zum erneuten Installieren", release)
                Updater.install(context, file)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                state = Update("Ging nicht: ${friendly(e.message)} · tippen für neuen Versuch", release)
            }
        }
    }
}
