package de.nico.mail.security.domain

import java.net.URI

object Links {
    /**
     * Unverdächtige Adresse, die bei vertrauten Absendern ohne Rückfrage öffnen darf:
     * verschlüsselt, mit lesbarem Domainnamen und ohne versteckte Benutzerangabe.
     */
    fun plain(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme.equals("https", true) && uri.rawUserInfo == null && (uri.port == -1 || uri.port == 443) &&
            host.all { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '.' } &&
            host.split('.').none { it.startsWith("xn--") } && host.substringAfterLast('.').any { it in 'a'..'z' }
    }

    /** Lange Dateinamen in der Mitte kürzen, damit die Endung lesbar bleibt. */
    fun shortName(name: String): String = if (name.length <= 28) name else name.take(18) + "…" + name.takeLast(9)
}
