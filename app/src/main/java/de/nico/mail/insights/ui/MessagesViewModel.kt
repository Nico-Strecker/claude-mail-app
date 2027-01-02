package de.nico.mail.insights.ui

import de.nico.mail.messages.domain.Problem
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class MessagesUiState(val problems: List<Problem> = emptyList())

class MessagesViewModel(
    problems: StateFlow<List<Problem>>,
    private val seen: () -> Unit,
    private val clearAll: () -> Unit,
) : ViewModel() {
    val state: StateFlow<MessagesUiState> = problems.map(::MessagesUiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, MessagesUiState(problems.value))

    /** Gesehen: der Punkt am Menü verschwindet. */
    fun shown() = seen()

    fun clear() = clearAll()
}
