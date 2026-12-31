package de.nico.mail.inbox.data

import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.model.PendingMove
import de.nico.mail.core.network.MailClient
import de.nico.mail.core.storage.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Vorgemerkte Verschiebungen. Sie stehen sofort im Speicher, damit sie einen Abbruch der App überleben, und
 * gehen erst zum Server, wenn die Zeit für „Rückgängig“ um ist.
 */
class MoveQueue(private val store: Store) {
    private val held = mutableSetOf<String>()
    private val turn = Mutex()

    fun hold(keys: Set<String>) {
        held += keys
    }

    fun release(keys: Set<String>) {
        held -= keys
    }

    fun add(moves: List<PendingMove>) {
        store.pending = store.pending + moves
    }

    /** Rückgängig: gar nicht erst ausführen. */
    fun cancel(keys: Set<String>) {
        held -= keys
        store.pending = store.pending.filterNot { it.key in keys }
    }

    suspend fun flush(
        account: (String) -> Account?,
        later: (email: String, error: String?) -> Unit,
        gaveUp: (email: String, to: Mailbox, keys: Set<String>, error: String?) -> Unit,
    ) = turn.withLock {
        val due = store.pending.filterNot { it.key in held }
        due.groupBy { Triple(it.account, it.box, it.to) }.forEach { (group, moves) ->
            val (email, box, to) = group
            val keys = moves.map { it.key }.toSet()
            fun forget() {
                store.pending = store.pending.filterNot { it.key in keys }
            }
            val a = account(email)
            if (a == null) {
                forget()
                return@forEach
            }
            try {
                withContext(Dispatchers.IO) { MailClient.move(a, box, moves.map { it.uid }, to) }
                forget()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val tries = moves.minOf { it.tries } + 1
                // Ohne Netz bleibt es vorgemerkt; lehnt der Server dauerhaft ab, kommt die Mail zurück
                if (e is javax.mail.MessagingException && tries < 5) {
                    store.pending = store.pending.map { if (it.key in keys) it.copy(tries = tries) else it }
                    later(email, e.message)
                } else {
                    forget()
                    gaveUp(email, to, keys, e.message)
                }
            }
        }
    }
}
