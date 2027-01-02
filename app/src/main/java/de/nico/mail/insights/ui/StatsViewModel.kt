package de.nico.mail.insights.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SenderStats(val address: String, val name: String, val count: Int, val bytes: Long)

/** [quota] ist belegt zu verfügbar in Bytes, falls der Anbieter das meldet. */
data class AccountStats(val email: String, val count: Int, val unread: Int, val bytes: Long, val quota: Pair<Long, Long>?)

data class StatsUiState(
    val accounts: List<AccountStats> = emptyList(),
    val senders: List<SenderStats> = emptyList(),
    val bySize: Boolean = false,
    val loading: Boolean = false,
    val logos: Boolean = false,
)

class StatsViewModel(
    accounts: StateFlow<List<Account>>,
    chosen: StateFlow<String?>,
    mails: StateFlow<List<Mail>>,
    loading: StateFlow<Boolean>,
    settings: StateFlow<Settings>,
    private val quota: suspend (Account) -> Pair<Long, Long>?,
) : ViewModel() {
    private val bySize = MutableStateFlow(false)
    private val quotas = MutableStateFlow(mapOf<String, Pair<Long, Long>>())

    private val shown = combine(accounts, chosen, mails, quotas) { all, one, list, known ->
        all.filter { one == null || it.email == one }.map { a ->
            val own = list.filter { it.account == a.email }
            AccountStats(a.email, own.size, own.count { it.unread }, own.sumOf { it.size }, known[a.email])
        }
    }
    private val senders = combine(mails, bySize) { list, size ->
        list.groupBy { it.fromAddress.lowercase() }
            .map { (address, own) -> SenderStats(address, own.first().from, own.size, own.sumOf { it.size }) }
            .sortedByDescending { if (size) it.bytes else it.count.toLong() }
            .take(100)
    }
    val state: StateFlow<StatsUiState> = combine(shown, senders, bySize, loading, settings) { a, s, size, busy, set ->
        StatsUiState(a, s, size, busy, set.logos)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, StatsUiState())

    init {
        accounts.value.forEach { a ->
            viewModelScope.launch { quota(a)?.let { q -> quotas.update { it + (a.email to q) } } }
        }
    }

    fun sort(size: Boolean) { bySize.value = size }
}
