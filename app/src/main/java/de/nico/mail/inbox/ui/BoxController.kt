package de.nico.mail.inbox.ui

import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.network.MailClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

private const val BOX_PAGE = 25

/** Ordner wie Spam oder Papierkorb: Zustand und seitenweises Laden. */
class BoxController(
    private val run: (spinner: Boolean, block: suspend () -> Unit) -> Job,
    private val targets: () -> List<Account>,
    private val moved: (Mail) -> Boolean,
    private val fail: (String?) -> Unit,
    private val problem: (String?) -> Unit,
    private val describe: (String) -> String = { it },
) {
    var mails by mutableStateOf(listOf<Mail>()); private set
    var loadingOlder by mutableStateOf(false); private set
    /** Für die Anzeige im Ordner: lädt er noch, oder warum ist er leer geblieben? */
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    /** Konten, bei denen im offenen Ordner nichts Älteres mehr kommt. */
    private var done by mutableStateOf(setOf<String>())
    private var job: Job? = null

    /** Verschieben und Gelesen wirken auch auf den offenen Ordner. */
    fun change(how: (List<Mail>) -> List<Mail>) {
        mails = how(mails)
    }

    /** Erst das Neueste, Älteres beim Weiterblättern. */
    fun load(box: Mailbox) {
        job?.cancel()
        done = emptySet()
        mails = emptyList()
        error = null
        loading = true
        job = run(true) {
            for (a in targets()) {
                try {
                    add(withContext(Dispatchers.IO) { MailClient.load(a, box, limit = BOX_PAGE) })
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    done = done + a.email
                    error = describe("${a.email}: ${e.message}")
                    fail("${a.email}: ${e.message}")
                }
            }
            loading = false
        }
    }

    fun loadOlder(box: Mailbox) {
        if (job?.isActive == true) return
        val open = targets().filter { it.email !in done }
        if (open.isEmpty()) return
        loadingOlder = true
        job = run(false) {
            try {
                for (a in open) {
                    val oldest = mails.filter { it.account == a.email }.minOfOrNull { it.uid }
                    val page = if (oldest == null) emptyList() else try {
                        withContext(Dispatchers.IO) { MailClient.loadOlder(a, oldest, BOX_PAGE, box) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        problem("${a.email}: ${e.message}")
                        emptyList()
                    }
                    if (page.isEmpty()) done = done + a.email else add(page)
                }
            } finally {
                loadingOlder = false
            }
        }
    }

    private fun add(page: List<Mail>) {
        mails = (mails + page.filterNot(moved)).distinctBy { it.key }.sortedByDescending { it.date }
    }
}
