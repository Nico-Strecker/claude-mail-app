package de.nico.mail.spam.domain

import de.nico.mail.core.domain.Risk
import de.nico.mail.core.domain.Spam
import de.nico.mail.core.domain.SpamMark
import de.nico.mail.core.domain.Verdict
import de.nico.mail.spam.domain.VerdictCache
import de.nico.mail.core.model.Body
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.model.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Das Urteil über eine Mail: die Prüfung selbst, frühere Ergebnisse und was der Nutzer gesagt hat.
 * Speichern und Umfeld kommen von außen, damit es sich ohne Gerät testen lässt.
 */
class SpamJudge(
    private val settings: () -> Settings,
    private val body: (String) -> Body?,
    private val written: (String) -> Boolean,
    private val listed: (String) -> Boolean,
    warned: Map<String, Verdict>,
    private val keepWarned: (Map<String, Verdict>) -> Unit,
    marks: List<SpamMark>,
    private val keepMarks: (List<SpamMark>) -> Unit,
) {
    var blocklistVersion by mutableIntStateOf(0); private set
    private var warned by mutableStateOf(warned)
    /** Von Hand Eingestuftes, damit man es gesammelt ansehen und die Filter verbessern kann. */
    var marks by mutableStateOf(marks); private set

    private val verdicts = VerdictCache()

    private data class Basis(val mail: Mail, val body: Int, val warned: Verdict?, val trusted: Boolean, val suspect: Boolean, val written: Boolean, val blocklist: Int, val confirmed: Boolean)

    /** Die Liste ist geladen oder neu: alles neu bewerten. */
    fun blocklistChanged() {
        blocklistVersion++
    }

    /** Grünes Schild nur, wenn auch der Server die Herkunft nicht anzweifelt: Absender lassen sich fälschen. */
    fun trustedSender(mail: Mail) = mail.fromAddress.lowercase() in settings().trusted && mail.box != Mailbox.SPAM &&
        !mail.dmarcFail && !mail.spfFail && !mail.unverified && !mail.brokenSignature

    fun verdict(mail: Mail): Verdict {
        val version = blocklistVersion
        val settings = settings()
        if (!settings.spamCheck || mail.box == Mailbox.SENT || mail.box == Mailbox.DRAFTS) return Verdict(Risk.NONE)
        val address = mail.fromAddress.lowercase()
        val text = body(mail.key)
        // Die Liste fragt bei jedem Zeichnen: nur neu prüfen, wenn sich etwas geändert hat
        val basis = Basis(mail, System.identityHashCode(text), warned[mail.key], address in settings.trusted, address in settings.suspects, written(address), version, confirmed(mail))
        return verdicts.get(mail.key, basis) { check(mail, address, text) }
    }

    private fun check(mail: Mail, address: String, body: Body?): Verdict {
        val settings = settings()
        var checked = Spam.check(mail, address in settings.trusted, body?.html, body?.text, written(address), body, listed)
        // Das eigene "Ist Spam" schlägt jede Vermutung
        if (confirmed(mail)) return Verdict(Risk.DANGER, listOf("Von dir als Spam markiert") + checked.reasons, confirmed = true)
        // Ohne geladenen Text gilt, was er früher ergeben hat
        if (body == null && address !in settings.trusted) warned[mail.key]?.let { if (it.risk > checked.risk) checked = it }
        return if (address in settings.suspects && checked.risk != Risk.DANGER) {
            Verdict(Risk.SUSPECT, listOf("Von dir als vermutlich Spam markiert") + checked.reasons)
        } else checked
    }

    /** Was der Text über eine Mail verrät. Aus jedem Thread aufrufbar. */
    fun judge(mail: Mail, body: Body): Pair<String, Verdict> =
        mail.key to Spam.check(mail, mail.fromAddress.lowercase() in settings().trusted, body.html, body.text, written(mail.fromAddress), body, listed)

    /** Ergebnisse von [judge] dauerhaft merken. */
    fun keepWarnings(found: List<Pair<String, Verdict>>) {
        val next = warned.toMutableMap()
        found.forEach { (key, verdict) -> if (verdict.risk == Risk.NONE) next -= key else next[key] = verdict }
        if (next != warned) {
            warned = next
            keepWarned(next)
        }
    }

    fun signals(mail: Mail) = body(mail.key).let { Spam.signals(mail, it?.html, it?.text, it) }

    fun note(list: List<Mail>, kind: String) {
        val new = list.map { m ->
            val seen = verdict(m).reasons + signals(m).filter { it.hit }.map { it.title }
            SpamMark(m.account, m.fromAddress, m.subject, m.date, kind, seen.distinct())
        }
        save(marks.filterNot { old -> new.any { it.date == old.date && it.subject == old.subject } } + new)
    }

    fun forget(list: List<Mail>) = save(marks.filterNot { old -> list.any { it.date == old.date && it.subject == old.subject } })

    private fun confirmed(mail: Mail) = marks.any {
        it.kind == "Spam" && it.date == mail.date && it.account == mail.account && it.subject == mail.subject && it.address == mail.fromAddress
    }

    private fun save(list: List<SpamMark>) {
        if (list == marks) return
        marks = list
        keepMarks(list)
    }
}
