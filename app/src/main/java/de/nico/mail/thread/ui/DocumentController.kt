package de.nico.mail.thread.ui

import de.nico.mail.thread.domain.FullText
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Attachment
import de.nico.mail.core.model.Body
import de.nico.mail.core.model.Mail
import de.nico.mail.core.network.MailClient
import de.nico.mail.core.storage.saveToDownloads
import de.nico.mail.thread.data.ExportService
import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

/** Alles, was aus einer Mail eine Datei macht: Anhänge öffnen und speichern, Export, ganzer Text. */
class DocumentController(
    private val context: Context,
    private val run: (spinner: Boolean, quiet: Boolean, block: suspend () -> Unit) -> Job,
    private val account: (String) -> Account,
    private val body: (String) -> Body?,
    /** Darf die Mail mit HTML und Bildern ausgegeben werden? */
    private val safe: (Mail) -> Boolean,
    private val saved: () -> Unit,
) {
    private val exports = ExportService()

    /** Fortschritt laufender Anhang-Downloads von 0 bis 1. */
    val downloads = mutableStateMapOf<String, Float>()

    private suspend fun <T> net(block: () -> T): T = withContext(Dispatchers.IO) { block() }

    private suspend fun download(mail: Mail, a: Attachment): ByteArray {
        val id = "${mail.key}/${a.index}"
        downloads[id] = 0f
        // Die Serverangabe zählt die Kodierung mit, der Anhang selbst ist rund ein Viertel kleiner
        val expected = (a.size * 0.73f).coerceAtLeast(1f)
        return try {
            net {
                MailClient.attachmentBytes(account(mail.account), mail.box, mail.uid, a.index) { read ->
                    downloads[id] = (read / expected).coerceAtMost(0.97f)
                }
            }
        } finally {
            downloads.remove(id)
        }
    }

    fun open(mail: Mail, a: Attachment, use: (ByteArray) -> Unit) = run(false, false) {
        // Ein zweiter Tipp, während er noch lädt, startet nichts Neues
        if ("${mail.key}/${a.index}" !in downloads) use(download(mail, a))
    }

    fun exportOriginal(mail: Mail) = run(true, false) {
        net {
            saveToDownloads(context, exports.originalName(mail), "message/rfc822") {
                MailClient.writeOriginal(account(mail.account), mail.box, mail.uid, it)
            }
        }
        saved()
    }

    /** Lädt den ganzen Text einmal und teilt ihn im Cache in Seiten; nach dem Schließen wird alles gelöscht. */
    suspend fun fullText(mail: Mail, dark: Boolean): List<File>? {
        val dir = fullTextDir()
        val raw = File(dir, "text.txt")
        try {
            return net {
                dir.deleteRecursively()
                dir.mkdirs()
                raw.outputStream().buffered().use { MailClient.writeText(account(mail.account), mail.box, mail.uid, it) }
                raw.reader().use { FullText.pages(it, dir, dark) }.also { raw.delete() }
            }
        } catch (e: CancellationException) {
            dir.deleteRecursively()
            throw e
        } catch (e: Exception) {
            dir.deleteRecursively()
            return null
        }
    }

    private fun fullTextDir() = File(context.cacheDir, "fulltext")

    fun dropFullText() {
        fullTextDir().deleteRecursively()
    }

    /** Baut die eigenständige HTML-Fassung; [use] bekommt Dateinamen und Inhalt. */
    fun exportHtml(mail: Mail, extension: String, use: (String, String) -> Unit) = run(true, false) {
        val loaded = body(mail.key) ?: net { MailClient.body(account(mail.account), mail.box, mail.uid, markRead = false) }
        // Spam wird wie in der App nur als reiner Text ausgegeben
        val document = exports.document(mail, loaded, safe(mail), extension)
        use(document.name, document.html)
    }

    fun saveHtml(name: String, html: String) = run(true, false) {
        net { saveToDownloads(context, name, "text/html", html.toByteArray()) }
        saved()
    }

    fun saveAll(mail: Mail, list: List<Attachment>) = run(false, false) {
        list.forEach { a ->
            val bytes = download(mail, a)
            net { saveToDownloads(context, a.name, a.type, bytes) }
        }
        saved()
    }
}
