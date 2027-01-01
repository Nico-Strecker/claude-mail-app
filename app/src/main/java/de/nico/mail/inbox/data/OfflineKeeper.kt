package de.nico.mail.inbox.data

import de.nico.mail.folders.domain.Rules
import de.nico.mail.core.domain.Verdict
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Body
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Settings
import de.nico.mail.core.network.MailClient
import de.nico.mail.core.domain.OfflineStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

private const val DAY = 86_400_000L

data class OfflinePlan(val days: Int, val total: Int)

/** Hält die Texte der letzten Tage auf dem Handy. */
class OfflineKeeper(private val store: OfflineStore) {
    companion object {
        /** Mehr Texte je Zeitraum werden nicht geladen. */
        const val MAX = 300
    }

    /** So viele Texte fehlen noch. */
    var left by mutableStateOf(0); private set
    private var job: Job? = null

    fun stop() {
        job?.cancel()
    }

    /** Wie viele Mails aus dem Zeitraum offline gehalten würden. */
    fun count(mails: List<Mail>, days: Int): Int {
        val cutoff = System.currentTimeMillis() - days * DAY
        return mails.count { it.date >= cutoff }.coerceAtMost(MAX)
    }

    fun plan(mails: List<Mail>, settings: Settings) =
        OfflinePlan(if (settings.offlineDays == 0) 0 else count(mails, settings.offlineDays), wanted(mails, settings).size)

    private fun minimum(mails: List<Mail>, settings: Settings) =
        mails.filter { Rules.relevant(settings.rules, it) }.take(settings.offlineMin)

    private fun wanted(mails: List<Mail>, settings: Settings): List<Mail> {
        val days = if (settings.offlineDays == 0) emptyList()
        else (System.currentTimeMillis() - settings.offlineDays * DAY).let { cutoff -> mails.filter { it.date >= cutoff }.take(MAX) }
        return (days + minimum(mails, settings)).distinctBy { it.key }
    }

    /** Holt fehlende Texte und wirft ältere weg; ein neuer Lauf ersetzt den alten. */
    fun keep(
        mails: List<Mail>,
        settings: Settings,
        accounts: List<Account>,
        run: (suspend () -> Unit) -> Job,
        judge: (Mail, Body) -> Pair<String, Verdict>,
        warn: (List<Pair<String, Verdict>>) -> Unit,
    ) {
        job?.cancel()
        val days = settings.offlineDays
        val cutoff = if (days == 0) Long.MAX_VALUE else System.currentTimeMillis() - days * DAY
        val owners = accounts.map { it.email }
        val minimum = minimum(mails, settings)
        val wanted = wanted(mails, settings)
        job = run job@{
            withContext(Dispatchers.IO) { store.pruneBodies(cutoff, owners, minimum) }
            val missing = withContext(Dispatchers.IO) { wanted.filterNot(store::hasBody) }
            left = missing.size
            try {
                // Je Ordner in Paketen: der Ordner wird nur einmal geöffnet statt für jede Mail
                for ((from, group) in missing.groupBy { it.account to it.box }) {
                    for (part in group.chunked(20)) {
                        val found = mutableListOf<Pair<String, Verdict>>()
                        val done = runCatching {
                            withContext(Dispatchers.IO) {
                                val account = accounts.firstOrNull { it.email == from.first } ?: error("Konto ${from.first} fehlt")
                                MailClient.bodies(account, from.second, part.map { it.uid }) { uid, body ->
                                    val mail = part.first { it.uid == uid }
                                    store.saveBody(mail, body)
                                    found += judge(mail, body)
                                }
                            }
                        }
                        warn(found)
                        // Ohne Netz hier aufhören; beim nächsten Laden geht es weiter
                        if (done.isFailure) return@job
                        left = (left - part.size).coerceAtLeast(0)
                    }
                }
            } finally {
                left = 0
            }
        }
    }
}
