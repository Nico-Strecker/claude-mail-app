package de.nico.mail

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Account(
    val email: String,
    val password: String,
    val imapHost: String,
    val imapPort: Int,
    val smtpHost: String,
    val smtpPort: Int,
)

/** Virtueller Ordner: die Mail bleibt im Postfach, die Zuordnung gibt es nur in der App. */
data class Folder(val name: String, val match: String, val hide: Boolean) {
    fun matches(m: Mail): Boolean = match.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        .any { m.from.contains(it, true) || m.fromAddress.contains(it, true) || m.subject.contains(it, true) }
}

enum class SwipeAction(val label: String) { READ("Gelesen"), TRASH("Papierkorb"), ARCHIVE("Archiv") }

data class Settings(
    val days: Int = 7,
    val swipeRight: SwipeAction = SwipeAction.READ,
    val swipeLeft: SwipeAction = SwipeAction.TRASH,
    val shake: Boolean = false,
    val footer: String = "",
)

/** AES-GCM mit einem Schlüssel, der den Android-Keystore nie verlässt. */
private object Vault {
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

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("mail", Context.MODE_PRIVATE)

    private fun array(key: String): List<JSONObject> {
        val a = JSONArray(prefs.getString(key, "[]"))
        return List(a.length()) { a.getJSONObject(it) }
    }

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

    fun folders(): List<Folder> =
        array("folders").map { Folder(it.getString("name"), it.getString("match"), it.getBoolean("hide")) }

    fun saveFolders(list: List<Folder>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("name", it.name).put("match", it.match).put("hide", it.hide)) }
        prefs.edit().putString("folders", a.toString()).apply()
    }

    fun settings() = Settings(
        days = prefs.getInt("days", 7),
        swipeRight = SwipeAction.valueOf(prefs.getString("swipeRight", "READ")!!),
        swipeLeft = SwipeAction.valueOf(prefs.getString("swipeLeft", "TRASH")!!),
        shake = prefs.getBoolean("shake", false),
        footer = prefs.getString("footer", "")!!,
    )

    fun saveSettings(s: Settings) {
        prefs.edit().putInt("days", s.days).putString("swipeRight", s.swipeRight.name)
            .putString("swipeLeft", s.swipeLeft.name).putBoolean("shake", s.shake)
            .putString("footer", s.footer).apply()
    }
}
