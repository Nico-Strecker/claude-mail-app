package de.nico.mail.core.storage

import de.nico.mail.core.domain.OfflineStore
import de.nico.mail.core.domain.Recipients
import de.nico.mail.core.model.Body
import de.nico.mail.core.model.Attachment
import de.nico.mail.ai.domain.Draft
import de.nico.mail.core.domain.SpamMark
import de.nico.mail.core.domain.Risk
import de.nico.mail.core.domain.Verdict
import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import de.nico.mail.core.model.Account
import de.nico.mail.core.model.Folder
import de.nico.mail.core.model.Mail
import de.nico.mail.core.model.Mailbox
import de.nico.mail.core.model.PendingMove
import de.nico.mail.core.model.Settings
import de.nico.mail.ai.domain.Chat
import de.nico.mail.ai.domain.Exchange
import de.nico.mail.core.storage.Vault
import de.nico.mail.ai.domain.Prepared
import de.nico.mail.ai.domain.Trace

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

/** Ein Entwurf, der noch hochgeladen werden muss. */
data class PendingDraft(val from: String, val to: String, val cc: String, val bcc: String, val subject: String, val text: String, val replaces: Long)

class Store(private val context: Context) : OfflineStore {
    private val prefs = context.getSharedPreferences("mail", Context.MODE_PRIVATE)

    private fun array(key: String) = JSONArray(prefs.getString(key, "[]")).objects()

    fun accounts(): List<Account> = array("accounts").mapNotNull { o ->
        runCatching {
            Account(
                o.getString("email"), Vault.decrypt(o.getString("secret")),
                o.getString("imapHost"), o.getInt("imapPort"),
                o.getString("smtpHost"), o.getInt("smtpPort"),
            )
        }.getOrNull()
    }

