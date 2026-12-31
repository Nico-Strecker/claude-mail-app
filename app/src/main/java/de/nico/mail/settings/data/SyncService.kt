package de.nico.mail.settings.data

import de.nico.mail.core.model.Folder
import de.nico.mail.core.model.Settings
import de.nico.mail.core.storage.Config
import de.nico.mail.core.storage.FileSync
import de.nico.mail.core.storage.Store
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Was in der Datei stand und jetzt gelten soll. */
class RemoteConfig(val folders: List<Folder>, val settings: Settings, val changed: Long)

/** Gleicht Einstellungen und Ordner über eine selbst gewählte Datei ab. */
class SyncService(private val context: Context, private val store: Store) {
    private val turn = Mutex()
    val enabled get() = store.syncFile != null

    /** false, wenn es auf die Datei keinen dauerhaften Zugriff gibt. */
    fun choose(file: Uri, adopt: Boolean): Boolean {
        if (runCatching { FileSync.keep(context, file) }.isFailure) return false
        store.syncFile = file.toString()
        store.syncAdopt = adopt
        return true
    }

    fun stop() {
        store.syncFile = null
    }

    /** [apply] bekommt den neueren Stand aus der Datei; sonst wird der eigene geschrieben. */
    suspend fun run(local: () -> Pair<List<Folder>, Settings>, apply: (RemoteConfig) -> Unit) {
        val file = store.syncFile?.let(Uri::parse) ?: return
        turn.withLock {
            val (folders, settings) = local()
            val mine = JSONObject().put("changed", store.configChanged)
                .put("folders", Config.json(folders)).put("settings", Config.json(settings))
            val adopt = store.syncAdopt
            val remote = withContext(Dispatchers.IO) {
                val (step, remote) = FileSync.decide(FileSync.read(context, file), store.configChanged, adopt)
                if (step == FileSync.Step.WRITE) FileSync.write(context, file, mine)
                remote
            }
            // Erst alles lesen, dann übernehmen: eine kaputte Datei ändert nichts
            if (remote != null) apply(RemoteConfig(Config.folders(remote.getJSONArray("folders")), Config.settings(remote.getJSONObject("settings")), remote.getLong("changed")))
            if (adopt) store.syncAdopt = false
        }
    }
}
