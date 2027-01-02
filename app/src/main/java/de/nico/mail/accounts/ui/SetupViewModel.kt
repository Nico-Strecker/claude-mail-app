package de.nico.mail.accounts.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class Provider(
    val name: String, val sub: String, val badge: String,
    val imap: String, val smtp: String, val smtpPort: Int, val hint: String,
) {
    val custom get() = imap.isEmpty()
}

val providers = listOf(
    Provider("Gmail", "Mit App-Passwort", "G", "imap.gmail.com", "smtp.gmail.com", 465,
        "Gmail braucht ein App-Passwort: myaccount.google.com/apppasswords (2-Faktor-Anmeldung nötig)."),
    Provider("GMX", "IMAP im Browser aktivieren", "GX", "imap.gmx.net", "mail.gmx.net", 587,
        "IMAP zuerst in den GMX-Einstellungen im Browser aktivieren."),
    Provider("Web.de", "IMAP im Browser aktivieren", "W", "imap.web.de", "smtp.web.de", 587,
        "IMAP zuerst in den Web.de-Einstellungen im Browser aktivieren."),
    Provider("Eigener Server", "IMAP und SMTP manuell", "@", "", "", 465,
        "Nur verschlüsselt: IMAP über SSL, SMTP über SSL (465) oder STARTTLS (587)."),
)

data class SetupUiState(
    val provider: Provider = providers[0],
    val email: String = "",
    val password: String = "",
    val imap: String = "",
    val imapPort: String = "993",
    val smtp: String = "",
    val smtpPort: String = "465",
    val contactPhotos: Boolean = false,
    val busy: Boolean = false,
) {
    val ready get() = !busy && email.contains('@') && password.isNotEmpty() &&
        (!provider.custom || (imap.isNotBlank() && smtp.isNotBlank()))

    fun account(): Account {
        val p = provider
        return Account(
            email.trim(),
            if (p.name == "Gmail") password.replace(" ", "") else password,
            if (p.custom) imap.trim() else p.imap,
            if (p.custom) imapPort.toIntOrNull() ?: 993 else 993,
            if (p.custom) smtp.trim() else p.smtp,
            if (p.custom) smtpPort.toIntOrNull() ?: 465 else p.smtpPort,
        )
    }
}

class SetupViewModel(
    busy: StateFlow<Boolean>,
    settings: StateFlow<Settings>,
    private val add: (Account) -> Unit,
) : ViewModel() {
    private val form = MutableStateFlow(SetupUiState())

    val state: StateFlow<SetupUiState> = combine(form, busy, settings) { f, b, s -> f.copy(busy = b, contactPhotos = s.contactPhotos) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SetupUiState(busy = busy.value, contactPhotos = settings.value.contactPhotos))

    fun edit(change: (SetupUiState) -> SetupUiState) = form.update(change)
    fun connect() { if (state.value.ready) add(state.value.account()) }
}