    fun saveAccounts(list: List<Account>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("email", it.email).put("secret", Vault.encrypt(it.password))
                    .put("imapHost", it.imapHost).put("imapPort", it.imapPort)
                    .put("smtpHost", it.smtpHost).put("smtpPort", it.smtpPort)
            )
        }
        prefs.edit().putString("accounts", a.toString()).apply()
    }

    /** Verlauf der Empfänger, verschlüsselt: Wem man schreibt, ist privat. */
    fun recipients(): Map<String, Recipients.Use> = runCatching {
        val o = JSONObject(Vault.decrypt(prefs.getString("recipients", null) ?: return emptyMap()))
        o.keys().asSequence().associateWith { o.getJSONArray(it).let { v -> Recipients.Use(v.getDouble(0), v.getLong(1)) } }
    }.getOrDefault(emptyMap())

    fun saveRecipients(history: Map<String, Recipients.Use>) {
        val o = JSONObject()
        history.forEach { (address, use) -> o.put(address, JSONArray().put(use.score).put(use.last)) }
        prefs.edit().putString("recipients", Vault.encrypt(o.toString())).apply()
    }

    fun folders(): List<Folder> = prefs.getString("folders", null)?.let { Config.folders(JSONArray(it)) } ?: emptyList()
    fun saveFolders(list: List<Folder>) = prefs.edit().putString("folders", Config.json(list).toString()).apply()

    fun settings(): Settings = prefs.getString("settings", null)?.let { Config.settings(JSONObject(it)) } ?: Settings()
    fun saveSettings(s: Settings) = prefs.edit().putString("settings", Config.json(s).toString()).apply()

    /** Zeitpunkt der letzten lokalen Konfigurationsänderung, für den Sync. */
    var configChanged: Long
        get() = prefs.getLong("configChanged", 0)
        set(v) = prefs.edit().putLong("configChanged", v).apply()

    /** Eine gewählte vorhandene Datei muss erst übernommen werden, bevor je hineingeschrieben wird. */
    var syncAdopt: Boolean
        get() = prefs.getBoolean("syncAdopt", false)
        set(v) = prefs.edit().putBoolean("syncAdopt", v).apply()

    /** Adresse der gewählten Sync-Datei; ohne Datei ist der Sync aus. */
    var syncFile: String?
        get() = prefs.getString("syncFile", null)
        set(v) = prefs.edit().putString("syncFile", v).apply()

    var notifiedUntil: Long
        get() = prefs.getLong("notifiedUntil", 0)
        set(v) = prefs.edit().putLong("notifiedUntil", v).apply()

    /** Bis zu welchem Stand und wann zuletzt „Sonstige“ gemeldet wurden. */
    var otherUntil: Long
        get() = prefs.getLong("otherUntil", 0)
        set(v) = prefs.edit().putLong("otherUntil", v).apply()

    var otherAt: Long
        get() = prefs.getLong("otherAt", 0)
        set(v) = prefs.edit().putLong("otherAt", v).apply()

    /** Wann zuletzt im Hintergrund geprüft wurde und wie viele Konten dabei nicht erreichbar waren. */
    var lastCheck: Long
        get() = prefs.getLong("lastCheck", 0)
        set(v) = prefs.edit().putLong("lastCheck", v).apply()

    var lastCheckInfo: String
        get() = prefs.getString("lastCheckInfo", "") ?: ""
        set(v) = prefs.edit().putString("lastCheckInfo", v).apply()

    var lastCheckFailed: Int
        get() = prefs.getInt("lastCheckFailed", 0)
        set(v) = prefs.edit().putInt("lastCheckFailed", v).apply()

    /** Mails, die eine Regel schon behandelt hat: wieder auf ungelesen gesetzte bleiben so. */
    var ruleDone: Set<String>
        get() = prefs.getStringSet("ruleDone", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("ruleDone", v.toList().takeLast(3000).toSet()).apply()

    /** Warnungen, die erst der Mailtext ergab: ohne Netz ist der Text nicht da, die Warnung soll es bleiben. */
    var warned: Map<String, Verdict>
        get() = runCatching {
            array("warned2").associate { o ->
                val reasons = o.getJSONArray("r")
                o.getString("k") to Verdict(Risk.valueOf(o.getString("v")), List(reasons.length()) { reasons.getString(it) })
            }
        }.getOrDefault(emptyMap())
        set(map) {
            val a = JSONArray()
            map.entries.toList().takeLast(1500).forEach {
                a.put(JSONObject().put("k", it.key).put("v", it.value.risk.name).put("r", JSONArray(it.value.reasons)))
            }
            prefs.edit().putString("warned2", a.toString()).remove("warned").apply()
        }

    var spamMarks: List<SpamMark>
        get() = runCatching {
            val a = JSONArray(Vault.decrypt(prefs.getString("spamMarks", null) ?: return emptyList()))
            List(a.length()) { a.getJSONObject(it) }.map { o ->
                val seen = o.getJSONArray("seen")
                SpamMark(o.getString("a"), o.getString("f"), o.getString("s"), o.getLong("d"), o.getString("k"), List(seen.length()) { seen.getString(it) })
            }
        }.getOrDefault(emptyList())
        set(list) {
            val a = JSONArray()
            list.takeLast(100).forEach {
                a.put(JSONObject().put("a", it.account).put("f", it.address).put("s", it.subject).put("d", it.date).put("k", it.kind).put("seen", JSONArray(it.seen)))
            }
            prefs.edit().putString("spamMarks", Vault.encrypt(a.toString())).apply()
        }

    /** Verschiebungen, die der Server noch nicht bestätigt hat (nur Konto, Ordner und Nummer). */
    var pending: List<PendingMove>
        get() = array("pending").mapNotNull { o ->
            runCatching {
                PendingMove(
                    o.getString("a"), Mailbox.valueOf(o.getString("b")), o.getLong("u"),
                    Mailbox.valueOf(o.getString("t")), o.optInt("n"),
                )
            }.getOrNull()
        }
        set(list) {
            val a = JSONArray()
            list.forEach { a.put(JSONObject().put("a", it.account).put("b", it.box.name).put("u", it.uid).put("t", it.to.name).put("n", it.tries)) }
            prefs.edit().putString("pending", a.toString()).commit()
        }

    private val cacheFile get() = File(context.filesDir, "mails2.bin")
    private val oldCacheFile get() = File(context.filesDir, "mails.bin")

    /** Zufälliger Datenschlüssel, selbst nur mit dem Keystore-Schlüssel lesbar. */
    private fun dataKey(): SecretKey {
        val stored = prefs.getString("cacheKey", null)
        if (stored != null) {
            return javax.crypto.spec.SecretKeySpec(Base64.decode(Vault.decrypt(stored), Base64.NO_WRAP), "AES")
        }
        val raw = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        prefs.edit().putString("cacheKey", Vault.encrypt(Base64.encodeToString(raw, Base64.NO_WRAP))).commit()
        return javax.crypto.spec.SecretKeySpec(raw, "AES")
    }

    // Mailtexte zum Offline-Lesen: je Mail eine Datei, verschlüsselt wie der Index. Der Name beginnt
    // mit dem Datum, damit Abgelaufenes ohne Entschlüsseln gelöscht werden kann.
    private val textDir get() = File(context.filesDir, "texte").apply { mkdirs() }

    private fun short(text: String) = java.security.MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray()).take(12).joinToString("") { "%02x".format(it) }

    private fun textFile(m: Mail) = File(textDir, "${m.date}_${short(m.account)}_${short(m.key)}")

    override fun hasBody(m: Mail) = textFile(m).exists()

    override fun saveBody(m: Mail, b: Body) {
        // Riesige Mails (eingebettete Bilder) bleiben nur auf dem Server
        if (b.text.length + (b.html?.length ?: 0) > 2_000_000) return
        val json = JSONObject().put("text", b.text).put("html", b.html).put("unsubscribe", b.unsubscribe)
            .put("oneClick", b.oneClick).put("to", b.to).put("cc", b.cc).put("textBytes", b.textBytes).put("cut", b.cut)
            .put("files", JSONArray(b.attachments.map { JSONObject().put("i", it.index).put("name", it.name).put("type", it.type).put("size", it.size) }))
        runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, dataKey()) }
            val temp = File(textDir, "neu.tmp")
            synchronized(Store::class.java) {
                temp.outputStream().use { it.write(c.iv); it.write(c.doFinal(json.toString().toByteArray())) }
                temp.renameTo(textFile(m))
            }
        }
    }

    fun savedBody(m: Mail): Body? = runCatching {
        val raw = textFile(m).readBytes()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, dataKey(), GCMParameterSpec(128, raw, 0, 12))
        val o = JSONObject(String(c.doFinal(raw, 12, raw.size - 12)))
        // Früher gespeicherte große Mails kennen ihre Textgröße noch nicht: neu laden
        if (!o.has("textBytes") && m.size > 2_000_000) return null
        fun optional(name: String) = if (o.has(name)) o.getString(name) else null
        Body(
            o.getString("text"), optional("html"),
            o.getJSONArray("files").objects().map { Attachment(it.getInt("i"), it.getString("name"), it.getString("type"), it.getInt("size")) },
            optional("unsubscribe"), o.getBoolean("oneClick"), o.getString("to"), o.optString("cc"), o.optInt("textBytes"), o.optBoolean("cut"),
        )
    }.getOrNull()

    /** Anzahl und Größe der offline gespeicherten Mailtexte. */
    fun textUsage(): Pair<Int, Long> = textDir.listFiles().orEmpty().let { files -> files.size to files.sumOf { it.length() } }

    fun forgetBody(m: Mail) {
        textFile(m).delete()
    }

    /** Löscht Texte, die älter als [cutoff] sind oder zu keinem Konto in [accounts] gehören. */
    override fun pruneBodies(cutoff: Long, accounts: List<String>, keep: List<Mail>) {
        val kept = keep.map { textFile(it).name }.toSet()
        val own = accounts.map(::short).toSet()
        textDir.listFiles()?.forEach { f ->
            val parts = f.name.split('_')
            if (parts.size != 3 || ((parts[0].toLongOrNull() ?: 0) < cutoff && f.name !in kept) || parts[1] !in own) f.delete()
        }
    }

    private fun readCache(): String {
        if (!cacheFile.exists()) return Vault.decrypt(oldCacheFile.readText())
        val raw = cacheFile.readBytes()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, dataKey(), GCMParameterSpec(128, raw, 0, 12))
        return String(c.doFinal(raw, 12, raw.size - 12))
    }

    /** Name, Telefon und Ähnliches für vorgeschriebene Mails; nicht Teil der Synchronisierung. */
    var answers: Map<String, String>
        get() = runCatching {
            val o = JSONObject(Vault.decrypt(prefs.getString("answers", null) ?: return emptyMap()))
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
        set(map) = prefs.edit().putString("answers", Vault.encrypt(JSONObject(map).toString())).apply()

    /** Eigene Vorlagen zum Vorschreiben, verschlüsselt und nur auf dem Handy. */
    var templates: List<Draft.Own>
        get() = runCatching {
            JSONArray(Vault.decrypt(prefs.getString("templates", null) ?: return emptyList())).objects().map { o ->
                val q = o.getJSONArray("q")
                Draft.Own(o.getString("n"), o.getString("w"), List(q.length()) { q.getString(it) })
            }
        }.getOrDefault(emptyList())
        set(list) {
            val a = JSONArray()
            list.forEach { a.put(JSONObject().put("n", it.name).put("w", it.wish).put("q", JSONArray(it.questions))) }
            prefs.edit().putString("templates", Vault.encrypt(a.toString())).apply()
        }

    /** Entwürfe, die noch nicht beim Server sind; verschlüsselt. */
    var pendingDrafts: Map<String, PendingDraft>
        get() = runCatching {
            val o = JSONObject(Vault.decrypt(prefs.getString("drafts", null) ?: return emptyMap()))
            o.keys().asSequence().associateWith { id ->
                val d = o.getJSONObject(id)
                PendingDraft(d.getString("from"), d.getString("to"), d.getString("cc"), d.getString("bcc"), d.getString("subject"), d.getString("text"), d.getLong("uid"))
            }
        }.getOrDefault(emptyMap())
        set(map) {
            val o = JSONObject()
            map.forEach { (id, d) ->
                o.put(id, JSONObject().put("from", d.from).put("to", d.to).put("cc", d.cc).put("bcc", d.bcc).put("subject", d.subject).put("text", d.text).put("uid", d.replaces))
            }
            prefs.edit().putString("drafts", Vault.encrypt(o.toString())).apply()
        }

    /** Die Gespräche mit der KI, verschlüsselt: in den Antworten stehen Auszüge aus Mails. */
    var chats: List<Chat>
        get() = runCatching {
            JSONArray(Vault.decrypt(prefs.getString("chats", null) ?: return emptyList())).objects().map { c ->
                Chat(c.getLong("id"), c.getJSONArray("x").objects().map { x ->
                    Exchange(
                        x.getString("q"), x.getString("a"), used = x.getString("u"),
                        sources = x.getJSONArray("s").objects().map { mail(it) },
                        draft = x.optJSONObject("d")?.let { d ->
                            Prepared(
                                d.getString("id"), d.getString("w"), d.getString("to"), d.getString("s"), d.getString("b"), d.getString("acc"),
                                d.getString("qu"), d.getString("rs"), d.optString("e").takeIf { d.has("e") }, d.getString("cc"), d.getString("bcc"), d.getBoolean("sent"),
                            )
                        },
                        choices = x.optJSONArray("c")?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty(),
                        trace = x.optJSONArray("t")?.objects()?.map { Trace(it.getString("k"), it.getString("v"), it.getLong("ms")) }.orEmpty(),
                    )
                })
            }
        }.getOrDefault(emptyList())
        set(list) {
            val a = JSONArray()
            list.forEach { c ->
                val x = JSONArray()
                val kept = c.exchanges.takeLast(30).filter { it.answer.isNotEmpty() }
                kept.forEachIndexed { i, e ->
                    val sources = JSONArray()
                    // Für die Liste reichen die Kopfdaten
                    e.sources.take(3).forEach { sources.put(entry(it.copy(preview = "")).put("box", it.box.name)) }
                    val entry = JSONObject().put("q", e.question).put("a", e.answer).put("u", e.used).put("s", sources)
                    e.draft?.let { d ->
                        entry.put("d", JSONObject().put("id", d.id).put("w", d.wish).put("to", d.to).put("s", d.subject).put("b", d.body).put("acc", d.account)
                            .put("qu", d.quote).put("rs", d.replySubject).put("e", d.edited).put("cc", d.cc).put("bcc", d.bcc).put("sent", d.sent))
                    }
                    if (e.choices.isNotEmpty()) entry.put("c", JSONArray(e.choices))
                    // Debug-Schritte nur für die letzten Antworten, sonst wird der Speicher zu groß
                    if (i >= kept.size - 3) {
                        val trace = JSONArray()
                        e.trace.forEach { trace.put(JSONObject().put("k", it.kind).put("v", it.text.take(1500)).put("ms", it.ms)) }
                        entry.put("t", trace)
                    }
                    x.put(entry)
                }
                if (x.length() > 0) a.put(JSONObject().put("id", c.id).put("x", x))
            }
            prefs.edit().putString("chats", Vault.encrypt(a.toString())).apply()
        }

    private fun mail(it: JSONObject) = Mail(
        it.getString("account"), it.getLong("uid"), it.getString("from"), it.getString("address"),
        it.getString("subject"), it.getLong("date"), it.getBoolean("unread"), it.getBoolean("bulk"),
        it.optJSONArray("files")?.let { f -> List(f.length()) { i -> f.getString(i) } } ?: emptyList(),
        it.getString("preview"),
        box = runCatching { Mailbox.valueOf(it.getString("box")) }.getOrDefault(Mailbox.INBOX),
        dmarcFail = it.optBoolean("dmarc"), spfFail = it.optBoolean("spf"), serverSpam = it.optBoolean("spam"), size = it.optLong("size"),
        unverified = it.optBoolean("unverified"), brokenSignature = it.optBoolean("broken"),
    )

    /** Offline-Cache der Posteingänge, verschlüsselt. */
    fun cachedMails(): List<Mail> = runCatching {
        JSONArray(readCache()).objects().map { mail(it) }
    }.getOrDefault(emptyList())

    private fun entry(m: Mail): JSONObject =
        JSONObject().put("account", m.account).put("uid", m.uid).put("from", m.from)
            .put("address", m.fromAddress).put("subject", m.subject).put("date", m.date)
            .put("unread", m.unread).put("bulk", m.bulk).put("files", JSONArray(m.attachments))
            .put("preview", m.preview)
            .put("dmarc", m.dmarcFail).put("spf", m.spfFail).put("spam", m.serverSpam).put("size", m.size)
            .put("unverified", m.unverified).put("broken", m.brokenSignature)

    /** So viele Bytes belegt diese Mail im Index. */
    fun indexBytes(m: Mail): Int = entry(m).toString().toByteArray().size

    fun cacheMails(mails: List<Mail>) {
        val a = JSONArray()
        mails.forEach {
            a.put(
                entry(it)
            )
        }
        runCatching {
            synchronized(Store::class.java) {
                val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, dataKey()) }
                val temp = File(context.filesDir, "mails2.tmp")
                temp.outputStream().use { it.write(c.iv); it.write(c.doFinal(a.toString().toByteArray())) }
                temp.renameTo(cacheFile)
                oldCacheFile.delete()
            }
        }
    }
}
