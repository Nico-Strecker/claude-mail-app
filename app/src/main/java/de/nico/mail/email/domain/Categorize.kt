package de.nico.mail.email.domain

/** Reine Logik ohne Android-Abhängigkeiten, damit sie testbar bleibt. */
object Categorize {
    private val social = listOf("facebook", "facebookmail", "instagram", "linkedin", "twitter", "x", "tiktok", "reddit", "discord", "discordapp", "xing", "snapchat", "pinterest")

    fun of(address: String, bulk: Boolean): String = decide(address, bulk).first

    /** Kategorie (leer = Relevant) und der Grund dafür; die erste zutreffende Prüfung gewinnt. */
    fun decide(address: String, bulk: Boolean): Pair<String, String> {
        val a = address.lowercase()
        val labels = a.substringAfter('@').split('.')
        val main = labels.getOrNull(labels.size - 2) ?: ""
        val local = a.substringBefore('@')
        return when {
            main in social -> "Social" to "„$main“ ist ein soziales Netzwerk"
            local.startsWith("newsletter") || local == "news" -> "Newsletter" to "Die Adresse beginnt mit „$local@“"
            local.startsWith("noreply") || local.startsWith("no-reply") || local.startsWith("notification") ->
                "Updates" to "Automatische Absenderadresse „$local@“"
            bulk -> "Werbung" to "Massenmail: trägt List-Unsubscribe oder Precedence: bulk"
            else -> "" to "Kein Netzwerk, keine automatische Adresse, keine Massenmail"
        }
    }
}
