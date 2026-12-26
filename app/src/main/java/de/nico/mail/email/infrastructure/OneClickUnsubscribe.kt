package de.nico.mail.email.infrastructure

import java.net.URL
import javax.net.ssl.HttpsURLConnection
import de.nico.mail.email.domain.Unsubscribe

/** Abmelden per One-Click (RFC 8058), nur über https und ohne Weiterleitungen. */
fun oneClickUnsubscribe(url: String) {
    val c = URL(url).openConnection() as HttpsURLConnection
    c.requestMethod = "POST"
    c.instanceFollowRedirects = false
    c.connectTimeout = 10000
    c.readTimeout = 10000
    c.doOutput = true
    c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
    c.outputStream.use { it.write("List-Unsubscribe=One-Click".toByteArray()) }
    val code = c.responseCode
    c.disconnect()
    require(code in 200..399) { "Abmelden fehlgeschlagen (HTTP $code)" }
}
