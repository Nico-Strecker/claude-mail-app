package de.nico.mail.settings.ui

import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class TrustedSender(val address: String, val name: String?)

data class TrustedUiState(
    val query: String = "",
    val senders: List<TrustedSender> = emptyList(),
    /** Gibt es überhaupt vertraute Absender? Unterscheidet "keine" von "nichts gefunden". */
    val any: Boolean = false,
    val logos: Boolean = true,
)

class TrustedViewModel(
    settings: StateFlow<Settings>,
    mails: StateFlow<List<Mail>>,
    private val save: (Settings) -> Unit,
    private val untrust: (String) -> Unit,
) : ViewModel() {
    private val current = settings
    private val query = MutableStateFlow("")

    val state: StateFlow<TrustedUiState> = combine(settings, mails, query, ::build)
        .stateIn(viewModelScope, SharingStarted.Eagerly, build(settings.value, mails.value, ""))

    private fun build(settings: Settings, mails: List<Mail>, query: String): TrustedUiState {
        val names = mails.associate { it.fromAddress.lowercase() to it.from }
        val senders = settings.trusted.filter { it.contains(query.trim(), true) }.sorted().map { TrustedSender(it, names[it]) }
        return TrustedUiState(query, senders, settings.trusted.isNotEmpty(), settings.logos)
    }

    fun search(text: String) {
        query.value = text
    }

    fun valid(input: String) = input.trim().matches(address)

    /** [old] ist leer bei einem neuen Eintrag. */
    fun put(old: String, input: String) {
        if (!valid(input)) return
        save(current.value.copy(trusted = current.value.trusted - old + input.trim().lowercase()))
    }

    fun remove(address: String) = untrust(address)

    private companion object {
        val address = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")
    }
}
