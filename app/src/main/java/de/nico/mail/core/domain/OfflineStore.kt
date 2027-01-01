package de.nico.mail.core.domain

import de.nico.mail.core.model.Body
import de.nico.mail.core.model.Mail

/** Was der Offline-Vorrat vom Speicher braucht. */
interface OfflineStore {
    fun hasBody(m: Mail): Boolean
    fun saveBody(m: Mail, b: Body)
    fun pruneBodies(cutoff: Long, accounts: List<String>, keep: List<Mail> = emptyList())
}
