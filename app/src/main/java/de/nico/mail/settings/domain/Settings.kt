package de.nico.mail.settings.domain

import de.nico.mail.folder.domain.Rule
import de.nico.mail.security.domain.Spam
import de.nico.mail.ui.components.contactPhotos


enum class SwipeAction(val label: String) { READ("Gelesen"), TRASH("Papierkorb"), ARCHIVE("Archiv"), FOLDER("In Ordner") }

/** Wie ein Konto mit eigenem Bild aussieht. */
enum class SelectionAction(val label: String) {
    MORE("Mehr vom Absender"), READ("Gelesen"), FOLDER("Ordner"), ARCHIVE("Archiv"), DELETE("Löschen");

    companion object {
        /** Gespeicherte Reihenfolge; Neues oder Unbekanntes darf keinen Knopf verschlucken. */
        fun ordered(names: List<String>): List<SelectionAction> =
            (names.mapNotNull { n -> entries.firstOrNull { it.name == n } } + entries).distinct()
    }
}

enum class AccountLook(val label: String) {
    LOGO_BIG("Logo groß, mein Bild klein"), PICTURE_BIG("Mein Bild groß, Logo klein"),
    PICTURE("Nur mein Bild"), LOGO("Nur Logo des Anbieters")
}

enum class NotifyMode(val label: String) { NOW("Sofort"), BUNDLE("Gesammelt"), OFF("Aus") }

data class Settings(
    val days: Int = 7,
    val swipeRight: SwipeAction = SwipeAction.READ,
    val swipeLeft: SwipeAction = SwipeAction.TRASH,
    val darkMails: Boolean = true,
    val footer: String = "",
    val currentFirst: Boolean = true,
    val logos: Boolean = true,
    /** "Mehr vom Absender" ersetzt eine offene Suche, statt eine weitere zu öffnen. */
    val replaceSearch: Boolean = true,
    /** Reihenfolge der Knöpfe bei ausgewählten Mails. */
    val selectionOrder: List<String> = SelectionAction.entries.map { it.name },
    /** Abgemeldet bei Absender -> wann; bis zur nächsten Mail fehlt der Knopf. */
    val unsubscribed: Map<String, Long> = emptyMap(),
    /** Akzentfarbe als ARGB. */
    val accent: Long = 0xFF94B872L,
    /** Ausgeschaltete Arten von Hinweisboxen (code, paket, termin, rechnung). */
    val offInfos: Set<String> = emptySet(),
    /** So viele Tage zurück liegen Mailtexte verschlüsselt auf dem Handy; 0 = aus. */
    val offlineDays: Int = 7,
    /** So viele neueste relevante Mails bleiben immer offline, egal wie alt. */
    val offlineMin: Int = 0,
    /** Darstellung je Konto, wenn ein eigenes Bild gewählt ist (Adresse -> AccountLook). */
    val accountLooks: Map<String, String> = emptyMap(),
    val spamCheck: Boolean = true,
    val notifications: Boolean = true,
    /** Offene Verbindung zum Server statt nur alle paar Minuten nachsehen. */
    val push: Boolean = false,
    /** Auch „Sonstige“ melden, gesammelt alle zehn Minuten. */
    val notifyOther: Boolean = true,
    /** Je Kategorie (leer = Relevant), was bei neuen Mails passiert; ohne Eintrag gilt der Vorschlag. */
    val notifyBy: Map<String, NotifyMode> = emptyMap(),
    /** Kategorie -> nach so vielen Tagen gilt Ungelesenes als gelesen. */
    val autoRead: Map<String, Int> = emptyMap(),
    /** Adressen oder Domains, die davon ausgenommen sind. */
    val autoReadExcept: Set<String> = emptySet(),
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

fun Settings.notifyMode(category: String): NotifyMode =
    notifyBy[category] ?: if (category.isEmpty()) NotifyMode.NOW else if (notifyOther) NotifyMode.BUNDLE else NotifyMode.OFF
