package de.nico.mail.settings.domain

import de.nico.mail.folder.domain.Rule
import de.nico.mail.security.domain.Spam
import de.nico.mail.ui.components.contactPhotos


enum class SwipeAction(val label: String) { READ("Gelesen"), TRASH("Papierkorb"), ARCHIVE("Archiv"), FOLDER("In Ordner") }

/** Wie ein Konto mit eigenem Bild aussieht. */
enum class AccountLook(val label: String) {
    LOGO_BIG("Logo groß, mein Bild klein"), PICTURE_BIG("Mein Bild groß, Logo klein"),
    PICTURE("Nur mein Bild"), LOGO("Nur Logo des Anbieters")
}

data class Settings(
    val days: Int = 7,
    val swipeRight: SwipeAction = SwipeAction.READ,
    val swipeLeft: SwipeAction = SwipeAction.TRASH,
    val darkMails: Boolean = true,
    val footer: String = "",
    val currentFirst: Boolean = true,
    val logos: Boolean = true,
    /** So viele Tage zurück liegen Mailtexte verschlüsselt auf dem Handy; 0 = aus. */
    val offlineDays: Int = 7,
    /** Darstellung je Konto, wenn ein eigenes Bild gewählt ist (Adresse -> AccountLook). */
    val accountLooks: Map<String, String> = emptyMap(),
    val spamCheck: Boolean = true,
    val notifications: Boolean = true,
    val defaultFrom: String = "",
    val blocked: Set<String> = emptySet(),
    /** Absender, deren externe Bilder sofort geladen werden. */
    val trusted: Set<String> = emptySet(),
    val rules: List<Rule> = emptyList(),
    /** Von Hand als "vermutlich Spam" markierte Absender. */
    val suspects: Set<String> = emptySet(),
    /** Knöpfe der Mailansicht, die ins ⋮-Menü gewandert sind. */
    val inMenu: Set<String> = emptySet(),
    val marquee: Boolean = true,
    val unreadDot: Boolean = true,
    /** Absenderbild aus den Kontakten des Handys, nur mit Zustimmung. */
    val contactPhotos: Boolean = false,
    /** Ausgeblendete Hinweis-Boxen ("art:mail"). */
    val hiddenInfos: Set<String> = emptySet(),
)
