package de.nico.mail

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Welcome : Screen
    data object Setup : Screen
    data object Inbox : Screen
    data class Read(val mail: Mail) : Screen
    data class Compose(val to: String = "", val subject: String = "") : Screen
    data class FolderView(val name: String) : Screen
    data object SettingsView : Screen
}

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val network = Mutex()

    var accounts by mutableStateOf(store.accounts()); private set
    var folders by mutableStateOf(store.folders()); private set
    var settings by mutableStateOf(store.settings()); private set
    var mails by mutableStateOf(listOf<Mail>()); private set
    var body by mutableStateOf<Body?>(null); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var screen by mutableStateOf<Screen>(if (accounts.isEmpty()) Screen.Welcome else Screen.Inbox)

    init {
        refresh()
    }

    private fun io(spinner: Boolean = true, block: suspend () -> Unit) {
        viewModelScope.launch {
            if (spinner) busy = true
            try {
                network.withLock { block() }
            } catch (e: Exception) {
                error = e.message ?: e.javaClass.simpleName
            } finally {
                if (spinner) busy = false
            }
        }
    }

    private fun account(email: String) = accounts.first { it.email == email }

    private suspend fun reload() {
        val result = mutableListOf<Mail>()
        for (a in accounts) {
            try {
                result += withContext(Dispatchers.IO) { MailClient.load(a) }
            } catch (e: Exception) {
                error = "${a.email}: ${e.message}"
                result += mails.filter { it.account == a.email }
            }
        }
        mails = result.sortedByDescending { it.date }
    }

    fun refresh() {
        if (accounts.isNotEmpty()) io { reload() }
    }

    fun addAccount(a: Account) = io {
        withContext(Dispatchers.IO) { MailClient.check(a) }
        accounts = accounts.filterNot { it.email.equals(a.email, true) } + a
        store.saveAccounts(accounts)
        screen = Screen.Inbox
        reload()
    }

    fun removeAccount(a: Account) {
        accounts = accounts - a
        store.saveAccounts(accounts)
        mails = mails.filterNot { it.account == a.email }
        if (accounts.isEmpty()) screen = Screen.Welcome
    }

    fun open(mail: Mail) {
        body = null
        screen = Screen.Read(mail)
        io {
            val loaded = withContext(Dispatchers.IO) { MailClient.body(account(mail.account), mail.uid) }
            // Nur anzeigen, wenn noch dieselbe Mail offen ist
            val current = (screen as? Screen.Read)?.mail
            if (current?.uid == mail.uid && current.account == mail.account) body = loaded
            update(mail) { it.copy(unread = false) }
        }
    }

    private fun same(a: Mail, b: Mail) = a.uid == b.uid && a.account == b.account

    private fun update(mail: Mail, change: (Mail) -> Mail) {
        mails = mails.map { if (same(it, mail)) change(it) else it }
    }

    fun markRead(mail: Mail, read: Boolean) {
        update(mail) { it.copy(unread = !read) }
        io(spinner = false) {
            withContext(Dispatchers.IO) { MailClient.setRead(account(mail.account), mail.uid, read) }
        }
    }

    fun act(mail: Mail, action: SwipeAction) {
        if (action == SwipeAction.READ) return markRead(mail, true)
        mails = mails.filterNot { same(it, mail) }
        io(spinner = false) {
            try {
                withContext(Dispatchers.IO) { MailClient.move(account(mail.account), mail.uid, action) }
            } catch (e: Exception) {
                mails = (mails + mail).sortedByDescending { it.date }
                throw e
            }
        }
    }

    fun send(from: String, to: String, subject: String, text: String) = io {
        val footer = settings.footer.trim()
        val full = if (footer.isEmpty()) text else "$text\n\n-- \n$footer"
        withContext(Dispatchers.IO) { MailClient.send(account(from), to, subject, full) }
        screen = Screen.Inbox
    }

    fun saveSettings(s: Settings) {
        settings = s
        store.saveSettings(s)
    }

    fun saveFolders(list: List<Folder>) {
        folders = list
        store.saveFolders(list)
    }
}
