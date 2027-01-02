package de.nico.mail.spam.domain

import de.nico.mail.core.domain.Verdict
import java.util.concurrent.ConcurrentHashMap

/**
 * Merkt sich Spam-Ergebnisse: die Liste fragt bei jedem Zeichnen, geprüft wird nur, wenn sich die
 * Grundlage einer Mail geändert hat. Aus jedem Thread aufrufbar.
 */
class VerdictCache {
    private val known = ConcurrentHashMap<String, Pair<Any, Verdict>>()

    fun get(key: String, basis: Any, check: () -> Verdict): Verdict {
        known[key]?.let { (old, verdict) -> if (old == basis) return verdict }
        return check().also { known[key] = basis to it }
    }
}
