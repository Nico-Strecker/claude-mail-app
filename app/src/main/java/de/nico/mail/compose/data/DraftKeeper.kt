package de.nico.mail.compose.data

import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Outgoing
import de.nico.mail.core.network.MailClient
import de.nico.mail.core.storage.PendingDraft
import de.nico.mail.core.storage.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Sichert Entwürfe beim Server. Bis er sie hat, liegt der Text zusätzlich verschlüsselt auf dem Handy. */
class DraftKeeper(private val store: Store) {
    /** Ein Entwurf nach dem anderen, damit beim Ersetzen keine Doppel entstehen. */
    private val turn = Mutex()
    private val uploaded = mutableSetOf<String>()

    fun leftovers() = store.pendingDrafts

    fun remember(from: String, out: Outgoing, id: String, replaces: Long) {
        store.pendingDrafts = store.pendingDrafts + (id to PendingDraft(from, out.to, out.cc, out.bcc, out.subject, out.text, replaces))
    }

    /** false, wenn er inzwischen gesendet oder verworfen wurde. */
    suspend fun upload(account: Account, out: Outgoing, id: String, replaces: Long): Boolean = turn.withLock {
        if (id !in store.pendingDrafts) return@withLock false
        withContext(Dispatchers.IO) { MailClient.saveDraft(account, out, id, replaces) }
        uploaded += id
        store.pendingDrafts = store.pendingDrafts - id
        true
    }

    /** Liegt schon beim Server, etwa aus einem früheren Lauf. */
    fun known(id: String) {
        uploaded += id
    }

    fun forget(id: String) {
        store.pendingDrafts = store.pendingDrafts - id
    }

    suspend fun drop(account: Account, id: String, replaces: Long) = turn.withLock {
        if (id in uploaded || replaces > 0) withContext(Dispatchers.IO) { MailClient.dropDraft(account, id, replaces) }
    }
}
