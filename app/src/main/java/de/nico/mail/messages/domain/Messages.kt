package de.nico.mail.messages.domain

import de.nico.mail.core.domain.friendly
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Etwas ist schiefgelaufen; steht unter ⋮ › Meldungen. */
data class Problem(val text: String, val time: Long)

/** Meldungen, die nicht stören: Liste, Punkt am Menü und der kurze Hinweis. */
class Messages(private val now: () -> Long = System::currentTimeMillis) {
    var problems by mutableStateOf(listOf<Problem>()); private set
    var unseen by mutableStateOf(false)
    /** Kurzer Hinweis am unteren Rand, nur nach eigenen Aktionen; blockiert nichts. */
    var banner by mutableStateOf<String?>(null)

    private val hiccups = HashMap<String, Int>()

    /** Merken, ohne zu stören: Punkt am ⋮-Menü. */
    fun note(text: String?) {
        val shown = friendly(text)
        problems = (listOf(Problem(shown, now())) + problems.filterNot { it.text == shown }).take(30)
        // Ein paar Aussetzer im Netz sind normal; erst ab dem vierten in Folge gibt es den roten Punkt
        if ("Keine Verbindung" in shown) {
            val count = (hiccups[shown] ?: 0) + 1
            hiccups[shown] = count
            if (count > 3) unseen = true
        } else unseen = true
    }

    fun fail(text: String?) {
        note(text)
        banner = friendly(text)
    }

    fun clear() {
        problems = emptyList()
        unseen = false
    }

    /** Ein entferntes Konto nimmt seine Meldungen mit. */
    fun forget(account: String) {
        problems = problems.filterNot { it.text.startsWith("$account:") }
        hiccups.keys.removeAll { it.startsWith("$account:") }
        if (problems.isEmpty()) unseen = false
    }
}
