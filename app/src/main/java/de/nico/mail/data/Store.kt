package de.nico.mail.data

import de.nico.mail.domain.*

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM mit einem Schlüssel, der den Android-Keystore nie verlässt. */
object Vault {
    private const val ALIAS = "mail-secrets"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    fun decrypt(data: String): String {
        val raw = Base64.decode(data, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        return String(c.doFinal(raw, 12, raw.size - 12))
    }
}

private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

class Store(private val context: Context) {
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

    fun folders(): List<Folder> = prefs.getString("folders", null)?.let { Config.folders(JSONArray(it)) } ?: emptyList()
    fun saveFolders(list: List<Folder>) = prefs.edit().putString("folders", Config.json(list).toString()).apply()

    fun settings(): Settings = prefs.getString("settings", null)?.let { Config.settings(JSONObject(it)) } ?: Settings()
    fun saveSettings(s: Settings) = prefs.edit().putString("settings", Config.json(s).toString()).apply()

    /** Zeitpunkt der letzten lokalen Konfigurationsänderung, für den Sync. */
    var configChanged: Long
        get() = prefs.getLong("configChanged", 0)
        set(v) = prefs.edit().putLong("configChanged", v).apply()

    var syncEnabled: Boolean
        get() = prefs.getBoolean("sync", false)
        set(v) = prefs.edit().putBoolean("sync", v).apply()

    var notifiedUntil: Long
        get() = prefs.getLong("notifiedUntil", 0)
        set(v) = prefs.edit().putLong("notifiedUntil", v).apply()

    /** Mails, die eine Regel schon behandelt hat: wieder auf ungelesen gesetzte bleiben so. */
    var ruleDone: Set<String>
        get() = prefs.getStringSet("ruleDone", emptySet())!!.toSet()
        set(v) = prefs.edit().putStringSet("ruleDone", v.toList().takeLast(3000).toSet()).apply()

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

    private fun readCache(): String {
        if (!cacheFile.exists()) return Vault.decrypt(oldCacheFile.readText())
        val raw = cacheFile.readBytes()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, dataKey(), GCMParameterSpec(128, raw, 0, 12))
        return String(c.doFinal(raw, 12, raw.size - 12))
    }

    /** Offline-Cache der Posteingänge, verschlüsselt. */
    fun cachedMails(): List<Mail> = runCatching {
        JSONArray(readCache()).objects().map {
            Mail(
                it.getString("account"), it.getLong("uid"), it.getString("from"), it.getString("address"),
                it.getString("subject"), it.getLong("date"), it.getBoolean("unread"), it.getBoolean("bulk"),
                it.optJSONArray("files")?.let { f -> List(f.length()) { i -> f.getString(i) } } ?: emptyList(),
                it.getString("preview"),
                dmarcFail = it.optBoolean("dmarc"), spfFail = it.optBoolean("spf"), serverSpam = it.optBoolean("spam"), size = it.optLong("size"),
            )
        }
    }.getOrDefault(emptyList())

    fun cacheMails(mails: List<Mail>) {
        val a = JSONArray()
        mails.forEach {
            a.put(
                JSONObject().put("account", it.account).put("uid", it.uid).put("from", it.from)
                    .put("address", it.fromAddress).put("subject", it.subject).put("date", it.date)
                    .put("unread", it.unread).put("bulk", it.bulk).put("files", JSONArray(it.attachments))
                    .put("preview", it.preview)
                    .put("dmarc", it.dmarcFail).put("spf", it.spfFail).put("spam", it.serverSpam).put("size", it.size)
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
