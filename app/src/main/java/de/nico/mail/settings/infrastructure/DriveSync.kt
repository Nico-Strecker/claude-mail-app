package de.nico.mail.settings.infrastructure

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import de.nico.mail.App

/**
 * Speichert die Konfiguration (nie Passwörter) im versteckten App-Ordner von Google Drive.
 * Braucht ein Google-Cloud-Projekt mit Android-Client für diesen Paketnamen und Signaturschlüssel.
 */
object DriveSync {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private const val FILE = "config.json"

    fun authorize(context: Context, onToken: (String) -> Unit, onConsent: (PendingIntent) -> Unit, onError: (String) -> Unit) {
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()
        Identity.getAuthorizationClient(context).authorize(request)
            .addOnSuccessListener { result ->
                val consent = result.pendingIntent
                val token = result.accessToken
                when {
                    result.hasResolution() && consent != null -> onConsent(consent)
                    token != null -> onToken(token)
                    else -> onError("Google hat keinen Zugriff erteilt")
                }
            }
            .addOnFailureListener { onError("Google-Anmeldung: ${it.message}. Ist das Cloud-Projekt eingerichtet?") }
    }

    fun tokenFromResult(activity: Activity, data: android.content.Intent?): String? =
        runCatching { Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data).accessToken }.getOrNull()

    private fun request(token: String, url: String, method: String = "GET", type: String? = null, body: String? = null): String {
        val c = URL(url).openConnection() as HttpsURLConnection
        // HttpsURLConnection kennt kein PATCH
        c.requestMethod = if (method == "PATCH") "POST" else method
        if (method == "PATCH") c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
        c.setRequestProperty("Authorization", "Bearer $token")
        c.connectTimeout = 15000
        c.readTimeout = 15000
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", type)
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        try {
            val code = c.responseCode
            require(code in 200..299) { "Google Drive antwortet mit HTTP $code" }
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun fileId(token: String): String? {
        val list = JSONObject(request(token, "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=name%3D%27$FILE%27&fields=files(id)"))
        return list.getJSONArray("files").optJSONObject(0)?.getString("id")
    }

    /** Gibt die Fernkonfiguration zurück, wenn sie neuer ist; sonst wird die lokale hochgeladen. */
    fun sync(token: String, local: JSONObject): JSONObject? {
        val id = fileId(token)
        if (id != null) {
            val remote = JSONObject(request(token, "https://www.googleapis.com/drive/v3/files/$id?alt=media"))
            if (remote.optLong("changed") > local.optLong("changed")) return remote
            if (remote.optLong("changed") == local.optLong("changed")) return null
            request(token, "https://www.googleapis.com/upload/drive/v3/files/$id?uploadType=media", "PATCH", "application/json", local.toString())
        } else {
            val boundary = "mailapp-config"
            val meta = JSONObject().put("name", FILE).put("parents", org.json.JSONArray().put("appDataFolder"))
            val body = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n" +
                "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$local\r\n--$boundary--"
            request(token, "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart", "POST", "multipart/related; boundary=$boundary", body)
        }
        return null
    }
}
