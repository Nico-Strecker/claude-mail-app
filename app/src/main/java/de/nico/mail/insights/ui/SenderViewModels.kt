package de.nico.mail.insights.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Settings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Was man mit allen Mails eines Absenders tun kann; Aufräum-Zentrale und Absender-Seite teilen es sich. */
class SenderActions(
    val check: (Mail) -> Unit,
    val unsubscribe: (Mail, (String) -> Unit) -> Unit,
    val trash: (String) -> Unit,
)

data class CleanupSender(val address: String, val newest: Mail, val count: Int, val read: Int, val canUnsubscribe: Boolean)

data class CleanupUiState(val senders: List<CleanupSender> = emptyList(), val busy: Boolean = false, val logos: Boolean = false)

class CleanupViewModel(
    mails: StateFlow<List<Mail>>,
    busy: StateFlow<Boolean>,
    unsubscribable: StateFlow<Set<String>>,
    settings: StateFlow<Settings>,
    val actions: SenderActions,
) : ViewModel() {
    val state: StateFlow<CleanupUiState> = combine(mails, busy, unsubscribable, settings) { all, b, can, s ->
        val senders = all.filter { !it.relevant }.groupBy { it.fromAddress.lowercase() }.entries
            .sortedWith(compareByDescending<Map.Entry<String, List<Mail>>> { e -> e.value.count { it.unread } }.thenByDescending { it.value.size })
            .take(30)
            .map { (address, list) -> CleanupSender(address, list.maxBy { it.date }, list.size, list.count { !it.unread }, address in can) }
        CleanupUiState(senders, b, s.logos)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CleanupUiState())
}

data class SenderUiState(
    val title: String = "",
    val mails: List<Mail> = emptyList(),
    val bytes: Long = 0,
    val newest: Mail? = null,
    val selecting: Boolean = false,
    val busy: Boolean = false,
    val hasOlder: Boolean = false,
    val canUnsubscribe: Boolean = false,
)

class SenderViewModel(
    val address: String,
    mails: StateFlow<List<Mail>>,
    selecting: StateFlow<Boolean>,
    busy: StateFlow<Boolean>,
    hasOlder: StateFlow<Boolean>,
    unsubscribable: StateFlow<Set<String>>,
    val actions: SenderActions,
) : ViewModel() {
    private val own = combine(mails, unsubscribable) { all, can ->
        val list = all.filter { it.fromAddress.equals(address, true) }
        val newest = list.maxByOrNull { it.date }
        SenderUiState(
            newest?.from ?: address, list, list.sumOf { it.size }, newest,
            canUnsubscribe = newest != null && newest.fromAddress.lowercase() in can,
        )
    }
    val state: StateFlow<SenderUiState> = combine(own, selecting, busy, hasOlder) { base, s, b, older ->
        base.copy(selecting = s, busy = b, hasOlder = older)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SenderUiState(address))
}
