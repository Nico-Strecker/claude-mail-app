package de.nico.mail.folders.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.nico.mail.core.model.Condition
import de.nico.mail.core.model.Field
import de.nico.mail.core.model.Folder
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Rule
import de.nico.mail.core.model.RuleAction
import de.nico.mail.core.model.Settings
import de.nico.mail.core.model.TickerMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Vorschlag aus der ersten Bedingung: aus „info@muster.de“ wird „Muster“. */
internal fun suggestion(c: Condition?, taken: List<String>): String {
    val base = when (c?.field) {
        Field.FROM -> c.value.substringAfter('@').let { if ('.' in it) it.split('.').dropLast(1).last() else it }
        Field.SUBJECT -> c.value
        Field.ATTACHMENT -> "Mit Anhang"
        Field.AGE -> "Älter als ${c.value} Tage"
        null -> ""
    }.take(30).replaceFirstChar { it.uppercase() }
    if (base.isEmpty()) return ""
    return generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base $it" }.first { name -> taken.none { it.equals(name, true) } }
}

/** Absenderadressen, häufigste zuerst. */
private fun senders(mails: List<Mail>) = mails.groupingBy { it.fromAddress.lowercase() }.eachCount().entries
    .sortedByDescending { it.value }.map { it.key }.filter { it.isNotEmpty() }

/** Was im Formular steht; [typed] bleibt leer, solange der Vorschlag gilt. */
data class FolderForm(
    val typed: String? = null,
    val conditions: List<Condition> = emptyList(),
    val all: Boolean = false,
    val hide: Boolean = false,
    val ticker: TickerMode = TickerMode.BOTH,
)

data class FolderEditUiState(
    val editing: Boolean = false,
    val form: FolderForm = FolderForm(),
    val name: String = "",
    val duplicate: Boolean = false,
    val hits: List<Mail> = emptyList(),
    val senders: List<String> = emptyList(),
) {
    // Ein leerer Ordner zum Einsortieren von Hand ist erlaubt
    val valid get() = name.isNotBlank() && !duplicate
}

class FolderEditViewModel(
    private val original: String?,
    private val folders: StateFlow<List<Folder>>,
    mails: StateFlow<List<Mail>>,
    private val save: (List<Folder>) -> Unit,
) : ViewModel() {
    private val existing get() = folders.value.firstOrNull { it.name == original }
    private val form = MutableStateFlow(
        existing?.let { FolderForm(it.name, it.conditions, it.all, it.hide, it.ticker) } ?: FolderForm()
    )

    private fun draft(f: FolderForm, name: String) =
        Folder(name.trim(), f.conditions, f.hide, f.ticker, existing?.manual ?: emptySet(), f.all)

    val state: StateFlow<FolderEditUiState> = combine(form, folders, mails) { f, all, list ->
        val name = f.typed ?: suggestion(f.conditions.firstOrNull(), all.map { it.name })
        FolderEditUiState(
            all.any { it.name == original }, f, name,
            all.any { it.name.equals(name.trim(), true) && it.name != original },
            if (f.conditions.isEmpty()) emptyList() else list.filter(draft(f, name)::matches),
            senders(list),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FolderEditUiState())

    fun edit(change: (FolderForm) -> FolderForm) = form.update(change)

    fun save() {
        val s = state.value
        if (s.valid) save(folders.value.filterNot { it.name == original } + draft(s.form, s.name))
    }

    fun delete() { existing?.let { save(folders.value - it) } }
}

data class RuleForm(
    val typed: String? = null,
    val groups: List<List<Condition>> = listOf(emptyList()),
    /** Auch schon vorhandene ungelesene Mails. */
    val old: Boolean = false,
    val action: RuleAction = RuleAction.READ,
)

data class RuleEditUiState(
    val editing: Boolean = false,
    val form: RuleForm = RuleForm(),
    val name: String = "",
    val duplicate: Boolean = false,
    val hits: List<Mail> = emptyList(),
    val senders: List<String> = emptyList(),
) {
    val filled get() = form.groups.filter { it.isNotEmpty() }
    val valid get() = name.isNotBlank() && !duplicate && filled.isNotEmpty()
}

class RuleEditViewModel(
    private val original: String?,
    private val settings: StateFlow<Settings>,
    mails: StateFlow<List<Mail>>,
    private val save: (List<Rule>) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val existing get() = settings.value.rules.firstOrNull { it.name == original }
    private val form = MutableStateFlow(
        existing?.let { RuleForm(it.name, it.groups, it.since == 0L, it.action) } ?: RuleForm()
    )

    val state: StateFlow<RuleEditUiState> = combine(form, settings, mails) { f, s, list ->
        val filled = f.groups.filter { it.isNotEmpty() }
        val name = f.typed ?: suggestion(filled.firstOrNull()?.firstOrNull(), s.rules.map { it.name })
        RuleEditUiState(
            s.rules.any { it.name == original }, f, name,
            s.rules.any { it.name.equals(name.trim(), true) && it.name != original },
            if (filled.isEmpty()) emptyList() else list.filter(Rule("", filled)::matches),
            senders(list),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RuleEditUiState())

    fun edit(change: (RuleForm) -> RuleForm) = form.update(change)

    fun save() {
        val s = state.value
        if (!s.valid) return
        val since = if (s.form.old) 0L else existing?.since?.takeIf { it > 0 } ?: now()
        save(settings.value.rules.filterNot { it.name == original } + Rule(s.name.trim(), s.filled, since, s.form.action))
    }

    fun delete() { existing?.let { save(settings.value.rules - it) } }
}
